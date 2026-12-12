"""Pipeline gợi ý (ARCHITECTURE.md mục 3.6 và 3.7).

Query dùng chính vector đã index của CV (hoặc job), đọc lại từ Qdrant, nên lúc gợi ý KHÔNG gọi
OpenAI: nhanh, rẻ, và cùng một cách encode với lúc index.

  1. Đọc point nguồn (CV hoặc job) kèm vector        -> 404 nếu chưa được index
  2. Hard filter (trong prefetch), gồm cả skill must_have
  3. Prefetch dense top-N + sparse top-N, fusion RRF
  4. Re-score theo nghiệp vụ + luật cứng (must_have kiểm tra lại cho chắc, s_skill, tau).
     Thành phần ngữ nghĩa là cosine dense đã hiệu chỉnh (điểm tuyệt đối), RRF chỉ để lấy ứng viên
  5. Đa dạng hóa (tối đa N job/công ty) và cắt top-K
  6. CV sơ sài mà chưa đủ K job: bù job khớp yếu hơn, rồi job mới đăng (vẫn giữ hard filter
     và must_have, nên constraint compliance không đổi)
  7. Giải thích (template; LLM ở bước sau)
"""

import math
from collections import Counter
from collections.abc import Sequence
from dataclasses import dataclass, replace
from datetime import UTC, datetime
from typing import Any

from qdrant_client import models as qm

from app.explain.template import Explanation, explain_for_candidate, explain_for_recruiter
from app.retrieval.config import RetrievalConfig
from app.retrieval.filters import exclude_jobs_missing_must_have, require_must_have_of_job
from app.retrieval.scoring import (
    Breakdown,
    SkillMatch,
    calibrate,
    passes_hard_rules,
    score_pair,
)
from app.skills import get_normalizer
from app.text import normalize_keyword
from app.vectorstore import DENSE, SPARSE, Kind, PointData, QdrantStore


class NotIndexedError(LookupError):
    """CV/job nguồn chưa có trong Qdrant (chưa được index hoặc đã bị xóa)."""


@dataclass(frozen=True)
class Match:
    ref_id: str
    score: float
    breakdown: Breakdown
    explanation: Explanation
    payload: dict[str, Any]
    # True: job được bù vào cho CV sơ sài, không đạt ngưỡng gợi ý thông thường
    is_fallback: bool = False


@dataclass(frozen=True)
class PairScore:
    """Điểm phù hợp của một cặp CV - job (lưu lại lúc apply để HR sắp xếp ứng viên)."""

    score: float
    passed: bool  # đạt luật cứng (đủ must_have, đủ skill, trên ngưỡng tau)
    breakdown: Breakdown
    for_candidate: Explanation
    for_recruiter: Explanation
    job: dict[str, Any]
    cv: dict[str, Any]


@dataclass(frozen=True)
class JobRecommendations:
    matches: list[Match]
    # CV ít kỹ năng: FE nên nhắc User bổ sung CV
    cv_is_thin: bool


