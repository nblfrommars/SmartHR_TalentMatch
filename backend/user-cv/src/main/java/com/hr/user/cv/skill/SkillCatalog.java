package com.hr.user.cv.skill;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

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

    private static final int MAX_STRIPPED_WORDS = 3;
    private static final int MIN_COMPACT_LENGTH = 5;
    private static final int SPACES = Pattern.UNICODE_CHARACTER_CLASS;
    // Dấu ngăn nhiều kỹ năng trong một ô, từ rõ nhất tới ít rõ nhất. "6,5" là số, không phải danh sách
    private static final List<Pattern> LIST_SEPARATORS = List.of(
            Pattern.compile("[;|•·\\n\\r\\t]+|[,:](?![0-9])"),
            Pattern.compile("[/\\\\]+"),
            Pattern.compile("&|\\s[-+\\u2010-\\u2015]\\s|\\s(?:và|va|and|hoặc|hoac|or)\\s", SPACES));
    private static final Pattern PARENTHESES =
            Pattern.compile("^([^(\\[]*)[(\\[]([^)\\]]*)[)\\]]?(.*)$", Pattern.DOTALL);
    private static final Pattern LANGUAGE =
            Pattern.compile("(?:^|(?<=\\s))(?:tiếng|tieng)\\s+\\S+(?:\\s+(?:n[1-5]|[abc][12])(?=\\s|$))?");

    /** Một kỹ năng chuẩn. {@code names}: mọi cách viết, gồm cả tên chuẩn và tên tiếng Anh. */
    public record Entry(String name, String nameEn, String group, List<String> names) {
    }

    private final List<Entry> entries;
    private final Map<String, Entry> byExactKey = new LinkedHashMap<>();
    private final Map<String, Entry> byPlainKey = new LinkedHashMap<>();
    private final Map<String, Entry> byCompactKey;
    private final Map<String, Entry> byCompactPlainKey;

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
        byCompactKey = compactIndex(byExactKey);
        byCompactPlainKey = compactIndex(byPlainKey);
    }

    public List<Entry> entries() {
        return entries;
    }

    /**
     * Kỹ năng chuẩn ứng với tên người dùng gõ. Gõ CÓ dấu thì phải đúng dấu ("Hán" không phải "Hàn"); gõ không dấu
     * thì so bỏ dấu ("ke toan" là "Kế toán"). Không thấy thì thử bỏ số phiên bản ("Java 17"), trình độ
     * ("Tiếng Nhật N2") và từ dẫn ("Thành thạo Excel").
     */
    public Optional<Entry> find(String raw) {
        return Optional.ofNullable(known(SkillNames.exactKey(raw)));
    }

    /**
     * Các kỹ năng ghi trong một ô: "PostgreSQL/Redis" là PostgreSQL và Redis. Chỉ tách khi MỌI phần đều có trong
     * danh mục; trả rỗng nếu không nhận ra (giữ nguyên tên người dùng gõ).
     */
    public List<Entry> split(String raw) {
        List<Entry> found = resolve(Normalizer.normalize(raw, Normalizer.Form.NFC).toLowerCase(Locale.ROOT));
        return found.stream().distinct().toList();
    }

    private List<Entry> resolve(String text) {
        String key = SkillNames.exactKey(text);
        Entry whole = known(key);
        if (whole != null) {
            return List.of(whole);
        }
        Matcher matcher = PARENTHESES.matcher(text);
        if (matcher.matches()) {
            // Trong ngoặc là ghi chú ("java (cơ bản)") hoặc thêm kỹ năng ("java (spring boot)")
            List<Entry> outside = resolve(matcher.group(1) + " " + matcher.group(3));
            return outside.isEmpty() ? outside : concat(outside, resolve(matcher.group(2)));
        }
        List<Entry> together = withLanguage(key);
        if (!together.isEmpty()) {
            return together;
        }
        for (Pattern separator : LIST_SEPARATORS) {
            List<String> pieces = separator.splitAsStream(text)
                    .filter(piece -> !SkillNames.exactKey(piece).isEmpty()).toList();
            List<Entry> found = pieces.size() > 1 ? resolveList(pieces) : List.of();
            if (!found.isEmpty()) {
                return found;
            }
        }
        return List.of();
    }

    /** Ngoại ngữ viết liền với kỹ năng khác: "phiên dịch tiếng nhật", "tiếng anh ielts 6.5". */
    private List<Entry> withLanguage(String key) {
        Matcher matcher = LANGUAGE.matcher(key);
        if (!matcher.find()) {
            return List.of();
        }
        Entry language = known(matcher.group());
        Entry other = known(SkillNames.exactKey(key.substring(0, matcher.start()) + " " + key.substring(matcher.end())));
        return language == null || other == null ? List.of() : List.of(language, other);
    }

    /**
     * Rỗng nếu có phần không nhận ra. Phần chung được hiểu cho cả danh sách: "hàn tig/mig" là hàn tig và hàn mig,
     * "facebook/google ads" là facebook ads và google ads.
     */
    private List<Entry> resolveList(List<String> pieces) {
        String[] first = SkillNames.exactKey(pieces.getFirst()).split(" ");
        String[] last = SkillNames.exactKey(pieces.getLast()).split(" ");
        List<Entry> result = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            String key = SkillNames.exactKey(pieces.get(i));
            Entry shared = null;
            // Ghép phần chung trước: "bằng lái xe b2/c" là bằng lái xe C, không phải ngôn ngữ C
            for (int n = first.length - 1; i > 0 && n > 0 && shared == null; n--) {
                shared = known(String.join(" ", Arrays.copyOfRange(first, 0, n)) + " " + key);
            }
            List<Entry> found = shared != null ? List.of(shared) : resolve(pieces.get(i));
            for (int n = 1; found.isEmpty() && i < pieces.size() - 1 && n < last.length; n++) {
                shared = known(key + " " + String.join(" ", Arrays.copyOfRange(last, n, last.length)));
                found = shared != null ? List.of(shared) : found;
            }
            if (found.isEmpty()) {
                return found;
            }
            result.addAll(found);
        }
        return result;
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

    /** Kỹ năng ứng với key, kể cả khi key kèm phiên bản, trình độ hoặc từ dẫn; null nếu không có. */
    private Entry known(String exactKey) {
        String key = exactKey;
        for (int i = 0; i <= MAX_STRIPPED_WORDS && !key.isEmpty(); i++) {
            Entry entry = lookup(key);
            if (entry == null) {
                entry = lookup(SkillNames.withoutVersion(key));
            }
            if (entry != null) {
                return entry;
            }
            entry = lookup(SkillNames.withoutLanguageLevel(key));
            if (entry != null && SkillNames.exactKey(entry.name()).startsWith("tiếng ")) {
                return entry;
            }
            String shorter = SkillNames.withoutQualifier(key);
            if (shorter.equals(key)) {
                return null;
            }
            key = shorter;
        }
        return null;
    }

    private Entry lookup(String exactKey) {
        Entry entry = byExactKey.get(exactKey);
        boolean unaccented = exactKey.equals(SkillNames.plainKey(exactKey));
        if (entry == null && unaccented) {
            entry = byPlainKey.get(exactKey);
        }
        String compact = SkillNames.compact(exactKey);
        if (entry == null && compact.length() >= MIN_COMPACT_LENGTH) {
            entry = byCompactKey.get(compact);
            if (entry == null && unaccented) {
                entry = byCompactPlainKey.get(compact);
            }
        }
        return entry;
    }

    /** Tên viết liền -> kỹ năng; bỏ những tên viết liền ứng với nhiều kỹ năng. */
    private static Map<String, Entry> compactIndex(Map<String, Entry> index) {
        Map<String, Entry> result = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        index.forEach((key, entry) -> {
            String compact = SkillNames.compact(key);
            if (compact.length() >= MIN_COMPACT_LENGTH) {
                Entry existing = result.putIfAbsent(compact, entry);
                if (existing != null && existing != entry) {
                    ambiguous.add(compact);
                }
            }
        });
        result.keySet().removeAll(ambiguous);
        return result;
    }

    private static List<Entry> concat(List<Entry> a, List<Entry> b) {
        return Stream.concat(a.stream(), b.stream()).toList();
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
