package com.hr.user.cv.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Một cách viết của kỹ năng (gồm cả tên chính): "ReactJS", "react.js" đều trỏ về "React". */
@Entity
@Table(name = "skill_alias",
        uniqueConstraints = @UniqueConstraint(name = "uk_skill_alias_exact_key", columnNames = "exact_key"),
        indexes = @Index(name = "idx_skill_alias_skill", columnList = "skill_id"))
@Getter
@Setter
@NoArgsConstructor
public class SkillAlias {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "skill_id", nullable = false)
    private Skill skill;

    /** Dạng so khớp, còn dấu (SkillNames.exactKey). */
    @Column(name = "exact_key", nullable = false)
    private String exactKey;

    /** Dạng bỏ dấu để tìm trong ô gợi ý (SkillNames.plainKey). */
    @Column(name = "search_key", nullable = false)
    private String searchKey;

    @Column(name = "display_name")
    private String displayName;

    @Column(name = "admin_managed", nullable = false, columnDefinition = "boolean default false")
    private boolean adminManaged;

    @Column(name = "disabled", nullable = false, columnDefinition = "boolean default false")
    private boolean disabled;

    public SkillAlias(Skill skill, String exactKey, String searchKey) {
        this.skill = skill;
        this.exactKey = exactKey;
        this.searchKey = searchKey;
    }
}
