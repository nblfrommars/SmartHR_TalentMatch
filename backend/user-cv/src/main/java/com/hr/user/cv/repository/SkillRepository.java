package com.hr.user.cv.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.hr.user.cv.entity.Skill;
import com.hr.user.cv.enums.SkillStatus;

@Repository
public interface SkillRepository extends JpaRepository<Skill, Long> {

    Optional<Skill> findByNormalizedTitle(String normalizedTitle);

    Optional<Skill> findByCatalogTitle(String catalogTitle);

    @Query("""
            select s from Skill s
            where s.mergedIntoId is null
              and (lower(s.title) like :titlePattern escape '\\'
                   or exists (select a.id from SkillAlias a
                              where a.skill = s and a.disabled = false
                                and a.searchKey like :aliasPattern escape '\\'))
            """)
    Page<Skill> searchForAdmin(@Param("titlePattern") String titlePattern,
            @Param("aliasPattern") String aliasPattern, Pageable page);

    /** Ô gợi ý khi chưa gõ gì. */
    List<Skill> findTop50ByStatusAndMergedIntoIdIsNullOrderByTitleAsc(SkillStatus status);
}
