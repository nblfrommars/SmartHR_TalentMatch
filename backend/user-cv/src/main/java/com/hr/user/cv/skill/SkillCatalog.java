package com.hr.user.cv.skill;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Danh mục kỹ năng chuẩn (đa ngành, Việt - Anh), đọc từ {@code skills/skills_catalog.yaml}.
 *
 * File này là bản sao của {@code ai-matching/app/skills/skills_catalog.yaml} (nguồn chính); pytest của ai-matching
 * báo lỗi nếu hai file khác nhau. Sửa danh mục: sửa file bên ai-matching rồi chép sang.
 */
@Component
public class SkillCatalog {

    static final String RESOURCE = "skills/skills_catalog.yaml";

    /** Một kỹ năng chuẩn. {@code names}: mọi cách viết, gồm cả tên chuẩn và tên tiếng Anh. */
    public record Entry(String name, String nameEn, String group, List<String> names) {
    }

    private final List<Entry> entries;
    private final Map<String, Entry> byExactKey = new LinkedHashMap<>();
    private final Map<String, Entry> byPlainKey = new LinkedHashMap<>();

    public SkillCatalog() {
        this(load());
    }

    SkillCatalog(List<Entry> entries) {
        this.entries = List.copyOf(entries);
        for (Entry entry : this.entries) {
            for (String name : entry.names()) {
                register(byExactKey, SkillNames.exactKey(name), entry);
                register(byPlainKey, SkillNames.plainKey(name), entry);
            }
        }
    }

    public List<Entry> entries() {
        return entries;
    }

    /**
     * Kỹ năng chuẩn ứng với tên người dùng gõ. Gõ CÓ dấu thì phải đúng dấu ("Hán" không phải "Hàn"); gõ không dấu
     * thì so bỏ dấu ("ke toan" là "Kế toán"). Không thấy thì thử bỏ số phiên bản ở cuối ("Java 17").
     */
    public Optional<Entry> find(String raw) {
        String key = SkillNames.exactKey(raw);
        Entry entry = lookup(key);
        if (entry == null) {
            String base = SkillNames.withoutVersion(key);
            if (!base.isEmpty() && !base.equals(key)) {
                entry = lookup(base);
            }
        }
        return Optional.ofNullable(entry);
    }

    /** Tối đa {@code limit} kỹ năng chuẩn có tên gần giống, để hỏi lại người dùng (không tự thay). */
    public List<Entry> similar(String raw, int limit) {
        String key = SkillNames.plainKey(raw);
        int maxDistance = key.length() >= 8 ? 2 : key.length() >= 4 ? 1 : 0;
        Map<Entry, Integer> found = new LinkedHashMap<>();
        byPlainKey.forEach((name, entry) -> {
            int score = Integer.MAX_VALUE;
            if (maxDistance > 0 && name.length() >= 4 && Math.abs(name.length() - key.length()) <= maxDistance) {
                int distance = editDistance(key, name);
                if (distance <= maxDistance) {
                    score = distance;
                }
            }
            // "lap trinh java" chứa nguyên từ "java"; tên dài hơn (cụ thể hơn) được ưu tiên
            if (score == Integer.MAX_VALUE && name.length() >= 3 && (" " + key + " ").contains(" " + name + " ")) {
                score = 1000 - name.length();
            }
            if (score != Integer.MAX_VALUE) {
                found.merge(entry, score, Math::min);
            }
        });
        return found.entrySet().stream()
                .sorted(Map.Entry.comparingByValue())
                .limit(limit)
                .map(Map.Entry::getKey)
                .toList();
    }

    private Entry lookup(String exactKey) {
        Entry entry = byExactKey.get(exactKey);
        if (entry == null && exactKey.equals(SkillNames.plainKey(exactKey))) {
            entry = byPlainKey.get(exactKey);
        }
        return entry;
    }

    private static void register(Map<String, Entry> index, String key, Entry entry) {
        Entry existing = index.putIfAbsent(key, entry);
        if (existing != null && existing != entry) {
            throw new IllegalStateException("Danh mục kỹ năng: '" + key + "' thuộc cả '" + existing.name()
                    + "' và '" + entry.name() + "'");
        }
    }

    /** Khoảng cách sửa Damerau-Levenshtein (thêm, bớt, thay một chữ, hoặc đảo hai chữ liền nhau). */
    static int editDistance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            d[i][0] = i;
        }
        for (int j = 0; j <= b.length(); j++) {
            d[0][j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }

    private static List<Entry> load() {
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
            return parse(in);
        } catch (IOException ex) {
            throw new IllegalStateException("Không đọc được danh mục kỹ năng " + RESOURCE, ex);
        }
    }

    static List<Entry> parse(InputStream in) {
        LoaderOptions options = new LoaderOptions();
        List<Map<String, Object>> raw = new Yaml(new SafeConstructor(options)).load(in);
        List<Entry> result = new ArrayList<>();
        for (Map<String, Object> item : raw) {
            String name = (String) item.get("name");
            String nameEn = (String) item.get("en");
            Set<String> names = new LinkedHashSet<>();
            names.add(name);
            if (nameEn != null && !nameEn.isBlank()) {
                names.add(nameEn);
            }
            if (item.get("aliases") instanceof List<?> aliases) {
                aliases.forEach(alias -> names.add((String) alias));
            }
            result.add(new Entry(name, nameEn == null || nameEn.isBlank() ? null : nameEn,
                    (String) item.get("group"), List.copyOf(names)));
        }
        return result;
    }
}
