package com.hr.user.cv.skill;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.dto.request.CVSkillRequest;
import com.hr.user.cv.entity.Skill;
import com.hr.user.cv.entity.SkillAlias;
import com.hr.user.cv.enums.SkillStatus;
import com.hr.user.cv.repository.SkillAliasRepository;
import com.hr.user.cv.repository.SkillRepository;

import lombok.RequiredArgsConstructor;

/**
 * Kỹ năng của CV: nhận ra cách viết khác nhau của cùng một kỹ năng, gợi ý khi gõ. Không ai phải duyệt kỹ năng:
 * tên có trong danh mục thì dùng tên chuẩn, tên lạ vẫn lưu và dùng được ngay.
 */
@Service
@RequiredArgsConstructor
public class SkillService {

    /** Kỹ năng tự nhập chỉ được gợi ý cho người khác khi có ít nhất chừng này CV dùng. */
    static final int MIN_USES_TO_SUGGEST = 3;
    static final int MAX_RESULTS = 20;
    private static final int MAX_SIMILAR = 3;
    // Một kỹ năng có nhiều cách viết cùng khớp: lấy dư rồi mới gộp
    private static final int MAX_ALIAS_ROWS = 200;

    private final SkillCatalog catalog;
    private final SkillRepository skillRepository;
    private final SkillAliasRepository aliasRepository;

    /**
     * Kết quả kiểm tra một tên: {@code match} là kỹ năng chuẩn ứng với nó, {@code parts} là các kỹ năng chuẩn khi một
     * ô ghi nhiều kỹ năng ("PostgreSQL/Redis"), {@code similar} là các tên gần giống khi không nhận ra.
     */
    public record SkillCheck(Skill match, List<Skill> parts, List<Skill> similar) {
    }

    /**
     * Kỹ năng của một dòng trong CV, theo id đã chọn hoặc tên tự gõ (tạo mới nếu chưa từng có). Một dòng ghi nhiều kỹ
     * năng ("PostgreSQL/Redis") cho ra nhiều kỹ năng.
     */
    @Transactional
    public List<Skill> resolve(CVSkillRequest item, UUID userId) {
        if (item.getSkillId() != null) {
            Skill skill = skillRepository.findById(item.getSkillId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Skill not found"));
            // Form còn giữ id của một kỹ năng tự nhập mà danh mục nay đã nhận ra
            List<Skill> known = skill.getStatus() == SkillStatus.APPROVED ? List.of() : catalogSkills(skill.getTitle());
            return known.isEmpty() ? List.of(followMerge(skill)) : known;
        }
        String title = item.getSkill() == null ? "" : item.getSkill().trim();
        String key = SkillNames.exactKey(title);
        if (key.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Each skill requires skillId or skill");
        }
        Optional<SkillAlias> alias = aliasRepository.findByExactKey(key);
        if (alias.filter(SkillAlias::isAdminManaged).isPresent()) {
            SkillAlias manual = alias.orElseThrow();
            if (!available(manual)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Skill name is unavailable");
            }
            return List.of(followMerge(manual.getSkill()));
        }
        List<Skill> known = catalog.split(title).stream().flatMap(entry -> findStored(entry).stream()).toList();
        if (known.stream().anyMatch(skill -> skill.getStatus() == SkillStatus.REJECTED)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Skill name is unavailable");
        }
        if (!known.isEmpty()) {
            return known;
        }
        return List.of(alias.map(SkillAlias::getSkill)
                .or(() -> skillRepository.findByNormalizedTitle(normalizedTitle(title)))
                .map(this::followMerge)
                .map(skill -> {
                    if (skill.getStatus() == SkillStatus.REJECTED) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Skill name is unavailable");
                    }
                    return skill;
                })
                .orElseGet(() -> create(title, key, userId)));
    }

