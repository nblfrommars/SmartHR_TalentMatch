"""Re-scoring theo nghiệp vụ (ARCHITECTURE.md mục 3.6, bước 5). Hàm thuần, dễ test và tune.

Điểm do code tính, LLM không tham gia chấm điểm (chống prompt injection qua CV).
Thiếu dữ liệu ở một vế thì trả 0.5 (trung lập) thay vì phạt hay thưởng.

Trọng tâm là kỹ năng và số năm của từng kỹ năng (dùng được cho mọi ngành nghề):
- Mỗi skill bắt buộc khớp được tính theo số năm của chính skill đó so với yêu cầu của job.
- Skill "gần đúng" (cùng nhóm trong skills_related.yaml) được nửa điểm.
- Số năm kinh nghiệm chỉ tính các skill liên quan tới job, không lấy skill lâu nhất bất kỳ.
"""

import math
from collections.abc import Mapping, Sequence
from dataclasses import dataclass, field
from datetime import datetime
from typing import Any

from app.retrieval.config import RetrievalConfig
from app.schemas import Level

NEUTRAL = 0.5
_LEVEL_RANK = {level.value: rank for rank, level in enumerate(Level)}


@dataclass(frozen=True)
class SkillMatch:
    matched: list[str]  # skill bắt buộc CV có đúng
    missing: list[str]  # skill bắt buộc CV không có, kể cả gần đúng
    nice_matched: list[str]
    missing_must_have: list[str]
    score: float  # có tính số năm và skill gần đúng
    # skill bắt buộc CV chỉ có gần đúng: {skill của job: skill của CV}
    related: dict[str, str] = field(default_factory=dict)
    # tỉ lệ skill bắt buộc đáp ứng (gần đúng tính nửa), không tính số năm; dùng cho luật cứng
    coverage: float = 1.0
    # số năm ở các skill liên quan tới job (None: CV không ghi số năm)
    relevant_years: float | None = None


@dataclass(frozen=True)
class Breakdown:
    semantic: float
    skill: float
    level: float
    exp: float
    location: float
    recency: float
    # cấp bậc CV - cấp bậc job (dương: CV cao hơn); None khi một bên không ghi. Không trả qua API
    level_gap: int | None = None

    def final(self, config: RetrievalConfig) -> float:
        w = config.weights
        return (
            w.semantic * self.semantic
            + w.skill * self.skill
            + w.level * self.level
            + w.exp * self.exp
            + w.location * self.location
            + w.recency * self.recency
        )


def calibrate(cosine: float, low: float, high: float) -> float:
    """Cosine của vector dense -> [0, 1] theo khoảng hiệu chỉnh của từng model embedding.

    Điểm tuyệt đối (không phải min-max theo lô kết quả) nên % hiển thị so được giữa các lần tìm.
    """
    if high <= low:
        return max(0.0, min(1.0, cosine))
    return max(0.0, min(1.0, (cosine - low) / (high - low)))


def year_factor(years: float | None, target: float, config: RetrievalConfig) -> float:
    """Hệ số theo số năm của MỘT skill so với số năm job yêu cầu.

    Job không yêu cầu kinh nghiệm thì mọi số năm như nhau. Form ghi 0 năm nghĩa là "dưới 1 năm"
    (đã học / làm dự án), tính là zero_year_value năm. CV không ghi số năm -> trung lập.
    """
    if target <= 0:
        return 1.0
    floor = config.skill_year_floor
    if years is None:
        return (1.0 + floor) / 2
    effective = years if years > 0 else config.zero_year_value
    return floor + (1.0 - floor) * min(1.0, effective / target)


def skill_match(
    candidate_skills: Sequence[str],
    required: Sequence[str],
    nice: Sequence[str],
    must_have: Sequence[str],
    config: RetrievalConfig,
    *,
    skill_years: Mapping[str, float | None] | None = None,
    min_years: int | None = None,
    related: Mapping[str, Sequence[str]] | None = None,
) -> SkillMatch:
    have = list(dict.fromkeys(candidate_skills))
    have_set = set(have)
    skill_years = skill_years or {}
    related = related or {}
    # Job không ghi số năm: so với mốc mặc định; job ghi 0 năm: không yêu cầu kinh nghiệm
    target = config.default_years_target if min_years is None else float(min_years)

    def closest(skill: str) -> str | None:
        """Skill của CV cùng nhóm với skill của job (ưu tiên skill nhiều năm nhất)."""
        options = [s for s in related.get(skill, ()) if s in have_set]
        return max(options, key=lambda s: skill_years.get(s) or 0, default=None)

    matched, missing, close = [], [], {}
    credit = coverage = 0.0
    years_seen: list[float] = []
    for skill in required:
        if skill in have_set:
            matched.append(skill)
            years = skill_years.get(skill)
            credit += year_factor(years, target, config)
            coverage += 1.0
        elif (other := closest(skill)) is not None:
            close[skill] = other
            years = skill_years.get(other)
            credit += config.related_skill_credit * year_factor(years, target, config)
            coverage += config.related_skill_credit
        else:
            missing.append(skill)
            continue
        if years is not None:
            years_seen.append(years if years > 0 else config.zero_year_value)

    nice_matched = [s for s in nice if s in have_set]
    nice_close = [s for s in nice if s not in have_set and closest(s) is not None]

    score = credit / len(required) if required else 1.0
    if nice:
        nice_credit = len(nice_matched) + config.related_skill_credit * len(nice_close)
        score += config.nice_to_have_bonus * nice_credit / len(nice)
    return SkillMatch(
        matched=matched,
        missing=missing,
        nice_matched=nice_matched,
        missing_must_have=[s for s in must_have if s not in have_set],
        score=min(1.0, score),
        related=close,
        coverage=coverage / len(required) if required else 1.0,
        relevant_years=max(years_seen) if years_seen else None,
    )


