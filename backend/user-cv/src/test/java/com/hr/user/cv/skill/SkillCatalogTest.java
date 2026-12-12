package com.hr.user.cv.skill;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Chạy trên danh mục thật. Các ví dụ nhận diện tên trùng với test_skill_catalog.py của ai-matching. */
class SkillCatalogTest {

    private final SkillCatalog catalog = new SkillCatalog();

    @ParameterizedTest
    @CsvSource({
            "ReactJS, React", "react.js, React", "React 18, React", "k8s, Kubernetes", "Spring_Boot, Spring Boot",
            "ke toan, Kế toán", "KẾ TOÁN, Kế toán", "Accounting, Kế toán", "C#, C#", "C++, C++",
            "pha che ca phe, Pha chế cà phê", "Java 17, Java", "JavaScript, JavaScript" })
    void recognizesOtherSpellings(String typed, String expected) {
        assertThat(catalog.find(typed)).map(SkillCatalog.Entry::name).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = { "Kế toàn", "Thổi thủy tinh", "", "   ", "2024", "C1", "Bằng lái xe B3" })
    void unknownOrWronglyAccentedNamesAreNotMatched(String typed) {
        assertThat(catalog.find(typed)).isEmpty();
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
                assertThat(catalog.find(name)).as(name).contains(entry);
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
