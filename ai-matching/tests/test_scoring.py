import math
from datetime import UTC, datetime, timedelta

import pytest
from pydantic import ValidationError

from app.explain.template import explain_for_candidate, explain_for_recruiter
from app.retrieval.config import RetrievalConfig, get_retrieval_config
from app.retrieval.scoring import (
    Breakdown,
    calibrate,
    exp_score,
    level_fit,
    level_score,
    location_score,
    passes_hard_rules,
    recency_score,
    score_pair,
    skill_match,
    year_factor,
)

NOW = datetime(2026, 11, 22, tzinfo=UTC)
CONFIG = get_retrieval_config()


def test_weights_yaml_is_valid():
    assert CONFIG.tau == 0.5
    assert CONFIG.weights.semantic == 0.35
    assert CONFIG.weights.skill == 0.35
    assert CONFIG.semantic_range("openai") == (0.40, 0.80)
    assert CONFIG.semantic_range("unknown") == (0.0, 1.0)


def test_weights_must_sum_to_one():
    data = CONFIG.model_dump()
    data["weights"]["semantic"] = 0.9
    with pytest.raises(ValidationError, match="Tổng trọng số"):
        RetrievalConfig.model_validate(data)


def test_calibrate():
    assert calibrate(0.40, 0.40, 0.80) == 0.0
    assert calibrate(0.60, 0.40, 0.80) == pytest.approx(0.5)
    assert calibrate(0.95, 0.40, 0.80) == 1.0
    assert calibrate(0.10, 0.40, 0.80) == 0.0
    assert calibrate(-0.2, 0.0, 1.0) == 0.0


def test_year_factor():
    assert year_factor(5, 0, CONFIG) == 1.0  # job không yêu cầu kinh nghiệm
    assert year_factor(3, 3, CONFIG) == 1.0
    assert year_factor(6, 3, CONFIG) == 1.0
    assert year_factor(0, 2, CONFIG) == pytest.approx(0.6 + 0.4 * 0.25)  # 0 năm = nửa năm
    assert year_factor(1, 2, CONFIG) == pytest.approx(0.8)
    assert year_factor(None, 2, CONFIG) == pytest.approx(0.8)  # không ghi số năm: trung lập


def test_skill_match_exact():
    m = skill_match(
        ["java", "kafka", "docker"],
        required=["java", "spring boot", "kafka", "postgresql"],
        nice=["docker", "aws"],
        must_have=["java", "spring boot"],
        config=CONFIG,
        skill_years={"java": 3, "kafka": 3, "docker": 1},
        min_years=3,
    )
    assert m.matched == ["java", "kafka"]
    assert m.missing == ["spring boot", "postgresql"]
    assert m.nice_matched == ["docker"]
    assert m.missing_must_have == ["spring boot"]
    assert m.coverage == 0.5
    assert m.relevant_years == 3
    assert math.isclose(m.score, 0.5 + 0.1 * 0.5)


def test_skill_years_change_the_score():
    def score(years):
        return skill_match(
            ["kế toán tổng hợp"],
            ["kế toán tổng hợp"],
            [],
            [],
            CONFIG,
            skill_years={"kế toán tổng hợp": years},
            min_years=3,
        ).score

    assert score(3) == 1.0
    assert score(1) < score(2) < score(3)
    assert score(0) == pytest.approx(0.6 + 0.4 * 0.5 / 3)


def test_relevant_years_ignore_unrelated_skills():
    # Excel 6 năm không làm tăng kinh nghiệm cho tin kế toán tổng hợp
    m = skill_match(
        ["excel", "kế toán tổng hợp"],
        ["kế toán tổng hợp", "misa"],
        [],
        [],
        CONFIG,
        skill_years={"excel": 6, "kế toán tổng hợp": 1},
        min_years=3,
    )
    assert m.relevant_years == 1
    assert exp_score(m.relevant_years, 3) == pytest.approx(1 / 3)


