package com.hr.user.cv.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.dto.request.CVSkillRequest;
import com.hr.user.cv.dto.request.CreateCVProfileRequest;
import com.hr.user.cv.dto.response.CVDetailResponse;
import com.hr.user.cv.entity.Attachment;
import com.hr.user.cv.entity.CVProfile;
import com.hr.user.cv.entity.Location;
import com.hr.user.cv.entity.Skill;
import com.hr.user.cv.entity.User;
import com.hr.user.cv.enums.UserRole;
import com.hr.user.cv.event.CVProfileEventData;
import com.hr.user.cv.event.CVProfileEventMapper;
import com.hr.user.cv.event.CVProfileEventPublisher;
import com.hr.user.cv.event.CVProfileEventType;
import com.hr.user.cv.integration.JobServiceClient;
import com.hr.user.cv.repository.AttachmentRepository;
import com.hr.user.cv.repository.CVProfileRepository;
import com.hr.user.cv.repository.LocationRepository;
import com.hr.user.cv.repository.PositionRepository;
import com.hr.user.cv.repository.UserRepository;
import com.hr.user.cv.service.AttachmentService;
import com.hr.user.cv.skill.SkillService;

class CVProfileServiceImplTest {

    private final CVProfileRepository cvProfileRepository = mock(CVProfileRepository.class);
    private final AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final PositionRepository positionRepository = mock(PositionRepository.class);
    private final LocationRepository locationRepository = mock(LocationRepository.class);
    private final SkillService skillService = mock(SkillService.class);
    private final CVProfileEventPublisher eventPublisher = mock(CVProfileEventPublisher.class);
    private final JobServiceClient jobServiceClient = mock(JobServiceClient.class);
    private final CVProfileEventMapper eventMapper = mock(CVProfileEventMapper.class);
    private final AttachmentService attachmentService = mock(AttachmentService.class);

    private final CVProfileServiceImpl service = new CVProfileServiceImpl(
            cvProfileRepository, attachmentRepository, userRepository, positionRepository,
            locationRepository, skillService, eventPublisher, jobServiceClient, eventMapper, attachmentService);

    private final UUID userId = UUID.randomUUID();

    private User activeApplicant() {
        User u = new User();
        u.setId(userId);
        u.setRole(UserRole.USER);
        u.setActive(true);
        u.setDeleted(false);
        return u;
    }

    @Test
    void createSavesProfileDeduplicatesSkillsWithMaxYearsAndPublishesEvent() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeApplicant()));
        when(cvProfileRepository.existsById(userId)).thenReturn(false);

        Skill java = new Skill();
        java.setId(1L);
        java.setTitle("Java");
        CVSkillRequest s1 = new CVSkillRequest();
        s1.setSkill("Java");
        s1.setYearsOfExperience(2);
        CVSkillRequest s2 = new CVSkillRequest();
        s2.setSkill("java");
        s2.setYearsOfExperience(5);
        when(skillService.resolve(s1, userId)).thenReturn(List.of(java));
        when(skillService.resolve(s2, userId)).thenReturn(List.of(java));
        when(cvProfileRepository.save(any(CVProfile.class))).thenAnswer(inv -> inv.getArgument(0));
        when(eventMapper.toEventData(any())).thenReturn(mock(CVProfileEventData.class));

        CreateCVProfileRequest req = new CreateCVProfileRequest();
        req.setSummary("Backend dev");
        req.setSkills(List.of(s1, s2));

        CVDetailResponse res = service.create(userId, req);

        assertThat(res.getSkills()).hasSize(1);
        assertThat(res.getSkills().get(0).getYearsOfExperience()).isEqualTo(5);
        verify(eventPublisher).publish(eq(CVProfileEventType.CREATED), eq(userId), any());
    }

    @Test
    void createRejectsWhenCvAlreadyExists() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeApplicant()));
        when(cvProfileRepository.existsById(userId)).thenReturn(true);

        assertThatThrownBy(() -> service.create(userId, new CreateCVProfileRequest()))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void createRejectsInactiveOrNonUserAccount() {
        User hr = activeApplicant();
        hr.setRole(UserRole.HR);
        when(userRepository.findById(userId)).thenReturn(Optional.of(hr));

        assertThatThrownBy(() -> service.create(userId, new CreateCVProfileRequest()))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void createRejectsAttachmentOwnedByAnotherUser() {
        UUID foreignAttachmentId = UUID.randomUUID();
        Attachment attachment = new Attachment();
        attachment.setId(foreignAttachmentId);
        attachment.setCreatedBy(UUID.randomUUID());

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeApplicant()));
        when(cvProfileRepository.existsById(userId)).thenReturn(false);
        when(attachmentRepository.findById(foreignAttachmentId)).thenReturn(Optional.of(attachment));

        CreateCVProfileRequest req = new CreateCVProfileRequest();
        req.setCvAttachmentId(foreignAttachmentId);

        assertThatThrownBy(() -> service.create(userId, req))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void createRejectsMissingPositionOrInactiveLocation() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeApplicant()));
        when(cvProfileRepository.existsById(userId)).thenReturn(false);
        when(positionRepository.existsById(99L)).thenReturn(false);

        CreateCVProfileRequest badPos = new CreateCVProfileRequest();
        badPos.setPositionId(99L);
        assertThatThrownBy(() -> service.create(userId, badPos))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        Location inactive = new Location();
        inactive.setActive(false);
        when(locationRepository.findById(7L)).thenReturn(Optional.of(inactive));
        CreateCVProfileRequest badLoc = new CreateCVProfileRequest();
        badLoc.setWorkLocationId(7L);
        assertThatThrownBy(() -> service.create(userId, badLoc))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void updateDeletesReplacedUnusedAttachmentsAndPublishesEvent() {
        UUID oldFileId = UUID.randomUUID();
        UUID newFileId = UUID.randomUUID();
        CVProfile existing = new CVProfile();
        existing.setUserId(userId);
        existing.setCvAttachmentId(oldFileId);

        Attachment newAtt = new Attachment();
        newAtt.setId(newFileId);
        newAtt.setCreatedBy(userId);

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeApplicant()));
        when(cvProfileRepository.findById(userId)).thenReturn(Optional.of(existing));
        when(cvProfileRepository.existsById(userId)).thenReturn(true);
        when(attachmentRepository.findById(newFileId)).thenReturn(Optional.of(newAtt));
        when(cvProfileRepository.saveAndFlush(existing)).thenReturn(existing);
        when(eventMapper.toEventData(any())).thenReturn(mock(CVProfileEventData.class));

        CreateCVProfileRequest req = new CreateCVProfileRequest();
        req.setCvAttachmentId(newFileId);

        service.update(userId, req);

        verify(attachmentService).deleteIfUnused(oldFileId);
        verify(eventPublisher).publish(eq(CVProfileEventType.UPDATED), eq(userId), any());
    }

    @Test
    void deleteRemovesProfileCleansUnusedFilesAndPublishesDeletedEvent() {
        UUID cvFile = UUID.randomUUID();
        CVProfile existing = new CVProfile();
        existing.setUserId(userId);
        existing.setCvAttachmentId(cvFile);

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeApplicant()));
        when(cvProfileRepository.findById(userId)).thenReturn(Optional.of(existing));

        service.delete(userId);

        verify(cvProfileRepository).delete(existing);
        verify(attachmentService).deleteIfUnused(cvFile);
        verify(eventPublisher).publish(eq(CVProfileEventType.DELETED), eq(userId), any());
    }
}
