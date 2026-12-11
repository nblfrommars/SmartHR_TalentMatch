"""Đo chất lượng gợi ý trên bộ dữ liệu eval/dataset.yaml (chạy toàn bộ pipeline thật).

    uv run python -m eval.run                        # embedding "hashing", không cần mạng
    AI_OPENAI_API_KEY=... uv run python -m eval.run --provider openai
    uv run python -m eval.run --json out.json        # lưu kết quả để so trước / sau
    uv run python -m eval.run --dataset eval/holdout.yaml   # chỉ một bộ (mặc định chạy cả hai)
    uv run python -m eval.run --check-thresholds     # exit 1 nếu dưới eval/thresholds.yaml (CI)

Chỉ số (cao hơn là tốt hơn, trừ "nhiễu"):
  - nDCG@5: thứ tự top-5 so với nhãn (gain 2^nhãn - 1); tính cho query có ít nhất một kết quả đúng.
  - MRR: 1 / hạng của kết quả đúng (nhãn >= 1) đầu tiên.
  - Recall: tỉ lệ cặp có nhãn >= 1 được trả về.
  - Nhiễu: số kết quả nhãn 0 trung bình mỗi query (gợi ý sai mà người dùng vẫn thấy).
  - Điểm theo nhãn: điểm match-score trung bình của mọi cặp CV x job theo từng nhãn; khoảng
    cách giữa các nhãn càng rõ thì điểm % hiển thị càng có ý nghĩa.
  - Cosine trung vị theo nhãn: đổi model embedding thì đặt lại semantic_calibration trong
    app/retrieval/weights.yaml quanh trung vị nhãn 0 (thấp) và nhãn 2 (cao).
"""

import argparse
import asyncio
import json
import math
import statistics
from datetime import UTC, datetime, timedelta
from pathlib import Path

import yaml

from app.core.config import Settings
from app.core.container import build_container
from app.retrieval import filters
from app.retrieval.service import _cosine
from app.schemas import CvSnapshot, JobSnapshot
from app.vectorstore import Kind

DATASET = Path(__file__).with_name("dataset.yaml")
HOLDOUT = Path(__file__).with_name("holdout.yaml")
THRESHOLDS = Path(__file__).with_name("thresholds.yaml")
LEVEL_NAMES = {
    "INTERN": "Thực tập sinh",
    "FRESHER": "Fresher",
    "JUNIOR": "Junior",
    "MIDDLE": "Middle",
    "SENIOR": "Senior",
    "LEAD": "Trưởng nhóm",
    "MANAGER": "Quản lý",
}


def load(path: Path = DATASET):
    data = yaml.safe_load(path.read_text(encoding="utf-8"))
    now = datetime.now(UTC)
    locs = data["locations"]

    def loc(key):
        name, parent = locs[key]
        return {"location": name, "locationId": key, "locationParentId": parent}

    jobs = []
    for i, (job_id, j) in enumerate(data["jobs"].items()):
        jobs.append(
            JobSnapshot.model_validate(
                {
                    "jobId": job_id,
                    "companyId": f"company-{i}",
                    "title": j["title"],
                    "description": j.get("description", ""),
                    "industry": j.get("industry"),
                    "level": j["level"],
                    "jobType": "FULL_TIME",
                    "workMode": j.get("work_mode", "ONSITE"),
                    "minYearsExp": j.get("min_years", 0),
                    "requiredSkills": [s for s in j["required"] if s not in j.get("must", [])],
                    "mustHaveSkills": j.get("must", []),
                    "niceToHaveSkills": j.get("nice", []),
                    "deadline": (now + timedelta(days=30)).isoformat(),
                    "publishedAt": (now - timedelta(days=1)).isoformat(),
                    **loc(j["location"]),
                }
            )
        )

    cv_fields = CvSnapshot.model_fields
    cvs, labels = [], {}
    for i, (cv_id, c) in enumerate(data["cvs"].items()):
        location = loc(c["location"])
        if "location_parent_id" not in cv_fields:  # bản cũ chưa có trường này
            location.pop("locationParentId")
        cvs.append(
            CvSnapshot.model_validate(
                {
                    "cvId": cv_id,
                    "userId": f"user-{i}",
                    "searchable": True,
                    "updatedAt": now.isoformat(),
                    "headline": LEVEL_NAMES[c["level"]],
                    "level": c["level"],
                    "summary": c.get("summary"),
                    "yearsExperience": max(c["skills"].values()) if c["skills"] else None,
                    "skills": [{"name": n, "years": y} for n, y in c["skills"].items()],
                    **location,
                }
            )
        )
        labels.update({(cv_id, job_id): g for job_id, g in (c.get("labels") or {}).items()})
    return jobs, cvs, labels