class Recommender:
    def __init__(
        self,
        store: QdrantStore,
        config: RetrievalConfig,
        semantic_range: tuple[float, float] = (0.0, 1.0),
    ) -> None:
        self.store = store
        self.config = config
        self.semantic_range = semantic_range

    def _semantic(self, source: PointData, hit: qm.ScoredPoint | qm.Record) -> float:
        vector = hit.vector.get(DENSE) if isinstance(hit.vector, dict) else hit.vector
        if not vector:
            return 0.0
        return calibrate(_cosine(source.dense, vector), *self.semantic_range)

    def _score(
        self,
        job: dict[str, Any],
        cv: dict[str, Any],
        semantic: float,
        now: datetime,
        ts: str | None,
    ) -> tuple[Breakdown, SkillMatch]:
        return score_pair(
            with_current_skill_names(job),
            with_current_skill_names(cv),
            semantic,
            now,
            self.config,
            recency_ts=ts,
            related=get_normalizer().related,
        )

    async def recommend_jobs(
        self,
        cv_id: str,
        job_filter: qm.Filter,
        limit: int = 10,
        now: datetime | None = None,
    ) -> JobRecommendations:
        now = now or datetime.now(UTC)
        cv = await self._source(Kind.CV, cv_id)
        cv_is_thin = len(cv.payload.get("skills") or []) < self.config.thin_cv_min_skills
        # must_have lọc ngay trong prefetch (cả nhánh bù job mới đăng dùng chung filter này)
        job_filter = exclude_jobs_missing_must_have(job_filter, cv.payload.get("skills"))
        hits = await self._hybrid(Kind.JOB, cv, job_filter)

        strict: list[Match] = []
        relaxed: list[Match] = []
        for hit in hits:
            semantic = self._semantic(cv, hit)
            match, passed = self._score_job(hit.payload or {}, cv.payload, semantic, now)
            if passed:
                strict.append(match)
            elif cv_is_thin and match is not None:
                relaxed.append(match)

        result = self._diversify(_ranked(strict), limit)
        if cv_is_thin and len(result) < limit:
            seen = {m.ref_id for m in strict} | {m.ref_id for m in relaxed}
            newest = await self._newest_jobs(cv, job_filter, seen, now)
            # Thứ tự ưu tiên: khớp chặt -> khớp yếu hơn -> job mới đăng
            result = self._diversify([*result, *_ranked(relaxed), *_ranked(newest)], limit)
        return JobRecommendations(matches=result, cv_is_thin=cv_is_thin)

    def _score_job(
        self, job: dict[str, Any], cv: dict[str, Any], semantic: float, now: datetime
    ) -> tuple[Match | None, bool]:
        """Trả (match, qua_luật_cứng). match = None nếu thiếu skill must_have: không bao giờ bù."""
        breakdown, skills = self._score(job, cv, semantic, now, job.get("published_ts"))
        passed = passes_hard_rules(breakdown, skills, self.config)
        if not passed and skills.missing_must_have:
            return None, False
        return (
            Match(
                ref_id=job["job_id"],
                score=breakdown.final(self.config),
                breakdown=breakdown,
                explanation=explain_for_candidate(skills, breakdown),
                payload=job,
                is_fallback=not passed,
            ),
            passed,
        )

    async def _newest_jobs(
        self, cv: PointData, job_filter: qm.Filter, seen: set[str], now: datetime
    ) -> list[Match]:
        """Job mới đăng nhất thỏa hard filter (cùng filter với hybrid search)."""
        if self.config.fallback_newest_limit == 0:
            return []
        points, _ = await self.store.client.scroll(
            self.store.collection(Kind.JOB),
            scroll_filter=job_filter,
            order_by=qm.OrderBy(key="published_ts", direction=qm.Direction.DESC),
            limit=self.config.fallback_newest_limit,
            with_payload=True,
            with_vectors=[DENSE],
        )
        matches = []
        for point in points:
            job = point.payload or {}
            if job.get("job_id") in seen:
                continue
            match, _ = self._score_job(job, cv.payload, self._semantic(cv, point), now)
            if match is not None:
                matches.append(replace(match, is_fallback=True))
        return matches

    async def search_candidates(
        self,
        job_id: str,
        candidate_filter: qm.Filter,
        limit: int = 20,
        now: datetime | None = None,
    ) -> list[Match]:
        job = await self._source(Kind.JOB, job_id)
        return await self.search_candidates_for(job, candidate_filter, limit, now)

    async def search_candidates_for(
        self,
        source: PointData,
        candidate_filter: qm.Filter,
        limit: int = 20,
        now: datetime | None = None,
    ) -> list[Match]:
        """Tìm ứng viên cho một "job" bất kỳ: job đã index, hoặc yêu cầu dựng từ câu hỏi tự do
        của HR (payload có required_skills, must_have_skills, level, min_years_exp).
        """
        now = now or datetime.now(UTC)
        candidate_filter = require_must_have_of_job(
            candidate_filter, source.payload.get("must_have_skills")
        )
        hits = await self._hybrid(Kind.CV, source, candidate_filter)

        matches = []
        for hit in hits:
            cv = hit.payload or {}
            breakdown, skills = self._score(
                source.payload, cv, self._semantic(source, hit), now, cv.get("updated_ts")
            )
            if passes_hard_rules(breakdown, skills, self.config):
                matches.append(
                    Match(
                        ref_id=cv["cv_id"],
                        score=breakdown.final(self.config),
                        breakdown=breakdown,
                        explanation=explain_for_recruiter(skills, breakdown),
                        payload=cv,
                    )
                )
        return _ranked(matches)[:limit]

    async def match_pair(self, cv_id: str, job_id: str, now: datetime | None = None) -> PairScore:
        """Chấm một cặp cụ thể, cùng công thức với gợi ý (thành phần ngữ nghĩa là cosine dense
        đã hiệu chỉnh), nên điểm ở đây khớp với điểm trong danh sách gợi ý.
        """
        now = now or datetime.now(UTC)
        cv = await self._source(Kind.CV, cv_id)
        job = await self._source(Kind.JOB, job_id)
        semantic = calibrate(_cosine(cv.dense, job.dense), *self.semantic_range)
        breakdown, skills = self._score(
            job.payload, cv.payload, semantic, now, job.payload.get("published_ts")
        )
        return PairScore(
            score=breakdown.final(self.config),
            passed=passes_hard_rules(breakdown, skills, self.config),
            breakdown=breakdown,
            for_candidate=explain_for_candidate(skills, breakdown),
            for_recruiter=explain_for_recruiter(skills, breakdown),
            job=job.payload,
            cv=cv.payload,
        )

    async def _source(self, kind: Kind, ref_id: str) -> PointData:
        point = await self.store.get(kind, ref_id)
        if point is None:
            raise NotIndexedError(f"{kind.value} {ref_id} chưa được index")
        return point

    async def _hybrid(
        self, target: Kind, source: PointData, flt: qm.Filter
    ) -> Sequence[qm.ScoredPoint]:
        prefetch = [
            qm.Prefetch(
                query=source.dense, using=DENSE, filter=flt, limit=self.config.prefetch_limit
            )
        ]
        if source.sparse.indices:
            prefetch.append(
                qm.Prefetch(
                    query=source.sparse, using=SPARSE, filter=flt, limit=self.config.prefetch_limit
                )
            )
        response = await self.store.client.query_points(
            self.store.collection(target),
            prefetch=prefetch,
            query=qm.FusionQuery(fusion=qm.Fusion.RRF),
            limit=self.config.fusion_limit,
            with_payload=True,
            with_vectors=[DENSE],
        )
        return response.points

    def _diversify(self, ranked: Sequence[Match], limit: int) -> list[Match]:
        per_company: Counter[str] = Counter()
        result = []
        for match in ranked:
            company = company_key(match.payload)
            if per_company[company] >= self.config.max_per_company:
                continue
            per_company[company] += 1
            result.append(match)
            if len(result) == limit:
                break
        return result


