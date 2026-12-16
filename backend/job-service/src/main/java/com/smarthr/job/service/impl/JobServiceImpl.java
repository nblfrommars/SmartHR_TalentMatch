package com.smarthr.job.service.impl;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.smarthr.job.dto.req.CreateJobReq;
import com.smarthr.job.dto.req.UpdateJobReq;
import com.smarthr.job.dto.res.JobRes;
import com.smarthr.job.event.JobEventType;
import com.smarthr.job.event.OutboxPublisher;
import com.smarthr.job.mapper.JobMapper;
import com.smarthr.job.model.entity.Industry;
import com.smarthr.job.model.entity.Job;
import com.smarthr.job.model.entity.Location;
import com.smarthr.job.model.enums.JobLevel;
import com.smarthr.job.model.enums.JobStatus;
import com.smarthr.job.repo.IndustryRepo;
import com.smarthr.job.repo.JobRepo;
import com.smarthr.job.repo.JobSpecifications;
import com.smarthr.job.repo.LocationRepo;
import com.smarthr.job.service.JobService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class JobServiceImpl implements JobService {

    private final JobRepo jobRepo;
    private final IndustryRepo industryRepo;
    private final LocationRepo locationRepo;
    private final JobMapper jobMapper;
    private final OutboxPublisher outboxPublisher;

    @Override
    @Transactional
    public JobRes createJob(CreateJobReq req, UUID createdBy) {
        Job job = jobMapper.toEntity(req);
        job.setIndustry(findIndustry(req.getIndustryId()));
        job.setLocation(findLocation(req.getLocationId()));
        job.setCreatedBy(createdBy);
        job.setStatus(JobStatus.OPEN);
        job.setPublishedAt(OffsetDateTime.now());

        Job saved = jobRepo.saveAndFlush(job);
        JobRes res = jobMapper.toResponse(saved);
        outboxPublisher.publish(JobEventType.CREATED, saved.getId(), res);
        return res;
    }

    @Override
    @Transactional
    public JobRes updateJob(UUID id, UpdateJobReq req, UUID userId) {
        Job job = findOwnedJob(id, userId);
        if (job.getStatus() == JobStatus.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A closed job cannot be edited");
        }
        if (req.getVersion() != null && !req.getVersion().equals(job.getVersion())) {
            throw new OptimisticLockingFailureException("The job was modified after it was loaded for editing");
        }

        jobMapper.updateEntity(job, req);
        job.setIndustry(findIndustry(req.getIndustryId()));
        job.setLocation(findLocation(req.getLocationId()));
        touch(job);

        Job saved = jobRepo.saveAndFlush(job);
        JobRes res = jobMapper.toResponse(saved);
        outboxPublisher.publish(JobEventType.UPDATED, saved.getId(), res);
        return res;
    }

    @Override
    @Transactional(readOnly = true)
    public JobRes getJobById(UUID id, UUID userId) {
        Job job = jobRepo.findById(id).orElseThrow(JobServiceImpl::jobNotFound);
        boolean owner = userId != null && userId.equals(job.getCreatedBy());
        boolean publiclyVisible = job.getStatus() == JobStatus.OPEN && job.getDeadline().isAfter(OffsetDateTime.now());
        if (!owner && !publiclyVisible) {
            throw jobNotFound();
        }
        JobRes res = jobMapper.toResponse(job);
        return owner ? res : publicView(res);
    }

    /**
     * Bản công khai của tin (người không phải chủ tin): bỏ kỹ năng "Điểm cộng" (mustHave = false,
     * required = false, tiêu chí ngầm chỉ HR chủ tin thấy) và bỏ {@code createdBy} (mã tài khoản của HR).
     * Event job.events vẫn gửi bản đầy đủ cho các service khác.
     */
    static JobRes publicView(JobRes res) {
        res.setCreatedBy(null);
        if (res.getSkills() != null) {
            res.setSkills(res.getSkills().stream()
                    .filter(skill -> Boolean.TRUE.equals(skill.getMustHave())
                            || !Boolean.FALSE.equals(skill.getRequired()))
                    .toList());
        }
        return res;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<JobRes> getJobsByCreator(UUID userId, JobStatus status, Pageable pageable) {
        return jobRepo.findAll(JobSpecifications.ofCreator(userId, status), pageable)
                .map(jobMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<JobRes> searchJobs(UUID industryId, UUID locationId, Long salaryMin, Long salaryMax, JobLevel level,
            String companyName, String keyword, Pageable pageable) {
        Specification<Job> spec = JobSpecifications.openAndNotExpired(OffsetDateTime.now())
                .and(JobSpecifications.filter(industryId, locationId, salaryMin, salaryMax, level, companyName, keyword));
        return jobRepo.findAll(spec, pageable).map(job -> publicView(jobMapper.toResponse(job)));
    }

    @Override
    @Transactional
    public void closeJob(UUID id, UUID userId) {
        Job job = findOwnedJob(id, userId);
        if (job.getStatus() == JobStatus.CLOSED) {
            return;
        }
        job.setStatus(JobStatus.CLOSED);
        touch(job);

        Job saved = jobRepo.saveAndFlush(job);
        outboxPublisher.publish(JobEventType.CLOSED, saved.getId(), jobMapper.toResponse(saved));
    }

    @Override
    @Transactional
    public void deleteJob(UUID id, UUID userId) {
        Job job = findOwnedJob(id, userId);
        JobRes snapshot = jobMapper.toResponse(job);
        jobRepo.delete(job);
        jobRepo.flush();
        outboxPublisher.publish(JobEventType.DELETED, id, snapshot);
    }

    private static void touch(Job job) {
        job.setUpdatedAt(OffsetDateTime.now());
    }

    private Industry findIndustry(UUID industryId) {
        return industryRepo.findById(industryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Industry not found"));
    }

    private Location findLocation(UUID locationId) {
        return locationRepo.findById(locationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Location not found"));
    }

    private Job findOwnedJob(UUID id, UUID userId) {
        Job job = jobRepo.findById(id).orElseThrow(JobServiceImpl::jobNotFound);
        if (!job.getCreatedBy().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to modify this job");
        }
        return job;
    }

    private static ResponseStatusException jobNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
    }
}
