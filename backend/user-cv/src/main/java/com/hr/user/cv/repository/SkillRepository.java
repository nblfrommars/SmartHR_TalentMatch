package com.hr.user.cv.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.hr.user.cv.entity.Skill;
import com.hr.user.cv.enums.SkillStatus;

@Repository
public interface SkillRepository extends JpaRepository<Skill, Long> {

    Optional<Skill> findByNormalizedTitle(String normalizedTitle);

    /** Ô gợi ý khi chưa gõ gì. */
    List<Skill> findTop50ByStatusAndMergedIntoIdIsNullOrderByTitleAsc(SkillStatus status);
}