def with_current_skill_names(payload: dict[str, Any]) -> dict[str, Any]:
    """Chuẩn hóa lại tên skill trong payload theo danh mục hiện tại.

    Point index từ trước khi danh mục đổi tên chuẩn (hoặc thêm cách viết) vẫn lưu tên cũ: đọc lại
    ở đây thì hai bên luôn so cùng một tên mà không phải index lại.
    """
    normalizer = get_normalizer()
    result = dict(payload)
    for key in ("skills", "required_skills", "nice_skills", "must_have_skills"):
        if payload.get(key):
            result[key] = normalizer.normalize_many(payload[key])
    if years := payload.get("skill_years"):
        merged: dict[str, float | None] = {}
        for skill, value in years.items():
            name = normalizer.normalize(skill)
            known = [v for v in (merged.get(name), value) if v is not None]
            merged[name] = max(known, default=None)
        result["skill_years"] = merged
    return result


def company_key(job: dict[str, Any]) -> str:
    """Khóa "công ty" để giới hạn số job mỗi công ty: company_id, thiếu thì tên công ty (đã chuẩn
    hóa), thiếu cả hai thì coi job là một công ty riêng (không gộp nhầm các job lạ với nhau).
    """
    if company_id := job.get("company_id"):
        return f"id:{company_id}"
    if name := normalize_keyword(job.get("company_name")):
        return f"name:{name}"
    return f"job:{job.get('job_id', '')}"


def _ranked(matches: list[Match]) -> list[Match]:
    return sorted(matches, key=lambda m: m.score, reverse=True)


def _cosine(a: Sequence[float], b: Sequence[float]) -> float:
    dot = sum(x * y for x, y in zip(a, b, strict=True))
    norm = math.sqrt(sum(x * x for x in a)) * math.sqrt(sum(y * y for y in b))
    return dot / norm if norm else 0.0
