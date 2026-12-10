package com.hr.user.cv.controller;

import java.util.List;
import java.util.Locale;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hr.user.cv.entity.Skill;
import com.hr.user.cv.enums.SkillStatus;
import com.hr.user.cv.repository.SkillRepository;

import lombok.RequiredArgsConstructor;

/** Danh sách kỹ năng để form CV gợi ý khi gõ (route /api/v1/skills của gateway). */
@RestController
@RequestMapping("/api/v1/skills")
@RequiredArgsConstructor
public class SkillController {

    private final SkillRepository skillRepository;

    public record SkillItem(Long id, String title, SkillStatus status) {
    }

    /** {@code GET /api/v1/skills?q=jav}: tối đa 20 kỹ năng bắt đầu bằng q (không phân biệt hoa thường). */
    @GetMapping
    public List<SkillItem> search(@RequestParam(name = "q", required = false) String q) {
        List<Skill> skills = q == null || q.isBlank()
                ? skillRepository.findTop50ByMergedIntoIdIsNullOrderByTitleAsc()
                : skillRepository.findTop20ByNormalizedTitleStartingWithAndMergedIntoIdIsNullOrderByTitleAsc(
                        q.trim().toLowerCase(Locale.ROOT));
        return skills.stream()
                .filter(skill -> skill.getStatus() != SkillStatus.REJECTED)
                .map(skill -> new SkillItem(skill.getId(), skill.getTitle(), skill.getStatus()))
                .toList();
    }
}
