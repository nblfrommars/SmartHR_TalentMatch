package com.hr.user.cv.skill;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.hr.user.cv.entity.Skill;
import com.hr.user.cv.entity.SkillAlias;
import com.hr.user.cv.enums.SkillStatus;
import com.hr.user.cv.repository.SkillAliasRepository;
import com.hr.user.cv.repository.SkillRepository;

import lombok.RequiredArgsConstructor;

/**
 * Đưa danh mục chuẩn vào bảng {@code skill} / {@code skill_alias} và gộp các kỹ năng trùng đã lưu từ trước
 * ("ReactJS", "React.js" -> "React"). Chạy lại nhiều lần cho cùng kết quả.
 *
 * Gộp: CV có cả hai thì giữ một dòng với số năm lớn hơn. Dòng kỹ năng cũ không bị xóa mà trỏ sang kỹ năng chuẩn
 * ({@code merged_into_id}), nên form đang mở sẵn với skillId cũ vẫn lưu được.
 */
@Component
@RequiredArgsConstructor
public class SkillCatalogSync {

    private static final long LOCK_ID = 7_304_512_001L;

    private final SkillCatalog catalog;
    private final SkillRepository skillRepository;
    private final SkillAliasRepository aliasRepository;
    private final JdbcTemplate jdbc;

    public record Result(int catalogSize, int created, int merged) {
    }

    @Transactional
    public Result sync() {
        // Nhiều bản user-cv cùng khởi động: làm lần lượt, tự nhả khóa khi transaction kết thúc
        jdbc.query("select pg_advisory_xact_lock(?)", rs -> { }, LOCK_ID);

        Map<String, Skill> byTitle = new HashMap<>();
        skillRepository.findAll().forEach(skill -> byTitle.put(skill.getNormalizedTitle(), skill));
        Map<String, SkillAlias> aliases = new HashMap<>();
        aliasRepository.findAllWithSkill().forEach(alias -> aliases.put(alias.getExactKey(), alias));

        int created = 0;
        Map<SkillCatalog.Entry, Skill> targets = new LinkedHashMap<>();
        for (SkillCatalog.Entry entry : catalog.entries()) {
            String title = SkillService.normalizedTitle(entry.name());
            Skill skill = byTitle.get(title);
            if (skill == null) {
                skill = new Skill();
                created++;
            }
            skill.setTitle(entry.name());
            skill.setNameEn(entry.nameEn());
            skill.setGroupName(entry.group());
            skill.setStatus(SkillStatus.APPROVED);
            skill.setMergedIntoId(null);
            skill = skillRepository.save(skill);
            byTitle.put(title, skill);
            targets.put(entry, skill);
        }

        int merged = mergeDuplicates(byTitle, targets);
        syncAliases(byTitle, aliases, targets);
        return new Result(targets.size(), created, merged);
    }

    private int mergeDuplicates(Map<String, Skill> byTitle, Map<SkillCatalog.Entry, Skill> targets) {
        Set<Long> catalogIds = new HashSet<>();
        targets.values().forEach(skill -> catalogIds.add(skill.getId()));
        Map<Long, Long> merges = new LinkedHashMap<>();
        for (Skill skill : byTitle.values()) {
            if (catalogIds.contains(skill.getId())) {
                continue;
            }
            Optional<Skill> target = catalog.find(skill.getTitle()).map(targets::get);
            // Kỹ năng từng nằm trong danh mục nhưng nay bị bỏ ra: trở lại thành kỹ năng tự nhập
            if (skill.getStatus() == SkillStatus.APPROVED) {
                skill.setStatus(SkillStatus.PENDING);
            }
            Long targetId = target.map(Skill::getId).orElse(null);
            if (targetId != null && !targetId.equals(skill.getMergedIntoId())) {
                merges.put(skill.getId(), targetId);
            }
            skill.setMergedIntoId(targetId);
            skillRepository.save(skill);
        }
        skillRepository.flush();
        merges.forEach(this::moveCvSkills);
        return merges.size();
    }

    /** Chuyển các dòng CV từ kỹ năng trùng sang kỹ năng chuẩn; (user_id, skill_id) là duy nhất nên phải gộp trước. */
    private void moveCvSkills(Long from, Long to) {
        jdbc.update("""
                update cv_skill kept set years_of_experience = greatest(kept.years_of_experience, dup.years_of_experience)
                from cv_skill dup
                where kept.skill_id = ? and dup.skill_id = ? and kept.user_id = dup.user_id""", to, from);
        jdbc.update("""
                delete from cv_skill dup where dup.skill_id = ?
                and exists (select 1 from cv_skill kept where kept.skill_id = ? and kept.user_id = dup.user_id)""",
                from, to);
        jdbc.update("update cv_skill set skill_id = ? where skill_id = ?", to, from);
    }

    private void syncAliases(Map<String, Skill> byTitle, Map<String, SkillAlias> existing,
            Map<SkillCatalog.Entry, Skill> targets) {
        Map<String, Skill> wanted = new LinkedHashMap<>();
        Map<String, String> searchKeys = new HashMap<>();
        targets.forEach((entry, skill) -> entry.names().forEach(name -> {
            wanted.putIfAbsent(SkillNames.exactKey(name), skill);
            searchKeys.putIfAbsent(SkillNames.exactKey(name), SkillNames.plainKey(name));
        }));
        for (Skill skill : byTitle.values()) {
            String key = SkillNames.exactKey(skill.getTitle());
            if (skill.getStatus() != SkillStatus.APPROVED && skill.getMergedIntoId() == null && !key.isEmpty()) {
                wanted.putIfAbsent(key, skill);
                searchKeys.putIfAbsent(key, SkillNames.plainKey(skill.getTitle()));
            }
        }

        List<SkillAlias> stale = existing.entrySet().stream()
                .filter(item -> !wanted.containsKey(item.getKey())).map(Map.Entry::getValue).toList();
        aliasRepository.deleteAll(stale);
        wanted.forEach((key, skill) -> {
            SkillAlias alias = existing.get(key);
            if (alias == null) {
                aliasRepository.save(new SkillAlias(skill, key, searchKeys.get(key)));
            } else if (!alias.getSkill().getId().equals(skill.getId())) {
                alias.setSkill(skill);
            }
        });
    }
}
