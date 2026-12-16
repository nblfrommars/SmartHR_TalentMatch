package com.hr.user.cv.dto.response;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.dto.response.RecruitmentStats.Bucket;
import com.hr.user.cv.dto.response.RecruitmentStats.Period;
import com.hr.user.cv.enums.ApplicationStatus;
import com.hr.user.cv.integration.JobServiceClient.JobSnapshot;
import com.hr.user.cv.repository.JobApplicationRepository.RecruitmentEvent;

class RecruitmentStatsTest {
    @Test
    void countsApplicationAndHireInSeparateVietnamCalendarDays() {
        JobSnapshot job = new JobSnapshot();
        job.setId(UUID.randomUUID());
        job.setTitle("Backend Developer");
        job.setPublishedAt(OffsetDateTime.parse("2026-11-01T00:00:00+07:00"));

        RecruitmentEvent hired = event(job, "2026-11-30T16:59:59Z", "2026-11-30T17:00:00Z");
        RecruitmentEvent legacy = event(job, "2026-11-29T18:00:00Z", null);
        RecruitmentEvent outside = event(job, "2026-12-01T17:00:00Z", "2026-12-01T17:00:00Z");

        var november = RecruitmentStats.summarize(List.of(job), List.of(job), List.of(hired, legacy),
                period("2026-11-01", "2026-11-30"));
        assertThat(november.published()).isEqualTo(1);
        assertThat(november.applied()).isEqualTo(2);
        assertThat(november.hired()).isZero();

        var december = RecruitmentStats.summarize(List.of(job), List.of(job), List.of(hired, outside),
                period("2026-12-01", "2026-12-01"));
        assertThat(december.applied()).isZero();
        assertThat(december.hired()).isEqualTo(1);
        assertThat(december.timeline()).containsExactly(
                new Bucket(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-01"), 0, 1));
    }

    @Test
    void clipsWeekAtTheSelectedRangeForDrillDown() {
        JobSnapshot job = new JobSnapshot();
        job.setId(UUID.randomUUID());
        RecruitmentEvent event = event(job, "2026-12-02T02:00:00Z", null);

        var stats = RecruitmentStats.summarize(List.of(job), List.of(job), List.of(event),
                period("2026-12-02", "2027-01-15"));

        assertThat(stats.timeline()).containsExactly(
                new Bucket(LocalDate.parse("2026-12-02"), LocalDate.parse("2026-12-06"), 1, 0));
    }

    @Test
    void rejectsInvertedDates() {
        assertThatThrownBy(() -> period("2026-12-02", "2026-12-01"))
                .isInstanceOf(ResponseStatusException.class);
    }

    private static Period period(String from, String to) {
        return new Period(LocalDate.parse(from), LocalDate.parse(to));
    }

    private static RecruitmentEvent event(JobSnapshot job, String applied, String hired) {
        RecruitmentEvent event = mock(RecruitmentEvent.class);
        when(event.getJobId()).thenReturn(job.getId());
        when(event.getAppliedAt()).thenReturn(Instant.parse(applied));
        when(event.getHiredAt()).thenReturn(hired == null ? null : Instant.parse(hired));
        when(event.getStatus()).thenReturn(ApplicationStatus.HIRED);
        return event;
    }
}
