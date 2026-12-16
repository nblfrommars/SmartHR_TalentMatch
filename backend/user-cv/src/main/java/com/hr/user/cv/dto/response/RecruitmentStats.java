package com.hr.user.cv.dto.response;

import static java.time.DayOfWeek.MONDAY;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.enums.ApplicationStatus;
import com.hr.user.cv.integration.JobServiceClient.JobSnapshot;
import com.hr.user.cv.repository.JobApplicationRepository.RecruitmentEvent;

public record RecruitmentStats(long published, long applied, long hired,
        List<JobOption> jobs, List<JobTotals> byJob, List<Bucket> timeline) {

    public enum Metric {
        APPLIED, HIRED
    }

    public record Period(LocalDate from, LocalDate to) {
        private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

        public Period {
            if (from.getYear() < 1 || to.getYear() > 9999 || from.isAfter(to)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid recruitment date range");
            }
        }

        public Instant start() {
            return from.atStartOfDay(ZONE).toInstant();
        }

        public Instant end() {
            return to.plusDays(1).atStartOfDay(ZONE).toInstant();
        }

        private boolean includes(Instant time) {
            return time != null && !time.isBefore(start()) && time.isBefore(end());
        }

        private Period bucket(Instant time) {
            LocalDate date = time.atZone(ZONE).toLocalDate();
            long days = ChronoUnit.DAYS.between(from, to) + 1;
            if (days <= 31) {
                return new Period(date, date);
            }
            LocalDate first = days <= 120 ? date.with(TemporalAdjusters.previousOrSame(MONDAY))
                    : date.withDayOfMonth(1);
            LocalDate last = days <= 120 ? first.plusDays(6) : date.with(TemporalAdjusters.lastDayOfMonth());
            return new Period(first.isBefore(from) ? from : first, last.isAfter(to) ? to : last);
        }
    }

    public record JobOption(UUID id, String title, String status) {
    }

    public record JobTotals(UUID id, String title, String status, long applied, long hired) {
    }

    public record Bucket(LocalDate from, LocalDate to, long applied, long hired) {
    }

    public record Detail(List<JobApplicationResponse> applications, Map<UUID, String> jobTitles, long total,
            int totalPages) {
    }

    public static RecruitmentStats summarize(List<JobSnapshot> options, List<JobSnapshot> selectedJobs,
            Collection<RecruitmentEvent> events, Period period) {
        Map<UUID, Counts> byJob = new LinkedHashMap<>();
        selectedJobs.forEach(job -> byJob.put(job.getId(), new Counts()));
        Map<LocalDate, BucketCounts> timeline = new TreeMap<>();
        for (RecruitmentEvent event : events) {
            Counts job = byJob.get(event.getJobId());
            Instant appliedAt = event.getAppliedAt();
            if (period.includes(appliedAt)) {
                job.applied++;
                bucket(timeline, period.bucket(appliedAt)).applied++;
            }
            Instant hiredAt = event.getHiredAt();
            if (event.getStatus() == ApplicationStatus.HIRED && period.includes(hiredAt)) {
                job.hired++;
                bucket(timeline, period.bucket(hiredAt)).hired++;
            }
        }

        long published = selectedJobs.stream()
                .filter(job -> job.getPublishedAt() != null && period.includes(job.getPublishedAt().toInstant()))
                .count();
        List<JobTotals> jobTotals = selectedJobs.stream().map(job -> {
            Counts counts = byJob.get(job.getId());
            return new JobTotals(job.getId(), job.getTitle(), job.getStatus(), counts.applied, counts.hired);
        }).toList();
        return new RecruitmentStats(published, jobTotals.stream().mapToLong(JobTotals::applied).sum(),
                jobTotals.stream().mapToLong(JobTotals::hired).sum(),
                options.stream().map(job -> new JobOption(job.getId(), job.getTitle(), job.getStatus())).toList(),
                jobTotals, timeline.values().stream().map(bucket -> new Bucket(bucket.period.from(),
                        bucket.period.to(), bucket.counts.applied, bucket.counts.hired)).toList());
    }

    private static Counts bucket(Map<LocalDate, BucketCounts> timeline, Period period) {
        return timeline.computeIfAbsent(period.from(), start -> new BucketCounts(period, new Counts())).counts;
    }

    private static class Counts {
        private long applied;
        private long hired;
    }

    private record BucketCounts(Period period, Counts counts) {
    }
}
