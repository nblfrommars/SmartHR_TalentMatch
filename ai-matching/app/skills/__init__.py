"""Chuẩn hóa skill (taxonomy, alias) dùng chung cho job và CV."""

from app.skills.normalizer import (
    SkillNormalizer,
    get_normalizer,
    merge_skill_years,
    to_sparse_token,
    with_current_skill_names,
)

__all__ = [
    "SkillNormalizer",
    "get_normalizer",
    "merge_skill_years",
    "to_sparse_token",
    "with_current_skill_names",
]
