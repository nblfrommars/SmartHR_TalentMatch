package com.hr.user.cv.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hr.user.cv.entity.Skill;
import com.hr.user.cv.enums.SkillStatus;
import com.hr.user.cv.skill.SkillService;

import lombok.RequiredArgsConstructor;

/** Gợi ý kỹ năng cho form CV và form đăng tin (route /api/v1/skills của gateway). */
@RestController
@RequestMapping("/api/v1/skills")
@RequiredArgsConstructor
public class SkillController {

    private static final int MAX_QUERY_LENGTH = 100;

    private final SkillService skillService;

    public record SkillItem(Long id, String title, SkillStatus status, String titleEn, String group) {

        static SkillItem of(Skill skill) {
            return skill == null ? null : new SkillItem(skill.getId(), skill.getTitle(), skill.getStatus(),
                    skill.getNameEn(), skill.getGroupName());
        }
    }

    public record SkillCheckResponse(SkillItem match, List<SkillItem> parts, List<SkillItem> similar) {
    }

    /**
     * {@code GET /api/v1/skills?q=reactjs}: tối đa 20 kỹ năng có tên hoặc cách viết khác chứa q, không phân biệt
     * hoa thường và dấu ("ke toan" ra "Kế toán").
     */
    @GetMapping
    public List<SkillItem> search(@RequestParam(name = "q", required = false) String q) {
        return skillService.search(limit(q)).stream().map(SkillItem::of).toList();
    }

    /**
     * {@code GET /api/v1/skills/check?name=Postgre SQl}: {@code match} là kỹ năng chuẩn ứng với tên vừa gõ (null
     * nếu chưa có trong danh mục), {@code parts} là các kỹ năng chuẩn khi gõ nhiều kỹ năng vào một ô
     * ("PostgreSQL/Redis"), {@code similar} là tối đa 3 tên gần giống để hỏi lại người dùng.
     */
    @GetMapping("/check")
    public SkillCheckResponse check(@RequestParam(name = "name") String name) {
        SkillService.SkillCheck result = skillService.check(limit(name));
        return new SkillCheckResponse(SkillItem.of(result.match()),
                result.parts().stream().map(SkillItem::of).toList(),
                result.similar().stream().map(SkillItem::of).toList());
    }

    private static String limit(String text) {
        return text == null || text.length() <= MAX_QUERY_LENGTH ? text : text.substring(0, MAX_QUERY_LENGTH);
    }
}
