package com.hr.user.cv.skill;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.hr.user.cv.dto.request.CVSkillRequest;
import com.hr.user.cv.entity.Skill;
import com.hr.user.cv.enums.SkillStatus;
import com.hr.user.cv.repository.SkillRepository;

import jakarta.persistence.EntityManager;

/** Đồng bộ, gộp dữ liệu cũ và tìm kiếm trên Postgres thật; mỗi test tự rollback. */
@SpringBootTest(properties = {
        "KEYCLOAK_ADMIN_CLIENT_SECRET=test-secret",
        "MINIO_ACCESS_KEY=test-access",
        "MINIO_SECRET_KEY=test-secret-key",
        "APP_KAFKA_CONSUMER_ENABLED=false"})
@Transactional
class SkillCatalogSyncTest {

    @Autowired SkillCatalogSync sync;
    @Autowired SkillService service;
    @Autowired SkillAdminService admin;
    @Autowired SkillRepository skills;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;

    @Test
    void mergesOldDuplicatesAndKeepsTheLargerYears() {
        Long react = id("React");
        Long reactJs = oldSkill("ReactJS");
        Long reactDotJs = oldSkill("React.js");
        UUID both = cv();
        UUID onlyOld = cv();
        cvSkill(both, react, 1);
        cvSkill(both, reactJs, 4);
        cvSkill(both, reactDotJs, 2);
        cvSkill(onlyOld, reactJs, 3);

        assertThat(resync().merged()).isEqualTo(2);

        assertThat(cvSkills(both)).containsExactly(Map.entry(react, 4));
        assertThat(cvSkills(onlyOld)).containsExactly(Map.entry(react, 3));
        assertThat(skills.findById(reactJs)).get().extracting(Skill::getMergedIntoId).isEqualTo(react);

        // Chạy lại không đổi gì; form còn giữ id cũ vẫn lưu được vào kỹ năng chuẩn
        assertThat(resync()).extracting(SkillCatalogSync.Result::created, SkillCatalogSync.Result::merged)
                .containsExactly(0, 0);
        assertThat(resolveOne(request(reactJs, null), null).getId()).isEqualTo(react);
    }

    @Test
    void splitsOldRowsThatHoldSeveralSkills() {
        Long combined = oldSkill("PostgreSQL/Redis");
        UUID hasPostgres = cv();
        UUID onlyCombined = cv();
        cvSkill(hasPostgres, id("PostgreSQL"), 1);
        cvSkill(hasPostgres, combined, 4);
        cvSkill(onlyCombined, combined, 2);

        assertThat(resync().merged()).isEqualTo(1);

        assertThat(cvSkills(hasPostgres))
                .containsExactlyInAnyOrder(Map.entry(id("PostgreSQL"), 4), Map.entry(id("Redis"), 4));
        assertThat(cvSkills(onlyCombined))
                .containsExactlyInAnyOrder(Map.entry(id("PostgreSQL"), 2), Map.entry(id("Redis"), 2));
        assertThat(resync().merged()).isZero();
        // Form mở từ trước còn giữ id cũ; ô gợi ý không còn đưa ra tên gộp
        assertThat(service.resolve(request(combined, null), null)).extracting(Skill::getTitle)
                .containsExactly("PostgreSQL", "Redis");
        assertThat(titles("postgresql/redis")).isEmpty();
    }

    @Test
    void oneRowWithSeveralSkillsIsSavedAsEachSkill() {
        assertThat(service.resolve(request(null, "PostgreSQL/Redis"), null)).extracting(Skill::getTitle)
                .containsExactly("PostgreSQL", "Redis");
        assertThat(service.resolve(request(null, "CI/CD"), null)).extracting(Skill::getTitle)
                .containsExactly("CI/CD");
        // Có phần lạ thì giữ nguyên cả tên
        assertThat(service.resolve(request(null, "Java/Thổi thủy tinh"), null)).extracting(Skill::getTitle)
                .containsExactly("Java/Thổi thủy tinh");
    }

    @Test
    void unknownOldSkillIsKeptAsIs() {
        Long custom = oldSkill("Thổi thủy tinh");
        UUID user = cv();
        cvSkill(user, custom, 5);
        resync();
        assertThat(cvSkills(user)).containsExactly(Map.entry(custom, 5));
        assertThat(resolveOne(request(null, "thổi  THỦY tinh"), null).getId()).isEqualTo(custom);
    }

    @Test
    void resolvesSpellingsToTheCatalogAndStoresNewNames() {
        assertThat(resolveOne(request(null, "reactjs"), null).getTitle()).isEqualTo("React");
        assertThat(resolveOne(request(null, "ke toan"), null).getTitle()).isEqualTo("Kế toán");

        Skill created = resolveOne(request(null, " Thổi-thủy tinh "), UUID.randomUUID());
        assertThat(created.getTitle()).isEqualTo("Thổi-thủy tinh");
        assertThat(created.getStatus()).isEqualTo(SkillStatus.PENDING);
        assertThat(resolveOne(request(null, "thổi thủy tinh"), null).getId()).isEqualTo(created.getId());
    }

    @Test
    void searchFindsAliasesWithoutAccentsBestMatchFirst() {
        assertThat(titles("reactjs")).first().isEqualTo("React");
        assertThat(titles("ke toan")).first().isEqualTo("Kế toán");
        assertThat(titles("accounting")).first().isEqualTo("Kế toán");
        assertThat(titles("java")).first().isEqualTo("Java");
        assertThat(titles("pha ch")).contains("Pha chế cà phê");
        assertThat(titles("%")).isEmpty();
        assertThat(titles("_")).hasSizeLessThanOrEqualTo(50).allMatch(t -> t != null);
        assertThat(titles("a")).hasSizeLessThanOrEqualTo(SkillService.MAX_RESULTS).doesNotHaveDuplicates();
        assertThat(titles(null)).hasSize(50);
    }

