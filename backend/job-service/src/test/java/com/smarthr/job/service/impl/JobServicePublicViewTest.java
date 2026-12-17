package com.smarthr.job.service.impl;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.smarthr.job.dto.res.JobRes;
import com.smarthr.job.dto.res.JobSkillRes;

class JobServicePublicViewTest {

    @Test
    void publicViewStripsCreatedByAndBonusSkillsOnly() {
        JobRes res = JobRes.builder()
                .id(UUID.randomUUID())
                .createdBy(UUID.randomUUID())
                .title("Backend Engineer")
                .skills(List.of(
                        JobSkillRes.builder().skill("Java").mustHave(true).required(true).build(),
                        JobSkillRes.builder().skill("Spring").mustHave(false).required(true).build(),
                        JobSkillRes.builder().skill("SQL").mustHave(false).required(null).build(),
                        JobSkillRes.builder().skill("Kubernetes").mustHave(false).required(false).build()))
                .build();

        JobRes pub = JobServiceImpl.publicView(res);

        assertThat(pub.getCreatedBy()).isNull();
        assertThat(pub.getSkills())
                .extracting(JobSkillRes::getSkill)
                .containsExactly("Java", "Spring", "SQL");
    }

    @Test
    void publicViewHandlesNullSkillsSafely() {
        JobRes res = JobRes.builder()
                .id(UUID.randomUUID())
                .createdBy(UUID.randomUUID())
                .skills(null)
                .build();

        JobRes pub = JobServiceImpl.publicView(res);

        assertThat(pub.getCreatedBy()).isNull();
        assertThat(pub.getSkills()).isNull();
    }
}
