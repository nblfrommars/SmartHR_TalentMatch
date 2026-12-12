"""Đưa tên skill về dạng chuẩn để sparse search (BM25) và điểm s_skill so khớp đúng.

Quy tắc (giống hệt cho job và CV):
1. Chuẩn hóa Unicode NFC, lowercase, bỏ khoảng trắng thừa.
2. "-" và "_" coi như khoảng trắng; bỏ dấu câu bao quanh (",", ";", "(", ...).
   Giữ lại ".", "+", "#", "/" bên trong vì chúng có nghĩa (node.js, c++, c#, ci/cd).
3. Tra danh mục skills_catalog.yaml (đa ngành, Việt - Anh). Gõ CÓ dấu thì phải đúng dấu ("hán" không
   phải "hàn"); gõ không dấu thì so bỏ dấu ("ke toan" là "kế toán").
4. Không có thì thử bỏ số phiên bản ở cuối ("vue 3", "java 17", "python 3.11"), chỉ nhận nếu phần
   còn lại là skill đã biết.
5. Vẫn không có thì giữ nguyên dạng đã làm sạch.

user-cv dùng CÙNG danh mục và CÙNG quy tắc (backend/user-cv/.../skill/SkillNames.java và
SkillCatalog.java): sửa quy tắc ở đây thì sửa cả bên đó. Danh mục bên user-cv là bản sao,
test_skill_catalog.py kiểm tra hai bản giống nhau.
"""

import re
import unicodedata
from collections.abc import Iterable, Mapping
from functools import lru_cache
from pathlib import Path

import yaml

from app.core.config import get_settings

_SEPARATORS = re.compile(r"[-_\s]+")
_EDGE_PUNCTUATION = " \t\n,;:!?()[]{}\"'`|"
_NON_WORD = re.compile(r"[^\w]+")
# Từ đứng trước số phải có ít nhất 2 ký tự: "c1" không phải ngôn ngữ C, "bằng lái xe b3" không phải
# hạng B
_TRAILING_VERSION = re.compile(r"(?<=[^\s\d]{2})(?:\s*|\s+v)\d+(?:\.\d+)*$")
# Tokenizer BM25 bỏ mọi ký tự không phải chữ/số, nên ký hiệu có nghĩa phải đổi thành chữ
_SPARSE_SYMBOLS = {"+": " plus ", "#": " sharp ", ".": " dot "}


def clean_skill(raw: str) -> str:
    text = unicodedata.normalize("NFC", raw).lower()
    text = _SEPARATORS.sub(" ", text)
    return text.strip(_EDGE_PUNCTUATION).strip()


def plain_skill(cleaned: str) -> str:
    """Bỏ dấu tiếng Việt của tên đã qua clean_skill: "kế toán" -> "ke toan"."""
    decomposed = unicodedata.normalize("NFD", cleaned.replace("đ", "d"))
    return "".join(c for c in decomposed if unicodedata.category(c) != "Mn")


def to_sparse_token(skill: str) -> str:
    """Biến skill đã chuẩn hóa thành MỘT token BM25.

    "spring boot" -> "spring_boot", "c++" -> "c_plus_plus", "node.js" -> "node_dot_js",
    "c#" -> "c_sharp", "ci/cd" -> "ci_cd". Không có bước này, BM25 sẽ cắt "node.js" thành
    "node" và "js", còn "c++" chỉ còn "c".
    """
    for symbol, word in _SPARSE_SYMBOLS.items():
        skill = skill.replace(symbol, word)
    return "_".join(_NON_WORD.sub(" ", skill).split())