    @Test
    void customSkillIsSuggestedOnlyAfterThreeCvsUseIt() {
        Long custom = resolveOne(request(null, "Thổi thủy tinh"), null).getId();
        em.flush();
        cvSkill(cv(), custom, 1);
        cvSkill(cv(), custom, 1);
        assertThat(titles("thoi thuy")).isEmpty();
        cvSkill(cv(), custom, 1);
        assertThat(titles("thoi thuy")).containsExactly("Thổi thủy tinh");
    }

    @Test
    void checkReturnsMatchOrSimilarNames() {
        assertThat(service.check("ReactJS").match().getTitle()).isEqualTo("React");
        assertThat(service.check("ReactJS").similar()).isEmpty();
        assertThat(service.check("Javascrpit").match()).isNull();
        assertThat(service.check("Javascrpit").similar()).extracting(Skill::getTitle).contains("JavaScript");
        assertThat(service.check(" ").match()).isNull();
        assertThat(service.check("PostgreSQL/Redis").match()).isNull();
        assertThat(service.check("PostgreSQL/Redis").parts()).extracting(Skill::getTitle)
                .containsExactly("PostgreSQL", "Redis");
        assertThat(service.check("Git/GitHub").match().getTitle()).isEqualTo("Git");
    }

    @Test
    void adminRenameAndAliasChangesSurviveCatalogSync() {
        long react = id("React");
        long seededAlias = admin.listAliases(react).stream()
                .filter(alias -> alias.name().equalsIgnoreCase("reactjs")).findFirst().orElseThrow().id();

        admin.save(react, "React UI", null, null, null, false);
        admin.saveAlias(react, seededAlias, "React Widgets");
        resync();

        assertThat(id("React UI")).isEqualTo(react);
        assertThat(service.check("React Widgets").match().getId()).isEqualTo(react);
        assertThat(resolveOne(request(null, "React Widgets"), null).getId()).isEqualTo(react);
        assertThat(titles("react widgets")).containsExactly("React UI");
        assertThat(service.check("reactjs").match()).isNull();
        assertThat(admin.listAliases(react)).extracting(SkillAdminService.Alias::name)
                .doesNotContain("reactjs").contains("React Widgets");
    }

    @Test
    void hidingSkillKeepsCvReferenceAndSurvivesCatalogSync() {
        long react = id("React");
        UUID user = cv();
        cvSkill(user, react, 4);

        admin.hide(react);
        resync();

        assertThat(cvSkills(user)).containsExactly(Map.entry(react, 4));
        assertThat(service.check("ReactJS").match()).isNull();
        assertThat(titles("reactjs")).doesNotContain("React");
        assertThat(resolveOne(request(react, null), user).getId()).isEqualTo(react);
    }

    @Test
    void adminSearchReturnsOneSkillForMatchingAliasesEvenWhenHidden() {
        long react = id("React");
        var first = admin.saveAlias(react, null, "Bộ mẫu React");
        var second = admin.saveAlias(react, null, "Bộ mẫu React dùng thử");
        admin.hide(react);

        var results = admin.list("bo mau react", 0);
        assertThat(results.getTotalElements()).isEqualTo(1);
        assertThat(results.getContent()).extracting(SkillAdminService.Item::title).containsExactly("React");
        assertThat(results.getContent().getFirst().hidden()).isTrue();

        admin.deleteAlias(react, first.id());
        admin.deleteAlias(react, second.id());
        assertThat(admin.list("bo mau react", 0).getContent()).isEmpty();
        assertThat(admin.list("reactjs", 0).getContent()).extracting(SkillAdminService.Item::id).contains(react);
    }

    private Skill resolveOne(CVSkillRequest request, UUID userId) {
        List<Skill> found = service.resolve(request, userId);
        assertThat(found).hasSize(1);
        return found.getFirst();
    }

    private SkillCatalogSync.Result resync() {
        em.flush();
        em.clear();
        SkillCatalogSync.Result result = sync.sync();
        em.flush();
        em.clear();
        return result;
    }

    private List<String> titles(String q) {
        return service.search(q).stream().map(Skill::getTitle).toList();
    }

    private Long id(String title) {
        return skills.findByNormalizedTitle(title.toLowerCase()).orElseThrow().getId();
    }

    private Long oldSkill(String title) {
        return jdbc.queryForObject("insert into skill (title, normalized_title, status, created_at) "
                + "values (?, ?, 'PENDING', now()) returning id", Long.class, title, title.toLowerCase());
    }

    private UUID cv() {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into cv_profile (user_id) values (?)", id);
        return id;
    }

    private void cvSkill(UUID user, Long skill, int years) {
        jdbc.update("insert into cv_skill (user_id, skill_id, years_of_experience) values (?, ?, ?)",
                user, skill, years);
    }

    private List<Map.Entry<Long, Integer>> cvSkills(UUID user) {
        return jdbc.query("select skill_id, years_of_experience from cv_skill where user_id = ?",
                (rs, i) -> Map.entry(rs.getLong(1), rs.getInt(2)), user);
    }

    private static CVSkillRequest request(Long id, String name) {
        CVSkillRequest request = new CVSkillRequest();
        request.setSkillId(id);
        request.setSkill(name);
        request.setYearsOfExperience(1);
        return request;
    }
}