    /** Gợi ý khi gõ: khớp mọi cách viết, không phân biệt dấu. Tên trùng khít / bắt đầu bằng q đứng trước. */
    @Transactional(readOnly = true)
    public List<Skill> search(String q) {
        String key = q == null ? "" : SkillNames.plainKey(q);
        if (key.isEmpty()) {
            return skillRepository.findTop50ByStatusAndMergedIntoIdIsNullOrderByTitleAsc(SkillStatus.APPROVED);
        }
        Map<Long, Skill> skills = new LinkedHashMap<>();
        Map<Long, Integer> ranks = new LinkedHashMap<>();
        for (SkillAlias alias : aliasRepository.search(SkillNames.containsPattern(key), MIN_USES_TO_SUGGEST,
                PageRequest.of(0, MAX_ALIAS_ROWS))) {
            Skill skill = alias.getSkill();
            skills.putIfAbsent(skill.getId(), skill);
            ranks.merge(skill.getId(), rank(alias.getSearchKey(), key), Math::min);
        }
        // sorted() ổn định: cùng hạng thì giữ thứ tự của truy vấn (tên ngắn trước)
        return skills.values().stream()
                .sorted((a, b) -> ranks.get(a.getId()) - ranks.get(b.getId()))
                .limit(MAX_RESULTS)
                .toList();
    }

    @Transactional(readOnly = true)
    public SkillCheck check(String name) {
        String key = SkillNames.exactKey(name);
        if (key.isEmpty()) {
            return new SkillCheck(null, List.of(), List.of());
        }
        Optional<SkillAlias> manual = aliasRepository.findByExactKey(key).filter(SkillAlias::isAdminManaged);
        if (manual.isPresent()) {
            return new SkillCheck(manual.filter(SkillService::available).map(SkillAlias::getSkill).orElse(null),
                    List.of(), List.of());
        }
        List<Skill> known = catalogSkills(name);
        if (known.size() == 1) {
            return new SkillCheck(known.getFirst(), List.of(), List.of());
        }
        List<Skill> similar = !known.isEmpty() ? List.of()
                : catalog.similar(name, MAX_SIMILAR).stream().flatMap(entry -> stored(entry).stream()).toList();
        return new SkillCheck(null, known, similar);
    }

    /** Các kỹ năng chuẩn trong tên này; rỗng nếu danh mục không nhận ra. */
    private List<Skill> catalogSkills(String name) {
        return catalog.split(name).stream().flatMap(entry -> stored(entry).stream()).toList();
    }

    private Optional<Skill> stored(SkillCatalog.Entry entry) {
        return findStored(entry).filter(skill -> skill.getStatus() != SkillStatus.REJECTED);
    }

    private Optional<Skill> findStored(SkillCatalog.Entry entry) {
        String title = normalizedTitle(entry.name());
        return skillRepository.findByCatalogTitle(title)
                .or(() -> skillRepository.findByNormalizedTitle(title));
    }

    private static boolean available(SkillAlias alias) {
        return !alias.isDisabled() && alias.getSkill().getStatus() != SkillStatus.REJECTED;
    }

    private Skill create(String title, String key, UUID userId) {
        Skill skill = new Skill();
        skill.setTitle(title);
        skill.setNormalizedTitle(normalizedTitle(title));
        skill.setStatus(SkillStatus.PENDING);
        skill.setCreatedBy(userId);
        Skill saved = skillRepository.save(skill);
        aliasRepository.save(new SkillAlias(saved, key, SkillNames.plainKey(title)));
        return saved;
    }

    private Skill followMerge(Skill skill) {
        return skill.getMergedIntoId() == null ? skill
                : skillRepository.findById(skill.getMergedIntoId()).orElse(skill);
    }

    private static int rank(String name, String q) {
        if (name.equals(q)) {
            return 0;
        }
        if (name.startsWith(q)) {
            return 1;
        }
        return (" " + name).contains(" " + q) ? 2 : 3;
    }

    /** Cùng cách tính với {@code Skill.prepare()}. */
    static String normalizedTitle(String title) {
        return title.trim().toLowerCase();
    }
}
