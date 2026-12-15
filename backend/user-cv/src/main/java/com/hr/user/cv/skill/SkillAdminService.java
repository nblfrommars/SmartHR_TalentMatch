package com.hr.user.cv.skill;

import java.util.List;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.entity.Skill;
import com.hr.user.cv.entity.SkillAlias;
import com.hr.user.cv.enums.SkillStatus;
import com.hr.user.cv.repository.SkillAliasRepository;
import com.hr.user.cv.repository.SkillRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SkillAdminService {
    private final SkillRepository skills;
    private final SkillAliasRepository aliases;
    private final SkillCatalog catalog;
    private final JdbcTemplate jdbc;

    public record Item(Long id, String title, String nameEn, String groupName, String description, boolean hidden) {
        static Item from(Skill skill) {
            return new Item(skill.getId(), skill.getTitle(), skill.getNameEn(), skill.getGroupName(),
                    skill.getDescription(), skill.getStatus() == SkillStatus.REJECTED);
        }
    }

    public record Alias(Long id, String name, boolean canonical) {
        static Alias from(SkillAlias alias) {
            return new Alias(alias.getId(),
                    alias.getDisplayName() == null ? alias.getExactKey() : alias.getDisplayName(),
                    alias.getExactKey().equals(SkillNames.exactKey(alias.getSkill().getTitle())));
        }
    }

    @Transactional(readOnly = true)
    public Page<Item> list(String query, int page) {
        String titlePattern = SkillNames.containsPattern(query.strip().toLowerCase(Locale.ROOT));
        String aliasKey = SkillNames.plainKey(query);
        String aliasPattern = aliasKey.isEmpty() ? titlePattern : SkillNames.containsPattern(aliasKey);
        return skills.searchForAdmin(titlePattern, aliasPattern,
                PageRequest.of(page, 20, Sort.by("title", "id"))).map(Item::from);
    }

    @Transactional(readOnly = true)
    public List<Alias> listAliases(long skillId) {
        getSkill(skillId);
        return aliases.findBySkillIdAndDisabledFalse(skillId, Sort.by("exactKey")).stream().map(Alias::from).toList();
    }

    @Transactional
    public Item save(Long id, String title, String nameEn, String groupName, String description, boolean hidden) {
        SkillCatalogSync.lock(jdbc);
        Skill skill = id == null ? new Skill() : getSkill(id);
        String key = keyOf(title);
        checkName(skill, title, key);
        if (id != null) {
            markManaged(skill);
            // Giữ tên cũ dưới dạng alias khi admin đổi tên hiển thị.
            persistAlias(skill, skill.getTitle(), SkillNames.exactKey(skill.getTitle()), null);
        }
        skill.setAdminManaged(true);
        skill.setTitle(title.trim());
        skill.setNameEn(nameEn);
        skill.setGroupName(groupName);
        skill.setDescription(description);
        skill.setStatus(hidden ? SkillStatus.REJECTED : SkillStatus.APPROVED);
        try {
            skills.saveAndFlush(skill);
            persistAlias(skill, title, key, null);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("Tên kỹ năng hoặc cách viết đã được sử dụng.");
        }
        return Item.from(skill);
    }

    @Transactional
    public void hide(long id) {
        SkillCatalogSync.lock(jdbc);
        Skill skill = getSkill(id);
        markManaged(skill);
        skill.setStatus(SkillStatus.REJECTED);
    }

    @Transactional
    public Alias saveAlias(long skillId, Long aliasId, String name) {
        SkillCatalogSync.lock(jdbc);
        Skill skill = getSkill(skillId);
        String key = keyOf(name);
        SkillAlias previous = aliasId == null ? null : getAlias(skillId, aliasId);
        if (previous != null) {
            requireEditable(previous);
        }
        checkName(skill, name, key);
        SkillAlias existing = aliases.findByExactKey(key).orElse(null);
        if (existing != null && !existing.isDisabled() && !existing.getId().equals(aliasId)) {
            throw conflict("Cách viết này đã có trong danh sách.");
        }
        try {
            SkillAlias saved = persistAlias(skill, name, key, existing);
            if (previous != null && !previous.getId().equals(saved.getId())) {
                disable(previous);
            }
            return Alias.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("Cách viết này đã được sử dụng.");
        }
    }

    @Transactional
    public void deleteAlias(long skillId, long aliasId) {
        SkillCatalogSync.lock(jdbc);
        SkillAlias alias = getAlias(skillId, aliasId);
        requireEditable(alias);
        disable(alias);
    }

    private void markManaged(Skill skill) {
        if (!skill.isAdminManaged() && catalog.entries().stream()
                .anyMatch(entry -> SkillService.normalizedTitle(entry.name()).equals(skill.getNormalizedTitle()))) {
            skill.setCatalogTitle(skill.getNormalizedTitle());
        }
        skill.setAdminManaged(true);
    }

    private Skill getSkill(long id) {
        return skills.findById(id).filter(skill -> skill.getMergedIntoId() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy kỹ năng."));
    }

    private SkillAlias getAlias(long skillId, long aliasId) {
        return aliases.findById(aliasId)
                .filter(alias -> !alias.isDisabled() && alias.getSkill().getId().equals(skillId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cách viết."));
    }

    private void checkName(Skill skill, String name, String key) {
        String title = SkillService.normalizedTitle(name);
        boolean usedBySkill = skills.findByNormalizedTitle(title)
                .filter(existing -> !existing.getId().equals(skill.getId())).isPresent();
        boolean usedByCatalog = skills.findByCatalogTitle(title)
                .filter(existing -> !existing.getId().equals(skill.getId())).isPresent();
        boolean usedByAlias = aliases.findByExactKey(key)
                .filter(alias -> !alias.isDisabled() && !alias.getSkill().getId().equals(skill.getId())).isPresent();
        if (usedBySkill || usedByCatalog || usedByAlias) {
            throw conflict("Tên này đã trỏ đến một kỹ năng khác.");
        }
    }

    private SkillAlias persistAlias(Skill skill, String name, String key, SkillAlias existing) {
        SkillAlias alias = existing != null ? existing : aliases.findByExactKey(key)
                .orElseGet(() -> new SkillAlias(skill, key, SkillNames.plainKey(key)));
        alias.setSkill(skill);
        alias.setDisplayName(name.trim());
        alias.setAdminManaged(true);
        alias.setDisabled(false);
        return aliases.saveAndFlush(alias);
    }

    private static void requireEditable(SkillAlias alias) {
        if (Alias.from(alias).canonical()) {
            throw conflict("Hãy sửa tên kỹ năng để thay đổi cách viết chính.");
        }
    }

    private static void disable(SkillAlias alias) {
        alias.setAdminManaged(true);
        alias.setDisabled(true);
    }

    private static String keyOf(String name) {
        String key = SkillNames.exactKey(name);
        if (key.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tên kỹ năng phải có nội dung.");
        }
        return key;
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