def test_related_skill_gets_partial_credit_but_not_must_have():
    related = {"spring boot": ["spring framework"], "spring framework": ["spring boot"]}
    m = skill_match(
        ["java", "spring framework"],
        ["java", "spring boot"],
        [],
        ["spring boot"],
        CONFIG,
        skill_years={"java": 2, "spring framework": 2},
        min_years=2,
        related=related,
    )
    assert m.matched == ["java"]
    assert m.related == {"spring boot": "spring framework"}
    assert m.missing == []
    assert m.coverage == 0.75
    assert m.score == pytest.approx((1 + 0.5) / 2)
    assert m.missing_must_have == ["spring boot"]  # must_have phải khớp đúng


def test_skill_match_caps_at_one_and_handles_no_requirements():
    full = skill_match(["a", "b"], ["a"], ["b"], [], CONFIG, min_years=0)
    assert full.score == 1.0
    empty = skill_match([], [], [], [], CONFIG)
    assert empty.score == 1.0 and empty.coverage == 1.0


@pytest.mark.parametrize(
    ("cv", "job", "expected"),
    [
        ("SENIOR", "SENIOR", 1.0),
        ("LEAD", "SENIOR", 0.8),  # thừa 1 bậc
        ("LEAD", "MIDDLE", 0.6),  # thừa 2 bậc
        ("MANAGER", "JUNIOR", 0.3),  # thừa nhiều
        ("MIDDLE", "SENIOR", 0.4),  # thiếu 1 bậc: trừ nặng hơn thừa 1 bậc
        ("JUNIOR", "SENIOR", 0.0),
        (None, "SENIOR", 0.5),
        ("SENIOR", None, 0.5),
    ],
)
def test_level_score(cv, job, expected):
    assert level_score(cv, job) == expected


def test_level_fit_labels():
    assert [level_fit(v) for v in (1.0, 0.8, 0.6, 0.3, 0.5, 0.4, 0.0)] == [
        "match",
        "above",
        "above",
        "above",
        "unknown",
        "below",
        "below",
    ]


def test_exp_score():
    assert exp_score(4, 3) == 1.0
    assert exp_score(1.5, 3) == 0.5
    assert exp_score(None, 3) == 0.5
    assert exp_score(None, None) == 1.0
    assert exp_score(0, 0) == 1.0


def test_location_score():
    cv = {"location_ids": ["cau-giay", "ha-noi"]}
    assert location_score(cv, {"location_ids": ["cau-giay", "ha-noi"]}) == 1.0
    assert location_score(cv, {"location_ids": ["hoan-kiem", "ha-noi"]}) == 0.85
    assert (
        location_score({"location_ids": ["ha-noi"]}, {"location_ids": ["hoan-kiem", "ha-noi"]})
        == 0.85
    )
    assert location_score(cv, {"location_ids": ["quan-7", "hcm"]}) == 0.2
    assert location_score(cv, {"location_ids": ["quan-7", "hcm"], "work_mode": "REMOTE"}) == 1.0
    assert location_score({}, {"location_ids": ["quan-7", "hcm"]}) == 0.5
    # CV index từ trước (chưa có location_ids): trùng quận thì chắc, còn lại không biết -> trung lập
    assert location_score({"location_id": "quan-7"}, {"location_ids": ["quan-7", "hcm"]}) == 1.0
    assert location_score({"location_id": "quan-1"}, {"location_ids": ["quan-7", "hcm"]}) == 0.5
    assert (
        location_score({"location_ids": ["hcm"]}, {"location_ids": ["cau-giay", "ha-noi"]}) == 0.2
    )


def test_recency_score():
    assert recency_score(NOW.isoformat(), NOW, 30) == 1.0
    assert math.isclose(recency_score((NOW - timedelta(days=30)).isoformat(), NOW, 30), math.e**-1)
    assert recency_score(None, NOW, 30) == 0.5
    assert recency_score((NOW + timedelta(days=1)).isoformat(), NOW, 30) == 1.0


