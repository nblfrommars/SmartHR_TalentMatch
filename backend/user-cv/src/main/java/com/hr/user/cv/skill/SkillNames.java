package com.hr.user.cv.skill;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Đưa tên kỹ năng về dạng so khớp được. Quy tắc phải GIỐNG HỆT ai-matching
 * ({@code ai-matching/app/skills/normalizer.py}): hai bên cùng đọc một danh mục, lệch quy tắc thì tên người dùng
 * thấy trên form khác với tên dùng để chấm điểm.
 */
public final class SkillNames {

    private static final Pattern MARKS = Pattern.compile("\\p{Mn}+");
    private static final Pattern SEPARATORS =
            Pattern.compile("[-_\\u2010-\\u2015\\u200b\\ufeff\\s]+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final String EDGE_CHARS = "[ \\t\\n,;:!?()\\[\\]{}\"'`|•·*]+";
    private static final Pattern EDGE = Pattern.compile("^" + EDGE_CHARS + "|" + EDGE_CHARS + "$");
    // Từ đứng trước số phải có ít nhất 2 ký tự: "c1" không phải ngôn ngữ C, "bằng lái xe b3" không phải hạng B
    private static final Pattern TRAILING_VERSION = Pattern.compile("(?<=[^\\s\\d]{2})"
            + "(?:\\s*|\\s+v|\\s*(?:>=|>|≥)\\s*)[0-9]+(?:[.,][0-9]+)*(?:\\.x)?\\+?(?:\\s+lts)?$");
    private static final Pattern LANGUAGE_LEVEL =
            Pattern.compile("\\s+(?:trình độ\\s+|trinh do\\s+)?(?:n[1-5]|[abc][12])\\+?$");
    private static final List<String> LEADING = withPlain("thành thạo", "sử dụng thành thạo", "sử dụng tốt",
            "sử dụng", "biết sử dụng", "biết", "có kinh nghiệm", "kinh nghiệm", "kiến thức về", "kiến thức",
            "kỹ năng", "lập trình", "ngôn ngữ lập trình", "ngôn ngữ", "nhân viên", "chuyên viên", "thợ");
    private static final List<String> TRAILING = withPlain("cơ bản", "nâng cao", "thành thạo", "chuyên sâu", "tốt",
            "khá", "giỏi", "basic", "advanced", "programming");

    private SkillNames() {
    }

    /** " Spring_Boot, " -> "spring boot". Giữ dấu tiếng Việt và các ký tự có nghĩa (node.js, c++, c#, ci/cd). */
    public static String exactKey(String raw) {
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        String key = trimEdge(SEPARATORS.matcher(text).replaceAll(" "));
        return key.endsWith(".") ? trimEdge(key.substring(0, key.length() - 1)) : key;
    }

    /** exactKey bỏ dấu: "Kế toán" -> "ke toan". Dùng cho ô gợi ý và khi người dùng gõ không dấu. */
    public static String plainKey(String raw) {
        return withoutMarks(exactKey(raw));
    }

    static String containsPattern(String key) {
        return "%" + key.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    /** "react js" và "react.js" -> "reactjs". */
    static String compact(String key) {
        return key.replace(" ", "").replace(".", "");
    }

    /** "java 17", "java 8+" -> "java"; không có số phiên bản ở cuối thì trả nguyên. */
    static String withoutVersion(String exactKey) {
        return TRAILING_VERSION.matcher(exactKey).replaceFirst("");
    }

    /** "tiếng nhật n2" -> "tiếng nhật". Chỉ dùng kết quả khi nó là một thứ tiếng. */
    static String withoutLanguageLevel(String exactKey) {
        return LANGUAGE_LEVEL.matcher(exactKey).replaceFirst("");
    }

    /** Bỏ MỘT từ dẫn hoặc từ chỉ mức độ ("thành thạo excel", "excel nâng cao"); không có thì trả nguyên. */
    static String withoutQualifier(String exactKey) {
        for (String word : LEADING) {
            if (exactKey.startsWith(word + " ")) {
                return exactKey.substring(word.length() + 1);
            }
        }
        for (String word : TRAILING) {
            if (exactKey.endsWith(" " + word)) {
                return exactKey.substring(0, exactKey.length() - word.length() - 1);
            }
        }
        return exactKey;
    }

    private static String trimEdge(String text) {
        return EDGE.matcher(text).replaceAll("");
    }

    private static String withoutMarks(String key) {
        return MARKS.matcher(Normalizer.normalize(key.replace('đ', 'd'), Normalizer.Form.NFD)).replaceAll("");
    }

    /** Kèm dạng không dấu, từ dài trước ("sử dụng thành thạo" trước "sử dụng"). */
    private static List<String> withPlain(String... words) {
        return Stream.of(words).flatMap(word -> Stream.of(word, withoutMarks(word))).distinct()
                .sorted(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()))
                .toList();
    }
}