def ndcg(ranked: list[int], ideal: list[int], k: int = 5) -> float:
    def dcg(gains):
        return sum((2**g - 1) / math.log2(i + 2) for i, g in enumerate(gains[:k]))

    best = dcg(sorted(ideal, reverse=True))
    return dcg(ranked) / best if best else 0.0


def query_metrics(results: dict[str, list[str]], gain) -> dict[str, float]:
    ndcgs, rrs, found, relevant, noise = [], [], 0, 0, []
    for query, ranked in results.items():
        gains = [gain(query, r) for r in ranked]
        ideal = [g for g in gain.all(query) if g > 0]
        relevant += len(ideal)
        found += sum(1 for g in gains if g > 0)
        noise.append(sum(1 for g in gains if g == 0))
        if ideal:
            ndcgs.append(ndcg(gains, ideal))
            first = next((i for i, g in enumerate(gains) if g > 0), None)
            rrs.append(0.0 if first is None else 1 / (first + 1))
    return {
        "ndcg@5": statistics.mean(ndcgs),
        "mrr": statistics.mean(rrs),
        "recall": found / relevant if relevant else 0.0,
        "noise": statistics.mean(noise),
    }


class Gain:
    def __init__(self, labels, by_cv: bool, ids):
        self.labels, self.by_cv, self.ids = labels, by_cv, ids

    def __call__(self, query, result):
        key = (query, result) if self.by_cv else (result, query)
        return self.labels.get(key, 0)

    def all(self, query):
        return [self(query, other) for other in self.ids]


async def evaluate(provider: str, dataset: Path = DATASET) -> dict:
    jobs, cvs, labels = load(dataset)
    settings = Settings(
        qdrant_url=":memory:",
        embedding_provider=provider,
        **({"embedding_dimension": 256} if provider == "hashing" else {}),
    )
    container = await build_container(settings)
    try:
        await container.indexer.index_jobs(jobs)
        await container.indexer.index_cvs(cvs)
        rec = container.recommender
        now = datetime.now(UTC)
        job_ids = [j.job_id for j in jobs]
        cv_ids = [c.cv_id for c in cvs]

        for_user = {}
        for cv_id in cv_ids:
            result = await rec.recommend_jobs(cv_id, filters.job_filter(now), limit=50, now=now)
            for_user[cv_id] = [m.ref_id for m in result.matches if not m.is_fallback]
        for_hr = {}
        for job_id in job_ids:
            matches = await rec.search_candidates(job_id, filters.candidate_filter(), limit=50)
            for_hr[job_id] = [m.ref_id for m in matches]

        cosines: dict[int, list[float]] = {0: [], 1: [], 2: []}
        dense = {c: (await container.store.get(Kind.CV, c)).dense for c in cv_ids}
        dense |= {j: (await container.store.get(Kind.JOB, j)).dense for j in job_ids}
        scores: dict[int, list[float]] = {0: [], 1: [], 2: []}
        passed: dict[int, list[bool]] = {0: [], 1: [], 2: []}
        pairs = {}
        for cv_id in cv_ids:
            for job_id in job_ids:
                pair = await rec.match_pair(cv_id, job_id, now=now)
                g = labels.get((cv_id, job_id), 0)
                scores[g].append(pair.score)
                cosines[g].append(_cosine(dense[cv_id], dense[job_id]))
                passed[g].append(pair.passed)
                pairs[f"{cv_id}|{job_id}"] = round(pair.score, 3)
        return {
            "provider": provider,
            "user": query_metrics(for_user, Gain(labels, True, job_ids)),
            "hr": query_metrics(for_hr, Gain(labels, False, cv_ids)),
            "score_by_label": {g: statistics.mean(v) for g, v in scores.items()},
            "passed_by_label": {g: sum(v) / len(v) for g, v in passed.items()},
            # Dùng để đặt semantic_calibration trong weights.yaml khi đổi model embedding
            "cosine_median_by_label": {g: statistics.median(v) for g, v in cosines.items()},
            "results_user": for_user,
            "results_hr": for_hr,
            "pairs": pairs,
        }
    finally:
        await container.close()