def test_score_pair_falls_back_to_old_years_field():
    # Point index trước khi có skill_years vẫn chấm được kinh nghiệm
    job = {"required_skills": ["java"], "min_years_exp": 4, "level": "MIDDLE"}
    old = {"skills": ["java"], "years_experience": 2, "level": "MIDDLE"}
    breakdown, _ = score_pair(job, old, 0.5, NOW, CONFIG, None)
    assert breakdown.exp == 0.5 and breakdown.level_gap == 0


def _breakdown(**kw):
    base = dict(semantic=1.0, skill=1.0, level=1.0, exp=1.0, location=1.0, recency=1.0)
    base.update(kw)
    return Breakdown(**base)


def test_final_score_uses_weights():
    assert math.isclose(_breakdown().final(CONFIG), 1.0)
    assert math.isclose(_breakdown(skill=0.0).final(CONFIG), 0.65)


def test_hard_rules():
    ok = skill_match(["java"], ["java"], [], [], CONFIG)
    no_must = skill_match(["java"], ["java", "go"], [], ["go"], CONFIG)
    half = skill_match(["java"], ["java", "go"], [], [], CONFIG)
    third = skill_match(["java"], ["java", "go", "rust"], [], [], CONFIG)

    assert passes_hard_rules(_breakdown(), ok, CONFIG)
    assert not passes_hard_rules(_breakdown(), no_must, CONFIG)
    assert passes_hard_rules(_breakdown(), half, CONFIG)
    assert not passes_hard_rules(_breakdown(), third, CONFIG)  # đáp ứng dưới một nửa
    low = _breakdown(semantic=0, skill=0.5, level=0, exp=0, location=0, recency=0)
    assert not passes_hard_rules(low, ok, CONFIG)  # final 0.175 < tau


@pytest.mark.parametrize(
    ("gap", "passed"), [(0, True), (-1, True), (-2, False), (2, True), (3, False), (None, True)]
)
def test_level_gap_hard_rule(gap, passed):
    ok = skill_match(["java"], ["java"], [], [], CONFIG)
    assert passes_hard_rules(_breakdown(level_gap=gap), ok, CONFIG) is passed


def test_explanations():
    skills = skill_match(["java", "docker"], ["java", "kafka"], ["docker"], [], CONFIG)
    user = explain_for_candidate(skills, _breakdown(exp=0.5))
    assert user.match_summary.startswith("Bạn có 1/2 kỹ năng bắt buộc (java). Còn thiếu: kafka.")
    # Kỹ năng Điểm cộng (docker) là tiêu chí ngầm: ứng viên không thấy, HR thì thấy
    assert "docker" not in user.match_summary and user.nice_to_have_matched == []
    assert "kinh nghiệm" in user.match_summary
    assert user.suggestion == "Bổ sung kinh nghiệm hoặc dự án có dùng kafka."

    hr = explain_for_recruiter(skills, _breakdown())
    assert hr.match_summary.startswith("Ứng viên có 1/2 kỹ năng bắt buộc")
    assert "docker" in hr.match_summary and hr.nice_to_have_matched == ["docker"]
    assert hr.suggestion is None


def test_explanations_mention_related_skills_level_and_location():
    related = {"spring boot": ["spring framework"]}
    skills = skill_match(
        ["java", "spring framework"], ["java", "spring boot"], [], [], CONFIG, related=related
    )
    user = explain_for_candidate(skills, _breakdown(level=0.4, location=0.2))
    assert "Bạn có 1/2 kỹ năng bắt buộc (java). Gần đúng: spring framework ≈ spring boot." in (
        user.match_summary
    )
    assert user.related_skills == ["spring framework ≈ spring boot"]
    assert "Cấp bậc thấp hơn yêu cầu." in user.match_summary
    assert "Khác tỉnh/thành" in user.match_summary
    assert user.suggestion == "Bổ sung kinh nghiệm hoặc dự án có dùng spring boot."
