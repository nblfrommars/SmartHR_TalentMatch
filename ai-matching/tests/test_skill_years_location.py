"""Số năm từng skill và địa điểm cấp cha đi từ event vào payload Qdrant (cách chấm mới)."""

from app.documents.cv import build_cv_document
from app.schemas.events import CvProfileData
from app.skills import get_normalizer
from tests.factories import make_cv, make_cv_profile


def test_cv_payload_has_skill_years_and_location_ids():
    snapshot = CvProfileData.model_validate(
        make_cv_profile(
            locationId="cau-giay",
            locationName="Cầu Giấy",
            locationParentId="ha-noi",
            skills=[
                {"skill": "ReactJS", "yearsOfExperience": 1},
                {"skill": "React", "yearsOfExperience": 3},  # cùng một skill, lấy năm lớn nhất
                {"skill": "MS Office", "yearsOfExperience": 0},
            ],
        )
    ).to_snapshot()
    payload = build_cv_document(snapshot).payload

    assert payload["skill_years"] == {"react": 3, "tin học văn phòng": 0}
    assert payload["location_ids"] == ["cau-giay", "ha-noi"]


def test_old_event_without_parent_location_still_works():
    payload = build_cv_document(make_cv("cv-1", locationId="cau-giay")).payload
    assert payload["location_ids"] == ["cau-giay"]
    assert payload["skill_years"]["java"] is None  # factory không ghi số năm


def test_non_it_aliases_and_related_groups():
    n = get_normalizer()
    assert n.normalize_many(["MS Office", "Khai báo thuế", "CSKH", "Sales", "English"]) == [
        "tin học văn phòng",
        "kê khai thuế",
        "chăm sóc khách hàng",
        "bán hàng",
        "tiếng anh",
    ]
    assert "kế toán tổng hợp" in n.related["kế toán công nợ"]
    assert "illustrator" in n.related["photoshop"]
    assert "spring framework" in n.related["spring boot"]
    assert "java" not in n.related.get("javascript", [])  # khác nhau, không gần đúng
