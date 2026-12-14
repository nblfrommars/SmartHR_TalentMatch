"""Đưa tên skill về dạng chuẩn để sparse search (BM25) và điểm s_skill so khớp đúng.

Quy tắc (giống hệt cho job và CV):
1. Chuẩn hóa Unicode NFC, lowercase, bỏ khoảng trắng thừa.
2. "-" và "_" coi như khoảng trắng; bỏ dấu câu bao quanh (",", ";", "(", ...).
   Giữ lại ".", "+", "#", "/" bên trong vì chúng có nghĩa (node.js, c++, c#, ci/cd).
3. Tra danh mục skills_catalog.yaml (đa ngành, Việt - Anh). Gõ CÓ dấu thì phải đúng dấu ("hán" không
   phải "hàn"); gõ không dấu thì so bỏ dấu ("ke toan" là "kế toán"). Không thấy thì so bỏ khoảng
   trắng và dấu chấm ("react js", "type script").
4. Không có thì thử bỏ phần không thuộc tên kỹ năng, chỉ nhận nếu phần còn lại là skill đã biết:
   số phiên bản ("java 17", "java 8+"), mức độ ("excel nâng cao", "tiếng nhật n2"), từ dẫn
   ("thành thạo excel", "nhân viên bán hàng").
5. Vẫn không có thì giữ nguyên dạng đã làm sạch.
6. Một ô ghi nhiều skill ("postgresql/redis", "word, excel", "java (spring boot)") được tách
   (`split`) khi MỌI phần đều là skill đã biết, gồm cả ngoại ngữ viết liền với skill khác
   ("phiên dịch tiếng nhật"). Tên có sẵn trong danh mục ("ci/cd") không bị tách.

user-cv dùng CÙNG danh mục và CÙNG quy tắc (backend/user-cv/.../skill/SkillNames.java và
SkillCatalog.java): sửa quy tắc ở đây thì sửa cả bên đó. test_skill_catalog.py kiểm tra hai bản danh
mục giống nhau; tests/skill_cases.yaml là các ví dụ mà test của cả hai bên cùng chạy.
"""

import re
import unicodedata
from collections.abc import Iterable, Mapping
from functools import lru_cache
from pathlib import Path
from typing import Any

import yaml

from app.core.config import get_settings

_SEPARATORS = re.compile(r"[-_\u2010-\u2015\u200b\ufeff\s]+")
_EDGE_PUNCTUATION = " \t\n,;:!?()[]{}\"'`|•·*"
_NON_WORD = re.compile(r"[^\w]+")
# Từ đứng trước số phải có ít nhất 2 ký tự: "c1" không phải ngôn ngữ C, "bằng lái xe b3" không phải
# hạng B
_TRAILING_VERSION = re.compile(
    r"(?<=[^\s\d]{2})(?:\s*|\s+v|\s*(?:>=|>|≥)\s*)[0-9]+(?:[.,][0-9]+)*(?:\.x)?\+?(?:\s+lts)?$"
)
# Trình độ ngoại ngữ, chỉ bỏ khi phía trước là một thứ tiếng ("bằng lái xe c1" không phải trình độ)
_LANGUAGE_LEVEL = re.compile(r"\s+(?:trình độ\s+|trinh do\s+)?(?:n[1-5]|[abc][12])\+?$")
_LANGUAGE = "tiếng "
_LANGUAGE_WORD = re.compile(
    r"(?:^|(?<=\s))(?:tiếng|tieng)\s+\S+(?:\s+(?:n[1-5]|[abc][12])(?=\s|$))?"
)
_LEADING_WORDS = (
    "thành thạo",
    "sử dụng thành thạo",
    "sử dụng tốt",
    "sử dụng",
    "biết sử dụng",
    "biết",
    "có kinh nghiệm",
    "kinh nghiệm",
    "kiến thức về",
    "kiến thức",
    "kỹ năng",
    "lập trình",
    "ngôn ngữ lập trình",
    "ngôn ngữ",
    "nhân viên",
    "chuyên viên",
    "thợ",
)
_TRAILING_WORDS = (
    "cơ bản",
    "nâng cao",
    "thành thạo",
    "chuyên sâu",
    "tốt",
    "khá",
    "giỏi",
    "basic",
    "advanced",
    "programming",
)
_MAX_STRIPPED_WORDS = 3
_MIN_COMPACT_LENGTH = 5
# Dấu ngăn nhiều skill trong một ô, từ rõ nhất tới ít rõ nhất. "6,5" là số, không phải danh sách
_LIST_SEPARATORS = (
    re.compile(r"[;|•·\n\r\t]+|[,:](?![0-9])"),
    re.compile(r"[/\\]+"),
    re.compile(r"&|\s[-+\u2010-\u2015]\s|\s(?:và|va|and|hoặc|hoac|or)\s"),
)
_PARENTHESES = re.compile(r"^([^(\[]*)[(\[]([^)\]]*)[)\]]?(.*)$", re.DOTALL)
# Tokenizer BM25 bỏ mọi ký tự không phải chữ/số, nên ký hiệu có nghĩa phải đổi thành chữ
_SPARSE_SYMBOLS = {"+": " plus ", "#": " sharp ", ".": " dot "}


