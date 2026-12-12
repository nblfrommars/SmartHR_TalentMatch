"""Danh mục kỹ năng đa ngành dùng chung với user-cv. Các ví dụ nhận diện tên ở đây trùng với
SkillCatalogTest của user-cv: hai bên phải ra cùng kết quả."""

from pathlib import Path

import pytest
import yaml

from app.core.config import get_settings
from app.retrieval.service import with_current_skill_names
from app.skills import get_normalizer
from app.skills.normalizer import SkillNormalizer, clean_skill, load_catalog, plain_skill

CATALOG = get_settings().skills_catalog_path
ROOT = Path(__file__).resolve().parents[2]
COPY = ROOT / "backend/user-cv/src/main/resources/skills/skills_catalog.yaml"


def test_user_cv_copy_is_identical():
    if not COPY.parent.parent.exists():
        pytest.skip("không có mã nguồn user-cv (chỉ chạy được trong repo)")
    assert COPY.read_bytes() == CATALOG.read_bytes(), (
        f"Danh mục hai bên khác nhau, chạy: cp {CATALOG} {COPY}"
    )


def test_catalog_entries_are_complete():
    entries = load_catalog(CATALOG)
    assert len(entries) > 600
    for entry in entries:
        assert set(entry) == {"name", "en", "group", "aliases"}, entry
        assert 0 < len(entry["name"]) <= 50  # giới hạn của job-service
        assert entry["en"] and entry["group"], entry
        assert all(isinstance(a, str) and 0 < len(a) <= 100 for a in entry["aliases"]), entry


def test_every_spelling_leads_back_to_its_skill():
    normalizer = get_normalizer()
    for entry in load_catalog(CATALOG):
        canonical = clean_skill(entry["name"])
        for name in [entry["name"], entry["en"], *entry["aliases"]]:
            assert normalizer.normalize(name) == canonical, name
            assert normalizer.normalize(plain_skill(clean_skill(name))) == canonical, name


@pytest.mark.parametrize(
    ("raw", "expected"),
    [
        ("ReactJS", "react"),
        ("react.js", "react"),
        ("React 18", "react"),
        ("k8s", "kubernetes"),
        ("Spring_Boot", "spring boot"),
        ("ke toan", "kế toán"),
        ("KẾ TOÁN", "kế toán"),
        ("Accounting", "kế toán"),
        ("C#", "c#"),
        ("C++", "c++"),
        ("pha che ca phe", "pha chế cà phê"),
        ("Java 17", "java"),
        ("JavaScript", "javascript"),
    ],
)
def test_recognizes_other_spellings(raw, expected):
    assert get_normalizer().normalize(raw) == expected


# C1 là trình độ ngoại ngữ, "hạng B3" không phải "hạng B": bỏ số chỉ khi phía trước là một từ
@pytest.mark.parametrize("raw", ["Kế toàn", "Thổi thủy tinh", "2024", "C1", "Bằng lái xe B3"])
def test_unknown_or_wrongly_accented_names_are_not_matched(raw):
    assert not get_normalizer().is_known(raw)
    assert get_normalizer().normalize(raw) == clean_skill(raw)


def test_same_spelling_without_accents_in_two_skills_is_rejected():
    with pytest.raises(ValueError, match="2 skill"):
        SkillNormalizer({"golang": ["go"], "cờ vây": ["gò"]})


def test_related_skills_are_all_in_the_catalog():
    groups = yaml.safe_load(CATALOG.with_name("skills_related.yaml").read_text(encoding="utf-8"))
    normalizer = get_normalizer()
    unknown = [s for g in groups for s in g if clean_skill(s) != normalizer.normalize(s)]
    assert unknown == []
    assert all(normalizer.is_known(s) for g in groups for s in g)


def test_payload_indexed_with_old_names_is_read_with_current_names():
    payload = {
        "skills": ["reactjs", "react", "pha ca phe"],
        "skill_years": {"reactjs": 4, "react": None, "pha ca phe": 2},
        "must_have_skills": [],
        "title": "giữ nguyên",
    }
    result = with_current_skill_names(payload)
    assert result["skills"] == ["react", "pha chế cà phê"]
    assert result["skill_years"] == {"react": 4, "pha chế cà phê": 2}
    assert result["title"] == "giữ nguyên"
    assert payload["skills"] == ["reactjs", "react", "pha ca phe"]
