package com.hr.user.cv.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Sort;

import com.hr.user.cv.entity.SkillAlias;

public interface SkillAliasRepository extends JpaRepository<SkillAlias, Long> {

    @Query("select a from SkillAlias a join fetch a.skill where a.exactKey = :key")
    Optional<SkillAlias> findByExactKey(@Param("key") String key);

    @Query("select a from SkillAlias a join fetch a.skill")
    List<SkillAlias> findAllWithSkill();

    List<SkillAlias> findBySkillIdAndDisabledFalse(Long skillId, Sort sort);

    /**
     * Cách viết có chứa {@code pattern} (đã bỏ dấu, đã escape). Kỹ năng người dùng tự nhập chỉ hiện khi đã có ít
     * nhất {@code minUses} CV dùng, để tên gõ sai hoặc tên rác không lan sang người khác.
     */
    @Query("""
            select a from SkillAlias a join fetch a.skill s
            where a.searchKey like :pattern escape '\\'
              and a.disabled = false
              and s.mergedIntoId is null
              and (s.status = com.hr.user.cv.enums.SkillStatus.APPROVED
                   or (s.status = com.hr.user.cv.enums.SkillStatus.PENDING
                       and (select count(cs) from CVSkill cs where cs.skill = s) >= :minUses))
            order by length(a.searchKey), a.searchKey""")
    List<SkillAlias> search(@Param("pattern") String pattern, @Param("minUses") long minUses, Pageable page);
}
