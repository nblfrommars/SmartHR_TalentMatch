package com.hr.user.cv.event;

import org.springframework.stereotype.Component;

import com.hr.user.cv.dto.response.CVDetailResponse;
import com.hr.user.cv.entity.Position;
import com.hr.user.cv.integration.JobServiceClient;
import com.hr.user.cv.repository.PositionRepository;

import lombok.RequiredArgsConstructor;

/** Dựng dữ liệu event cv_profile.created / updated, kèm tên vị trí và địa điểm (không chỉ id). */
@Component
@RequiredArgsConstructor
public class CVProfileEventMapper {

    private final PositionRepository positionRepository;
    private final JobServiceClient jobServiceClient;

    public CVProfileEventData toEventData(CVDetailResponse response) {
        Position position = response.getPositionId() == null ? null
                : positionRepository.findById(response.getPositionId()).orElse(null);
        return new CVProfileEventData(
                response.getUserId(),
                response.getPositionId(),
                position == null ? null : position.getCode(),
                position == null ? null : position.getName(),
                response.getWorkLocationId(),
                response.getLocationId(),
                jobServiceClient.locationName(response.getLocationId()),
                response.getCvAttachmentId(),
                response.getSummary(),
                response.getEduLevel(),
                response.getEducation(),
                response.isSearchable(),
                response.getSkills().stream()
                        .map(skill -> new CVProfileSkillEventData(skill.getSkill(), skill.getYearsOfExperience()))
                        .toList(),
                jobServiceClient.locationParentId(response.getLocationId()));
    }
}
