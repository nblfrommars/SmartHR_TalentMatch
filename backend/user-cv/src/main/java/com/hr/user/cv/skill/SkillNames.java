package com.hr.user.cv.skill;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Đưa tên kỹ năng về dạng so khớp được. Quy tắc phải GIỐNG HỆT ai-matching
 * ({@code ai-matching/app/skills/normalizer.py}): hai bên cùng đọc một danh mục, lệch quy tắc thì tên người dùng
 * thấy trên form khác với tên dùng để chấm điểm.
 */
public final class SkillNames {

    private static final Pattern SEPARATORS = Pattern.compile("[-_\\s]+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern EDGE = Pattern.compile("^[ \\t\\n,;:!?()\\[\\]{}\"'`|]+|[ \\t\\n,;:!?()\\[\\]{}\"'`|]+$");
    // Từ đứng trước số phải có ít nhất 2 ký tự: "c1" không phải ngôn ngữ C, "bằng lái xe b3" không phải hạng B
    private static final Pattern TRAILING_VERSION =
            Pattern.compile("(?<=[^\\s\\d]{2})(?:\\s*|\\s+v)\\d+(?:\\.\\d+)*$");
    private static final Pattern MARKS = Pattern.compile("\\p{Mn}+");

    private SkillNames() {
    }

    /** " Spring_Boot, " -> "spring boot". Giữ dấu tiếng Việt và các ký tự có nghĩa (node.js, c++, c#, ci/cd). */
    public static String exactKey(String raw) {
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        return EDGE.matcher(SEPARATORS.matcher(text).replaceAll(" ")).replaceAll("").trim();
    }

    /** exactKey bỏ dấu: "Kế toán" -> "ke toan". Dùng cho ô gợi ý và khi người dùng gõ không dấu. */
    public static String plainKey(String raw) {
        String decomposed = Normalizer.normalize(exactKey(raw).replace('đ', 'd'), Normalizer.Form.NFD);
        return MARKS.matcher(decomposed).replaceAll("");
    }

    /** "java 17" -> "java"; không có số phiên bản ở cuối thì trả nguyên. */
    public static String withoutVersion(String exactKey) {
        return TRAILING_VERSION.matcher(exactKey).replaceAll("");
    }
}