class SkillNormalizer:
    def __init__(
        self,
        aliases: Mapping[str, Iterable[str]],
        related_groups: Iterable[Iterable[str]] = (),
    ) -> None:
        self._lookup: dict[str, str] = {}
        self._plain: dict[str, str] = {}
        self._variants: dict[str, set[str]] = {}
        for canonical, alias_list in aliases.items():
            canonical_key = clean_skill(canonical)
            for name in [canonical, *(alias_list or [])]:
                key = clean_skill(str(name))
                for index, index_key in ((self._lookup, key), (self._plain, plain_skill(key))):
                    existing = index.setdefault(index_key, canonical_key)
                    if existing != canonical_key:
                        raise ValueError(
                            f"Alias '{name}' bị map vào 2 skill: '{existing}' và '{canonical_key}'"
                        )
                self._variants.setdefault(canonical_key, {canonical_key}).add(key)
        self.related: dict[str, list[str]] = _related_map(self, related_groups)

    @classmethod
    def from_yaml(cls, path: Path, related_path: Path | None = None) -> "SkillNormalizer":
        groups: list = []
        if related_path is not None and related_path.exists():
            with related_path.open(encoding="utf-8") as f:
                groups = yaml.safe_load(f) or []
            if not isinstance(groups, list) or not all(isinstance(g, list) for g in groups):
                raise ValueError(f"{related_path} phải là danh sách các nhóm [skill, ...]")
        aliases = {
            entry["name"]: [x for x in (entry.get("en"), *(entry.get("aliases") or [])) if x]
            for entry in load_catalog(path)
        }
        return cls(aliases, [[str(x) for x in g] for g in groups])

    def normalize(self, raw: str) -> str:
        key = clean_skill(raw)
        if known := self._find(key):
            return known
        base = _TRAILING_VERSION.sub("", key)
        if base and base != key and (known := self._find(base)):
            return known
        return key

    def is_known(self, raw: str) -> bool:
        """Tên này có trong danh mục (kể cả cách viết khác, không dấu, kèm số phiên bản)."""
        return self.normalize(raw) in self._variants

    def _find(self, key: str) -> str | None:
        if key in self._lookup:
            return self._lookup[key]
        # Chỉ so bỏ dấu khi người dùng gõ không dấu
        return self._plain.get(key) if key == plain_skill(key) else None

    def variants(self, skill: str) -> set[str]:
        """Mọi cách viết đã biết của một skill ("kubernetes" -> {"kubernetes", "k8s", ...})."""
        canonical = self.normalize(skill)
        return {canonical, clean_skill(skill), *self._variants.get(canonical, set())}

    def normalize_many(self, raw_skills: Iterable[str]) -> list[str]:
        """Chuẩn hóa danh sách skill, bỏ rỗng và trùng lặp, giữ thứ tự xuất hiện."""
        result: dict[str, None] = {}
        for raw in raw_skills:
            skill = self.normalize(raw)
            if skill:
                result.setdefault(skill)
        return list(result)


def load_catalog(path: Path) -> list[dict]:
    """Danh mục skill: danh sách {name, en, group, aliases}."""
    with path.open(encoding="utf-8") as f:
        data = yaml.safe_load(f) or []
    if not isinstance(data, list) or not all(
        isinstance(e, dict) and isinstance(e.get("name"), str) for e in data
    ):
        raise ValueError(f"{path} phải là danh sách {{name, en, group, aliases}}")
    names = [clean_skill(e["name"]) for e in data]
    if duplicated := {n for n in names if names.count(n) > 1}:
        raise ValueError(f"{path} có tên bị lặp: {sorted(duplicated)}")
    return data


def _related_map(
    normalizer: "SkillNormalizer", groups: Iterable[Iterable[str]]
) -> dict[str, list[str]]:
    """skill -> các skill gần đúng với nó (đã chuẩn hóa; một skill có thể thuộc nhiều nhóm)."""
    result: dict[str, dict[str, None]] = {}
    for group in groups:
        members = normalizer.normalize_many(group)
        for skill in members:
            bucket = result.setdefault(skill, {})
            for other in members:
                if other != skill:
                    bucket.setdefault(other)
    return {skill: list(others) for skill, others in result.items()}


@lru_cache
def get_normalizer() -> SkillNormalizer:
    path = get_settings().skills_catalog_path
    return SkillNormalizer.from_yaml(path, path.with_name("skills_related.yaml"))
