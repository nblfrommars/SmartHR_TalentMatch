package com.hr.user.cv.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.dto.response.AttachmentResponse;
import com.hr.user.cv.dto.response.AttachmentUrlResponse;
import com.hr.user.cv.entity.Attachment;
import com.hr.user.cv.enums.ApplicationStatus;
import com.hr.user.cv.repository.AttachmentRepository;
import com.hr.user.cv.repository.CVProfileRepository;
import com.hr.user.cv.repository.JobApplicationRepository;

import io.minio.BucketExistsArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;

class AttachmentServiceImplTest {

    private final MinioClient minioClient = mock(MinioClient.class);
    private final MinioClient publicMinioClient = mock(MinioClient.class);
    private final AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
    private final JobApplicationRepository applicationRepository = mock(JobApplicationRepository.class);
    private final CVProfileRepository cvProfileRepository = mock(CVProfileRepository.class);

    private AttachmentServiceImpl service;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new AttachmentServiceImpl(
                minioClient, publicMinioClient, attachmentRepository, applicationRepository, cvProfileRepository);
        ReflectionTestUtils.setField(service, "bucket", "smarthr-files");
    }

    @Test
    void uploadRejectsEmptyOversizeAndUnsupportedFile() {
        MockMultipartFile empty = new MockMultipartFile("file", "cv.pdf", "application/pdf", new byte[0]);
        assertThatThrownBy(() -> service.upload(userId, empty))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        MockMultipartFile oversize = new MockMultipartFile("file", "cv.pdf", "application/pdf", new byte[5 * 1024 * 1024 + 1]);
        assertThatThrownBy(() -> service.upload(userId, oversize))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        MockMultipartFile html = new MockMultipartFile(
                "file", "evil.pdf", "application/pdf", "<html><script>".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service.upload(userId, html))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
    }

    @Test
    void uploadStoresValidPdfInMinioAndSavesMetadata() throws Exception {
        byte[] pdfBytes = "%PDF-1.7\ncontent".getBytes(StandardCharsets.ISO_8859_1);
        MockMultipartFile pdf = new MockMultipartFile("file", "my cv.pdf", "application/octet-stream", pdfBytes);
        when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);
        when(attachmentRepository.save(any(Attachment.class))).thenAnswer(inv -> inv.getArgument(0));

        AttachmentResponse res = service.upload(userId, pdf);

        assertThat(res.getContentType()).isEqualTo("application/pdf");
        assertThat(res.getOriginalFilename()).isEqualTo("my cv.pdf");
        assertThat(res.getCreatedBy()).isEqualTo(userId);
        verify(minioClient).putObject(any(PutObjectArgs.class));
    }

    @Test
    void createDownloadUrlRejectsNonOwnerAndAllowsAdmin() throws Exception {
        UUID attachmentId = UUID.randomUUID();
        Attachment attachment = new Attachment();
        attachment.setId(attachmentId);
        attachment.setBucket("smarthr-files");
        attachment.setObjectKey("owner/id/cv.pdf");
        attachment.setOriginalFilename("cv.pdf");
        attachment.setContentType("application/pdf");
        attachment.setCreatedBy(userId);

        when(attachmentRepository.findById(attachmentId)).thenReturn(Optional.of(attachment));
        when(publicMinioClient.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class)))
                .thenReturn("https://minio.local/presigned");

        UUID otherUser = UUID.randomUUID();
        assertThatThrownBy(() -> service.createDownloadUrl(otherUser, false, attachmentId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        AttachmentUrlResponse adminUrl = service.createDownloadUrl(otherUser, true, attachmentId);
        assertThat(adminUrl.getUrl()).isEqualTo("https://minio.local/presigned");
    }

    @Test
    void deleteRejectsAttachmentInUseByApplicationOrCvProfile() {
        UUID attachmentId = UUID.randomUUID();
        Attachment attachment = new Attachment();
        attachment.setId(attachmentId);
        attachment.setCreatedBy(userId);
        when(attachmentRepository.findById(attachmentId)).thenReturn(Optional.of(attachment));

        when(applicationRepository.existsByCvAttachmentIdAndStatusNot(attachmentId, ApplicationStatus.WITHDRAWN))
                .thenReturn(true);
        assertThatThrownBy(() -> service.delete(userId, false, attachmentId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        when(applicationRepository.existsByCvAttachmentIdAndStatusNot(attachmentId, ApplicationStatus.WITHDRAWN))
                .thenReturn(false);
        when(cvProfileRepository.existsByCvAttachmentIdOrImageAttachmentId(attachmentId, attachmentId))
                .thenReturn(true);
        assertThatThrownBy(() -> service.delete(userId, false, attachmentId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }
}
