"""Chạy bộ đánh giá eval/ bằng embedding "hashing" (không cần mạng) như một bài kiểm tra hồi quy.

Ngưỡng đặt thấp hơn kết quả hiện tại một chút: sửa cách chấm mà làm tụt chất lượng thì test đỏ.
Số liệu đầy đủ (cả embedding OpenAI): uv run python -m eval.run --provider openai.
"""

import pytest
import yaml

from eval.run import DATASET, HOLDOUT, THRESHOLDS, evaluate, load, violations


@pytest.mark.parametrize("dataset", [DATASET, HOLDOUT], ids=["dataset", "holdout"])
async def test_recommendation_quality(dataset):
    result = await evaluate("hashing", dataset)
    for side in ("user", "hr"):
        assert result[side]["recall"] == 1.0  # không bỏ sót cặp phù hợp / tạm được nào
        assert result[side]["ndcg@5"] >= 0.95
        assert result[side]["noise"] <= 0.25  # ít gợi ý sai
    scores = result["score_by_label"]
    assert scores[2] > scores[1] > scores[0] + 0.3  # điểm % tách rõ theo mức phù hợp
    assert violations(result, yaml.safe_load(THRESHOLDS.read_text(encoding="utf-8"))) == []


@pytest.mark.parametrize("dataset", [DATASET, HOLDOUT], ids=["dataset", "holdout"])
def test_labels_reference_existing_jobs(dataset):
    jobs, cvs, labels = load(dataset)
    job_ids, cv_ids = {j.job_id for j in jobs}, {c.cv_id for c in cvs}
    assert all(c in cv_ids and j in job_ids and g in (1, 2) for (c, j), g in labels.items())