def clean_skill(raw: str) -> str:
    text = unicodedata.normalize("NFC", raw).lower()
    text = _SEPARATORS.sub(" ", text)
    return text.strip(_EDGE_PUNCTUATION).removesuffix(".").strip(_EDGE_PUNCTUATION)


def plain_skill(cleaned: str) -> str:
    """Bỏ dấu tiếng Việt của tên đã qua clean_skill: "kế toán" -> "ke toan"."""
    decomposed = unicodedata.normalize("NFD", cleaned.replace("đ", "d"))
    return "".join(c for c in decomposed if unicodedata.category(c) != "Mn")


def _compact(key: str) -> str:
    return key.replace(" ", "").replace(".", "")


def _with_plain(words: Iterable[str]) -> tuple[str, ...]:
    """Kèm dạng không dấu, từ dài trước ("sử dụng thành thạo" trước "sử dụng")."""
    both = {form for word in words for form in (word, plain_skill(word))}
    return tuple(sorted(both, key=lambda word: (-len(word), word)))


_LEADING = _with_plain(_LEADING_WORDS)
_TRAILING = _with_plain(_TRAILING_WORDS)


def _without_qualifier(key: str) -> str:
    """Bỏ MỘT từ dẫn hoặc từ chỉ mức độ; không có thì trả nguyên."""
    for word in _LEADING:
        if key.startswith(word + " "):
            return key[len(word) + 1 :]
    for word in _TRAILING:
        if key.endswith(" " + word):
            return key[: -len(word) - 1]
    return key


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
        self._compact = _compact_index(self._lookup)
        self._compact_plain = _compact_index(self._plain)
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
        """Tên chuẩn của MỘT skill. Ô có thể ghi nhiều skill thì dùng split / normalize_many."""
        key = clean_skill(raw)
        return self._known(key) or key

    def is_known(self, raw: str) -> bool:
        """Tên này có trong danh mục (kể cả cách viết khác, không dấu, kèm số phiên bản)."""
        return self._known(clean_skill(raw)) is not None

    def split(self, raw: str) -> list[str]:
        """Các skill (đã chuẩn hóa) ghi trong một ô: "PostgreSQL/Redis" -> postgresql, redis.

        Chỉ tách khi mọi phần đều có trong danh mục, nên không cắt vụn một tên lạ có dấu "/".
        """
        if found := self._resolve(unicodedata.normalize("NFC", raw).lower()):
            return list(dict.fromkeys(found))
        key = clean_skill(raw)
        return [key] if key else []

    def _resolve(self, text: str) -> list[str] | None:
        if known := self._known(clean_skill(text)):
            return [known]
        if match := _PARENTHESES.match(text):
            before, inside, after = match.groups()
            # Trong ngoặc là ghi chú ("java (cơ bản)") hoặc thêm skill ("java (spring boot)")
            outside = self._resolve(f"{before} {after}")
            return outside and [*outside, *(self._resolve(inside) or [])]
        if together := self._with_language(clean_skill(text)):
            return together
        for separator in _LIST_SEPARATORS:
            pieces = [piece for piece in separator.split(text) if clean_skill(piece)]
            if len(pieces) > 1 and (found := self._resolve_list(pieces)):
                return found
        return None

    def _with_language(self, key: str) -> list[str] | None:
        """Ngoại ngữ viết liền với skill khác: "phiên dịch tiếng nhật", "tiếng anh ielts 6.5"."""
        match = _LANGUAGE_WORD.search(key)
        if match is None:
            return None
        other = f"{key[: match.start()]} {key[match.end() :]}"
        found = [self._known(match.group()), self._known(clean_skill(other))]
        return found if all(found) else None

    def _resolve_list(self, pieces: list[str]) -> list[str] | None:
        """None nếu có phần không nhận ra. Phần chung được hiểu cho cả danh sách:
        "hàn tig/mig" -> hàn tig, hàn mig; "facebook/google ads" -> facebook ads, google ads.
        """
        first, last = clean_skill(pieces[0]).split(), clean_skill(pieces[-1]).split()
        result: list[str] = []
        for index, piece in enumerate(pieces):
            key = clean_skill(piece)
            found = None
            # Ghép phần chung trước: "bằng lái xe b2/c" là bằng lái xe C, không phải ngôn ngữ C
            if index > 0:
                heads = (" ".join(first[:n]) for n in range(len(first) - 1, 0, -1))
                found = self._first_known(f"{head} {key}" for head in heads)
            found = found or self._resolve(piece)
            if not found and index < len(pieces) - 1:
                tails = (" ".join(last[n:]) for n in range(1, len(last)))
                found = self._first_known(f"{key} {tail}" for tail in tails)
            if not found:
                return None
            result += found
        return result

    def _first_known(self, keys: Iterable[str]) -> list[str] | None:
        return next(([known] for key in keys if (known := self._known(key))), None)

    def _known(self, key: str) -> str | None:
        """Skill trong danh mục ứng với key, kể cả khi key kèm phiên bản, mức độ hoặc từ dẫn."""
        for _ in range(_MAX_STRIPPED_WORDS + 1):
            if not key:
                return None
            if known := self._find(key):
                return known
            if known := self._find(_TRAILING_VERSION.sub("", key)):
                return known
            known = self._find(_LANGUAGE_LEVEL.sub("", key))
            if known and known.startswith(_LANGUAGE):
                return known
            shorter = _without_qualifier(key)
            if shorter == key:
                return None
            key = shorter
        return None

    def _find(self, key: str) -> str | None:
        if key in self._lookup:
            return self._lookup[key]
        # Chỉ so bỏ dấu khi người dùng gõ không dấu
        unaccented = key == plain_skill(key)
        if unaccented and key in self._plain:
            return self._plain[key]
        compact = _compact(key)
        if len(compact) < _MIN_COMPACT_LENGTH:
            return None
        return self._compact.get(compact) or (
            self._compact_plain.get(compact) if unaccented else None
        )

    def variants(self, skill: str) -> set[str]:
        """Mọi cách viết đã biết của một skill ("kubernetes" -> {"kubernetes", "k8s", ...})."""
        canonical = self.normalize(skill)
        return {canonical, clean_skill(skill), *self._variants.get(canonical, set())}

    def normalize_many(self, raw_skills: Iterable[str]) -> list[str]:
        """Chuẩn hóa danh sách skill, tách ô ghi nhiều skill, bỏ rỗng và trùng lặp, giữ thứ tự."""
        result: dict[str, None] = {}
        for raw in raw_skills:
            for skill in self.split(raw):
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


