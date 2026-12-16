package com.hr.user.cv.service;

import java.util.List;
import java.util.UUID;

import com.hr.user.cv.dto.request.ApplyJobRequest;
import com.hr.user.cv.dto.response.JobApplicationResponse;
import com.hr.user.cv.dto.response.RecruitmentStats;
import com.hr.user.cv.enums.ApplicationStatus;

public interface JobApplicationService {

    JobApplicationResponse apply(UUID applicantId, UUID jobId, ApplyJobRequest request);

    List<JobApplicationResponse> getMyApplications(UUID applicantId);

    List<JobApplicationResponse> getApplicationsForOwnedJob(UUID hrId, UUID jobId, String bearerToken);

    RecruitmentStats getRecruitmentStats(UUID hrId, UUID jobId, String bearerToken, RecruitmentStats.Period period);

    RecruitmentStats.Detail getRecruitmentDetails(UUID hrId, UUID jobId, String bearerToken,
            RecruitmentStats.Period period, RecruitmentStats.Metric metric, int page);

    void withdraw(UUID applicantId, UUID applicationId);

    JobApplicationResponse updateStatus(UUID hrId, UUID applicationId, ApplicationStatus status, String bearerToken);

    /** HR được xem file CV đã nộp vào job của chính HR đó. */
    boolean hrCanViewAttachment(UUID hrId, UUID attachmentId, String bearerToken);

    /** job-service đã xóa job: các đơn còn đang xét chuyển sang JOB_REMOVED. Trả về số đơn đã đổi. */
    int onJobDeleted(UUID jobId);
}
