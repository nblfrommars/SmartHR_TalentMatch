package com.hr.user.cv.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import com.hr.user.cv.enums.EduLevel;

@Entity
@Table(name = "cv_profile")
@Getter
@Setter
@NoArgsConstructor
public class CVProfile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "position_id")
    private Long positionId;

    /** Danh mục địa điểm cũ của user-cv (id số). Giữ để tương thích, CV mới dùng {@link #locationId}. */
    @Column(name = "work_location_id")
    private Long workLocationId;

    /** Id địa điểm trong danh mục của job-service ({@code GET /api/v1/jobs/locations}), cùng loại với job. */
    @Column(name = "location_id")
    private UUID locationId;

    /** Ứng viên cho phép HR tìm thấy CV qua chức năng tìm ứng viên (ai-matching). Mặc định tắt. */
    @Column(name = "is_searchable", nullable = false, columnDefinition = "boolean not null default false")
    private boolean searchable = false;

    @Column(name = "image_attachment_id")
    private UUID imageAttachmentId;

    @Column(name = "cv_attachment_id")
    private UUID cvAttachmentId;

    @Column(name = "summary", columnDefinition = "TEXT")
    private String summary;

    @Column(name = "edu_level")
    @Enumerated(EnumType.STRING)
    private EduLevel eduLevel;

    @Column(name = "education")
    private String education;

    @OneToMany(mappedBy = "cvProfile", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CVSkill> skills = new ArrayList<>();

    public void addSkill(Skill skill, Integer yearsOfExperience) {
        CVSkill cvSkill = new CVSkill();
        cvSkill.setCvProfile(this);
        cvSkill.setSkill(skill);
        cvSkill.setYearsOfExperience(yearsOfExperience);
        skills.add(cvSkill);
    }

    public void removeSkill(Long skillId) {
        skills.removeIf(cs -> cs.getSkill().getId().equals(skillId));
    }
}