def _compact_index(index: Mapping[str, str]) -> dict[str, str]:
    """Tên viết liền -> skill; bỏ những tên viết liền ứng với nhiều skill."""
    result: dict[str, str | None] = {}
    for key, canonical in index.items():
        compact = _compact(key)
        if len(compact) >= _MIN_COMPACT_LENGTH:
            same = result.setdefault(compact, canonical) == canonical
            result[compact] = canonical if same else None
    return {key: canonical for key, canonical in result.items() if canonical}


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


def merge_skill_years(
    normalizer: SkillNormalizer, skills: Iterable[tuple[str, float | None]]
) -> dict[str, float | None]:
    """Số năm của từng skill đã chuẩn hóa. Nhiều dòng cùng một skill thì lấy năm lớn nhất; ô ghi
    nhiều skill thì mỗi skill nhận số năm của ô đó. None = CV không ghi số năm.
    """
    merged: dict[str, float | None] = {}
    for raw, years in skills:
        for name in normalizer.split(raw):
            known = [y for y in (merged.get(name), years) if y is not None]
            merged[name] = max(known, default=None)
    return merged


@lru_cache
def get_normalizer() -> SkillNormalizer:
    path = get_settings().skills_catalog_path
    return SkillNormalizer.from_yaml(path, path.with_name("skills_related.yaml"))


def with_current_skill_names(payload: dict[str, Any]) -> dict[str, Any]:
    """Payload trong index với tên skill chuẩn hóa lại theo danh mục và quy tắc hiện tại.

    Point index từ trước khi danh mục đổi tên chuẩn (hoặc thêm cách viết) vẫn lưu tên cũ: đọc lại
    ở đây thì hai bên luôn so cùng một tên mà không phải index lại.
    """
    normalizer = get_normalizer()
    result = dict(payload)
    for key in ("skills", "project_skills", "required_skills", "nice_skills", "must_have_skills"):
        if payload.get(key):
            result[key] = normalizer.normalize_many(payload[key])
    if years := payload.get("skill_years"):
        result["skill_years"] = merge_skill_years(normalizer, years.items())
    return result
