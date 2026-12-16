package com.hr.user.cv.integration;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import lombok.Data;

@Component
public class JobServiceClient {

    private static final Duration LOCATION_CACHE_TTL = Duration.ofMinutes(10);

    private final RestClient restClient;

    private volatile Map<UUID, LocationItem> locations = Map.of();
    private volatile Instant locationsLoadedAt = Instant.EPOCH;

    public JobServiceClient(@Value("${job-service.base-url}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    /** Job còn nhận đơn: endpoint công khai, không cần token. */
    public JobSnapshot getOpenJob(UUID jobId) {
        JobSnapshot job = fetch(jobId, null, "Unable to verify job");
        if (!"OPEN".equalsIgnoreCase(job.getStatus())
                || job.getDeadline() == null || !job.getDeadline().isAfter(OffsetDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Job is not open for applications");
        }
        return job;
    }

    /**
     * Lấy job kèm access token của người gọi. job-service chỉ trả job đã đóng / hết hạn cho người tạo, nên
     * phải chuyển tiếp token của HR thì HR mới xem được ứng viên của job đã đóng.
     */
    public JobSnapshot getJob(UUID jobId, String bearerToken) {
        return fetch(jobId, bearerToken, "Unable to verify job owner");
    }

    public List<JobSnapshot> getOwnedJobs(String bearerToken) {
        List<JobSnapshot> jobs = new ArrayList<>();
        for (int page = 0; ; page++) {
            int pageNumber = page;
            try {
                JobPage result = restClient.get()
                        .uri(builder -> builder.path("/api/v1/jobs/my")
                                .queryParam("page", pageNumber).queryParam("size", 100)
                                .queryParam("sort", "id,asc").build())
                        .headers(headers -> headers.setBearerAuth(bearerToken))
                        .retrieve().body(JobPage.class);
                if (result == null || result.content() == null || result.totalPages() == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid job-service page");
                }
                jobs.addAll(result.content());
                if (page + 1 >= result.totalPages()) {
                    return jobs;
                }
            } catch (RestClientException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to load owned jobs", ex);
            }
        }
    }

    /** Id có trong danh mục địa điểm của job-service ({@code GET /api/v1/jobs/locations}). */
    public boolean locationExists(UUID locationId) {
        if (Duration.between(locationsLoadedAt, Instant.now()).compareTo(LOCATION_CACHE_TTL) > 0
                || !locations.containsKey(locationId)) {
            reloadLocations();
        }
        return locations.containsKey(locationId);
    }

    /**
     * Tên địa điểm (gửi kèm event CV để ai-matching lọc ứng viên theo địa điểm). Không lấy được thì null:
     * không làm hỏng việc lưu CV.
     */
    public String locationName(UUID locationId) {
        LocationItem item = location(locationId);
        return item == null ? null : (item.getName() == null ? "" : item.getName());
    }

    /**
     * Id tỉnh/thành chứa địa điểm (null nếu địa điểm đã là cấp tỉnh). Gửi kèm event CV để ai-matching chấm
     * điểm địa điểm: cùng tỉnh khác quận vẫn được coi là gần.
     */
    public UUID locationParentId(UUID locationId) {
        LocationItem item = location(locationId);
        return item == null ? null : item.getParentId();
    }

    private LocationItem location(UUID locationId) {
        if (locationId == null) {
            return null;
        }
        try {
            return locationExists(locationId) ? locations.get(locationId) : null;
        } catch (ResponseStatusException ex) {
            return locations.get(locationId);
        }
    }

    private synchronized void reloadLocations() {
        try {
            List<LocationItem> items = restClient.get()
                    .uri("/api/v1/jobs/locations")
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<LocationItem>>() {});
            locations = items == null ? Map.of()
                    : items.stream().filter(item -> item.getId() != null)
                            .collect(Collectors.toUnmodifiableMap(LocationItem::getId, item -> item, (a, b) -> a));
            locationsLoadedAt = Instant.now();
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to load locations from job-service", ex);
        }
    }

    private JobSnapshot fetch(UUID jobId, String bearerToken, String failureMessage) {
        try {
            JobSnapshot job = restClient.get()
                    .uri("/api/v1/jobs/{id}", jobId)
                    .headers(h -> {
                        if (bearerToken != null) {
                            h.set(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken);
                        }
                    })
                    .retrieve()
                    .body(JobSnapshot.class);
            if (job == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
            }
            return job;
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found", ex);
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, failureMessage, ex);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Job-service is unavailable", ex);
        }
    }

    @Data
    public static class JobSnapshot {
        private UUID id;
        private String title;
        private String status;
        private OffsetDateTime deadline;
        private OffsetDateTime publishedAt;
        private UUID createdBy;
    }

    private record JobPage(List<JobSnapshot> content, Integer totalPages) {
    }

    @Data
    public static class LocationItem {
        private UUID id;
        private String name;
        private UUID parentId;
    }
}