def report(r: dict) -> str:
    lines = [f"Embedding: {r['provider']}"]
    for side, name in (("user", "Gợi ý việc"), ("hr", "HR tìm ứng viên")):
        m = r[side]
        lines.append(
            f"  {name:16} nDCG@5 {m['ndcg@5']:.3f} | MRR {m['mrr']:.3f} | "
            f"Recall {m['recall']:.3f} | Nhiễu {m['noise']:.2f}"
        )
    s, p = r["score_by_label"], r["passed_by_label"]
    lines.append(
        "  Điểm TB theo nhãn  "
        + " | ".join(f"nhãn {g}: {s[g]:.3f} (đạt {p[g]:.0%})" for g in (2, 1, 0))
    )
    c = r["cosine_median_by_label"]
    lines.append("  Cosine trung vị    " + " | ".join(f"nhãn {g}: {c[g]:.3f}" for g in (2, 1, 0)))
    return "\n".join(lines)


def violations(r: dict, limits: dict) -> list[str]:
    """Các chỉ số dưới ngưỡng trong eval/thresholds.yaml (rỗng = đạt)."""
    problems = []
    for side in ("user", "hr"):
        m = r[side]
        if m["ndcg@5"] < limits["min_ndcg_at_5"]:
            problems.append(f"{side}: nDCG@5 {m['ndcg@5']:.3f} < {limits['min_ndcg_at_5']}")
        if m["recall"] < limits["min_recall"]:
            problems.append(f"{side}: Recall {m['recall']:.3f} < {limits['min_recall']}")
        if m["noise"] > limits["max_noise"]:
            problems.append(f"{side}: Nhiễu {m['noise']:.2f} > {limits['max_noise']}")
    gap = r["score_by_label"][2] - r["score_by_label"][0]
    if gap < limits["min_score_gap"]:
        problems.append(f"Khoảng cách điểm nhãn 2 - nhãn 0 {gap:.3f} < {limits['min_score_gap']}")
    return problems


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--provider", choices=["hashing", "openai"], default="hashing")
    parser.add_argument(
        "--dataset", type=Path, action="append", help="mặc định: dataset.yaml và holdout.yaml"
    )
    parser.add_argument("--json", type=Path, help="lưu kết quả chi tiết (một dataset)")
    parser.add_argument("--report", type=Path, help="ghi report Markdown (cho job summary của CI)")
    parser.add_argument("--check-thresholds", action="store_true", help="exit 1 nếu dưới ngưỡng")
    args = parser.parse_args()

    limits = yaml.safe_load(THRESHOLDS.read_text(encoding="utf-8"))
    lines, failed = [], []
    for dataset in args.dataset or [DATASET, HOLDOUT]:
        result = asyncio.run(evaluate(args.provider, dataset))
        text = f"[{dataset.name}] " + report(result)
        print(text)
        lines.append(text)
        failed += [f"[{dataset.name}] {p}" for p in violations(result, limits)]
        if args.json:
            args.json.write_text(json.dumps(result, ensure_ascii=False, indent=1), encoding="utf-8")
    if args.report:
        body = "\n\n".join(f"```\n{t}\n```" for t in lines)
        status = "\n".join(f"- ❌ {p}" for p in failed) or "- ✅ Đạt mọi ngưỡng"
        args.report.write_text(f"## AI evaluation\n\n{body}\n\n{status}\n", encoding="utf-8")
    if failed:
        print("\n".join(["Dưới ngưỡng:", *failed]))
        if args.check_thresholds:
            raise SystemExit(1)


if __name__ == "__main__":
    main()