def level_gap(candidate: str | None, job: str | None) -> int | None:
    if candidate not in _LEVEL_RANK or job not in _LEVEL_RANK:
        return None
    return _LEVEL_RANK[candidate] - _LEVEL_RANK[job]


def level_score(candidate: str | None, job: str | None) -> float:
    """Lệch một phía: thiếu cấp bậc bị trừ nặng hơn thừa cấp bậc."""
    if candidate not in _LEVEL_RANK or job not in _LEVEL_RANK:
        return NEUTRAL
    gap = _LEVEL_RANK[candidate] - _LEVEL_RANK[job]
    if gap >= 0:
        return _ABOVE.get(gap, _FAR_ABOVE)
    return _BELOW.get(gap, _FAR_BELOW)


# Điểm cấp bậc theo độ lệch; các giá trị khác nhau để level_fit diễn giải ngược lại được
_ABOVE = {0: 1.0, 1: 0.8, 2: 0.6}
_FAR_ABOVE = 0.3
_BELOW = {-1: 0.4}
_FAR_BELOW = 0.0


def level_fit(value: float) -> str:
    """Diễn giải điểm cấp bậc: "match" | "below" (thấp hơn yêu cầu) | "above" | "unknown"."""
    if value == 1.0:
        return "match"
    if value in (*_BELOW.values(), _FAR_BELOW):
        return "below"
    if value in (*_ABOVE.values(), _FAR_ABOVE):
        return "above"
    return "unknown"


def exp_score(relevant_years: float | None, min_years: int | None) -> float:
    if not min_years:
        return 1.0
    if relevant_years is None:
        return NEUTRAL
    return min(1.0, relevant_years / min_years)


def location_score(cv: Mapping[str, Any], job: Mapping[str, Any]) -> float:
    """Cùng quận/tỉnh: 1.0; cùng tỉnh/thành khác quận: 0.85; khác tỉnh: 0.2; job remote: 1.0.

    location_ids = [id, id cấp cha] ở cả hai phía (danh mục địa điểm của job-service).
    """
    if job.get("work_mode") == "REMOTE":
        return 1.0
    job_ids = job.get("location_ids") or []
    if "location_ids" not in cv:
        # Point index trước khi có location_ids: chỉ biết id quận, chưa biết tỉnh
        if not cv.get("location_id") or not job_ids:
            return NEUTRAL
        return 1.0 if cv["location_id"] in job_ids[:1] else NEUTRAL
    cv_ids = cv["location_ids"]
    if not cv_ids or not job_ids:
        return NEUTRAL
    if cv_ids[0] == job_ids[0]:
        return 1.0
    return 0.85 if set(cv_ids) & set(job_ids) else 0.2


def recency_score(timestamp: str | None, now: datetime, recency_days: float) -> float:
    if not timestamp:
        return NEUTRAL
    days = max(0.0, (now - datetime.fromisoformat(timestamp)).total_seconds() / 86400)
    return math.exp(-days / recency_days)


def score_pair(
    job: dict[str, Any],
    cv: dict[str, Any],
    semantic: float,
    now: datetime,
    config: RetrievalConfig,
    recency_ts: str | None,
    related: Mapping[str, Sequence[str]] | None = None,
) -> tuple[Breakdown, SkillMatch]:
    """Chấm một cặp (job, CV) từ payload Qdrant. Dùng cho cả hai chiều gợi ý.

    semantic: độ giống ngữ nghĩa đã quy về [0, 1] (xem calibrate).
    """
    skill_years = cv.get("skill_years")
    skills = skill_match(
        cv.get("skills") or [],
        job.get("required_skills") or [],
        job.get("nice_skills") or [],
        job.get("must_have_skills") or [],
        config,
        skill_years=skill_years,
        min_years=job.get("min_years_exp"),
        related=related,
    )
    # Point index trước khi có skill_years: dùng số năm cũ (năm lớn nhất trong các skill)
    years = skills.relevant_years if skill_years is not None else cv.get("years_experience")
    breakdown = Breakdown(
        semantic=semantic,
        skill=skills.score,
        level=level_score(cv.get("level"), job.get("level")),
        exp=exp_score(years, job.get("min_years_exp")),
        location=location_score(cv, job),
        recency=recency_score(recency_ts, now, config.recency_days),
        level_gap=level_gap(cv.get("level"), job.get("level")),
    )
    return breakdown, skills


def passes_hard_rules(breakdown: Breakdown, skills: SkillMatch, config: RetrievalConfig) -> bool:
    gap = breakdown.level_gap
    level_ok = gap is None or -config.max_levels_below <= gap <= config.max_levels_above
    return (
        not skills.missing_must_have
        and skills.coverage >= config.min_skill_score
        and level_ok
        and breakdown.final(config) >= config.tau
    )
