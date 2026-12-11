"""Giải thích kết quả match bằng template (không cần LLM).

Đây là bản giải thích mặc định và cũng là đường lui khi LLM lỗi/chậm (graceful degradation).
Bản LLM (gpt-4o-mini) ở bước sau chỉ viết lại match_summary cho tự nhiên hơn; matched_skills /
missing_skills luôn do code tính.
"""

from typing import Literal

from pydantic import BaseModel

from app.retrieval.scoring import Breakdown, SkillMatch, level_fit


class Explanation(BaseModel):
    match_summary: str
    matched_skills: list[str]
    missing_skills: list[str]
    nice_to_have_matched: list[str]
    # skill bắt buộc chỉ có gần đúng: "skill của CV ≈ skill của job"
    related_skills: list[str] = []
    suggestion: str | None = None
    # "llm": match_summary / suggestion do LLM viết lại; các danh sách skill luôn do code tính
    source: Literal["template", "llm"] = "template"


def related_labels(skills: SkillMatch) -> list[str]:
    return [f"{have} ≈ {wanted}" for wanted, have in skills.related.items()]


def _skill_sentence(subject: str, skills: SkillMatch, *, include_nice: bool = True) -> str:
    total = len(skills.matched) + len(skills.related) + len(skills.missing)
    if total == 0:
        return "Job không yêu cầu kỹ năng bắt buộc cụ thể."
    sentence = f"{subject} có {len(skills.matched)}/{total} kỹ năng bắt buộc"
    if skills.matched:
        sentence += f" ({', '.join(skills.matched)})"
    sentence += "."
    if skills.related:
        sentence += f" Gần đúng: {', '.join(related_labels(skills))}."
    if skills.missing:
        sentence += f" Còn thiếu: {', '.join(skills.missing)}."
    if include_nice and skills.nice_matched:
        sentence += f" Có thêm kỹ năng cộng điểm: {', '.join(skills.nice_matched)}."
    return sentence


def _fit_notes(breakdown: Breakdown) -> list[str]:
    notes = []
    fit = level_fit(breakdown.level)
    if fit == "match":
        notes.append("Cấp bậc phù hợp.")
    elif fit == "below":
        notes.append("Cấp bậc thấp hơn yêu cầu.")
    elif fit == "above" and breakdown.level < 0.8:
        notes.append("Cấp bậc cao hơn nhiều so với vị trí.")
    if breakdown.exp < 1.0:
        notes.append("Số năm kinh nghiệm ở các kỹ năng liên quan có thể chưa đạt yêu cầu.")
    if breakdown.location < 0.5:
        notes.append("Khác tỉnh/thành với nơi làm việc.")
    return notes


def explain_for_candidate(skills: SkillMatch, breakdown: Breakdown) -> Explanation:
    """Giải thích cho User: vì sao job này được gợi ý.

    Kỹ năng "Điểm cộng" (nice-to-have) là tiêu chí ngầm của HR: không nhắc tới với ứng viên.
    """
    summary = " ".join([_skill_sentence("Bạn", skills, include_nice=False), *_fit_notes(breakdown)])
    to_learn = [*skills.missing, *skills.related][:3]
    suggestion = (
        f"Bổ sung kinh nghiệm hoặc dự án có dùng {', '.join(to_learn)}." if to_learn else None
    )
    return Explanation(
        match_summary=summary,
        matched_skills=skills.matched,
        missing_skills=skills.missing,
        nice_to_have_matched=[],
        related_skills=related_labels(skills),
        suggestion=suggestion,
    )


def explain_for_recruiter(skills: SkillMatch, breakdown: Breakdown) -> Explanation:
    """Giải thích cho HR: vì sao ứng viên này phù hợp với job."""
    summary = " ".join([_skill_sentence("Ứng viên", skills), *_fit_notes(breakdown)])
    return Explanation(
        match_summary=summary,
        matched_skills=skills.matched,
        missing_skills=skills.missing,
        nice_to_have_matched=skills.nice_matched,
        related_skills=related_labels(skills),
    )
