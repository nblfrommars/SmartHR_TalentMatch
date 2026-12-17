package com.smarthr.job.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.smarthr.job.dto.req.CreateJobReq;
import com.smarthr.job.dto.req.JobSkillReq;
import com.smarthr.job.dto.req.UpdateJobReq;
import com.smarthr.job.dto.res.JobRes;
import com.smarthr.job.model.entity.Industry;
import com.smarthr.job.model.entity.Job;
import com.smarthr.job.model.entity.JobSkill;
import com.smarthr.job.model.entity.Location;
import com.smarthr.job.model.enums.JobLevel;
import com.smarthr.job.model.enums.JobType;
import com.smarthr.job.model.enums.WorkMode;

class JobMapperTest {

    private final JobMapper mapper = new JobMapper();

    @Test
    void updateKeepsExistingSkillsInsteadOfRecreatingThem() {
        UUID jobId = UUID.randomUUID();
        Job job = Job.builder().id(jobId).build();
        JobSkill java = skill(jobId, "java", false, true);
        JobSkill spring = skill(jobId, "spring", false, true);
        job.addSkill(java);
        job.addSkill(spring);

        mapper.updateEntity(job, request(
                skillReq("Java", true, true),
                skillReq("docker", false, false)));

        Map<String, JobSkill> byName = job.getJobSkills().stream()
                .collect(Collectors.toMap(s -> s.getJobSkillId().getSkill(), Function.identity()));
        assertThat(byName).containsOnlyKeys("java", "docker");

        assertThat(byName.get("java")).isSameAs(java);
        assertThat(java.getMustHave()).isTrue();
        assertThat(byName.get("docker").getRequired()).isFalse();
        assertThat(byName.get("docker").getJobSkillId().getJobId()).isEqualTo(jobId);
    }

    @Test
    void duplicateSkillsInRequestAreCollapsedCaseInsensitively() {
        Job job = Job.builder().id(UUID.randomUUID()).build();

        mapper.updateEntity(job, request(
                skillReq("Kafka", false, true),
                skillReq(" kafka ", true, true),
                skillReq("Postgres", false, true)));

        assertThat(job.getJobSkills())
                .extracting(s -> s.getJobSkillId().getSkill())
                .containsExactlyInAnyOrder("Kafka", "Postgres");
    }

    @Test
    void toEntityTrimsCompanyAndSkillsAndAppliesSkillDefaults() {
        CreateJobReq req = new CreateJobReq();
        req.setCompanyName("  Acme Corp  ");
        req.setTitle("Java Dev");
        req.setDescription("Build APIs");
        req.setLevel(JobLevel.MIDDLE);
        req.setJobType(JobType.FULL_TIME);
        req.setWorkMode(WorkMode.REMOTE);
        req.setDeadline(OffsetDateTime.now().plusDays(14));
        req.setSkills(List.of(
                JobSkillReq.builder().skill("  Java  ").mustHave(null).required(null).build(),
                JobSkillReq.builder().skill("Docker").mustHave(true).required(false).build()));

        Job entity = mapper.toEntity(req);

        assertThat(entity.getCompanyName()).isEqualTo("Acme Corp");
        Map<String, JobSkill> byName = entity.getJobSkills().stream()
                .collect(Collectors.toMap(s -> s.getJobSkillId().getSkill(), Function.identity()));
        assertThat(byName).containsOnlyKeys("Java", "Docker");
        assertThat(byName.get("Java").getMustHave()).isFalse();
        assertThat(byName.get("Java").getRequired()).isTrue();
        assertThat(byName.get("Docker").getMustHave()).isTrue();
        assertThat(byName.get("Docker").getRequired()).isFalse();
    }

    @Test
    void toResponseMapsNestedLocationIndustryAndHandlesNulls() {
        UUID parentLocId = UUID.randomUUID();
        UUID locId = UUID.randomUUID();
        UUID indId = UUID.randomUUID();
        Location parentLoc = Location.builder().id(parentLocId).name("Vietnam").build();
        Location loc = Location.builder().id(locId).name("Hanoi").parent(parentLoc).build();
        Industry ind = Industry.builder().id(indId).name("IT").build();

        Job job = Job.builder()
                .id(UUID.randomUUID())
                .companyName("Acme")
                .title("Dev")
                .location(loc)
                .industry(ind)
                .build();
        job.addSkill(skill(job.getId(), "Java", true, true));

        JobRes res = mapper.toResponse(job);
        assertThat(res.getLocation().getId()).isEqualTo(locId);
        assertThat(res.getLocation().getParentId()).isEqualTo(parentLocId);
        assertThat(res.getIndustry().getId()).isEqualTo(indId);
        assertThat(res.getIndustry().getParentId()).isNull();
        assertThat(res.getSkills()).hasSize(1);

        Job emptyJob = Job.builder().id(UUID.randomUUID()).build();
        emptyJob.setJobSkills(null);
        JobRes emptyRes = mapper.toResponse(emptyJob);
        assertThat(emptyRes.getLocation()).isNull();
        assertThat(emptyRes.getIndustry()).isNull();
        assertThat(emptyRes.getSkills()).isEmpty();
    }

    private static JobSkill skill(UUID jobId, String name, boolean mustHave, boolean required) {
        return JobSkill.builder()
                .jobSkillId(JobSkill.JobSkillId.builder().jobId(jobId).skill(name).build())
                .mustHave(mustHave)
                .required(required)
                .build();
    }

    private static JobSkillReq skillReq(String name, boolean mustHave, boolean required) {
        return JobSkillReq.builder().skill(name).mustHave(mustHave).required(required).build();
    }

    private static UpdateJobReq request(JobSkillReq... skills) {
        UpdateJobReq req = new UpdateJobReq();
        req.setCompanyName("Acme Corp");
        req.setTitle("Backend Developer");
        req.setDescription("desc");
        req.setLevel(JobLevel.SENIOR);
        req.setJobType(JobType.FULL_TIME);
        req.setWorkMode(WorkMode.HYBRID);
        req.setDeadline(OffsetDateTime.now().plusDays(7));
        req.setSkills(List.of(skills));
        return req;
    }
}
