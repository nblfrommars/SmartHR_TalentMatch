package com.hr.user.cv.skill;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.ClassPathResource;
import org.yaml.snakeyaml.Yaml;

/** Chạy trên danh mục thật. Các ví dụ nhận diện tên trùng với test_skill_catalog.py của ai-matching. */
class SkillCatalogTest {

    private final SkillCatalog catalog = new SkillCatalog();

    /** skill_cases.yaml dùng chung với pytest của ai-matching: hai bên phải ra cùng kết quả. */
    static Stream<Arguments> sharedCases() throws IOException {
        try (InputStream in = new ClassPathResource("skills/skill_cases.yaml").getInputStream()) {
            Map<String, List<String>> cases = new Yaml().load(in);
            return cases.entrySet().stream().map(item -> Arguments.of(item.getKey(), item.getValue()));
        }
    }

    @ParameterizedTest
    @MethodSource("sharedCases")
    void recognizesTheSameNamesAsAiMatching(String typed, List<String> expected) {
        assertThat(catalog.split(typed)).extracting(SkillCatalog.Entry::name).containsExactlyElementsOf(expected);
    }

    @ParameterizedTest
    @CsvSource({ "Javascrpit, JavaScript", "Kubernets, Kubernetes", "Photoshpo, Photoshop",
            "Lập trình Java nâng cao, Java", "Kế toàn, Kế toán" })
    void suggestsNearMisses(String typed, String expected) {
        assertThat(catalog.similar(typed, 3)).extracting(SkillCatalog.Entry::name).contains(expected);
    }

    @Test
    void shortOrUnrelatedNamesGetNoSuggestion() {
        assertThat(catalog.similar("Rx", 3)).isEmpty();
        assertThat(catalog.similar("Thổi thủy tinh", 3)).isEmpty();
    }

    @Test
    void everySpellingLeadsBackToItsSkill() {
        assertThat(catalog.entries()).hasSizeGreaterThan(600);
        for (SkillCatalog.Entry entry : catalog.entries()) {
            // job-service giới hạn tên kỹ năng 50 ký tự
            assertThat(entry.name()).hasSizeLessThanOrEqualTo(50);
            assertThat(entry.group()).isNotBlank();
            for (String name : entry.names()) {
                assertThat(catalog.split(name)).as(name).containsExactly(entry);
                assertThat(catalog.find(SkillNames.plainKey(name))).as(name).contains(entry);
            }
        }
    }

    @Test
    void sameSpellingInTwoSkillsIsRejected() {
        SkillCatalog.Entry a = new SkillCatalog.Entry("Golang", null, "IT", List.of("Golang", "Go"));
        SkillCatalog.Entry b = new SkillCatalog.Entry("Cờ vây", null, "Khác", List.of("Cờ vây", "gò"));
        assertThatThrownBy(() -> new SkillCatalog(List.of(a, b))).hasMessageContaining("'go'");
    }

    @Test
    void editDistanceCountsSwapAsOne() {
        assertThat(SkillCatalog.editDistance("raect", "react")).isEqualTo(1);
        assertThat(SkillCatalog.editDistance("java", "javascript")).isEqualTo(6);
        assertThat(SkillCatalog.editDistance("", "abc")).isEqualTo(3);
    }
}
