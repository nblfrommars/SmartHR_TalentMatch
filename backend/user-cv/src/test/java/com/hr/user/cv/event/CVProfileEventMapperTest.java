package com.hr.user.cv.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import com.hr.user.cv.dto.response.CVDetailResponse;
import com.hr.user.cv.dto.response.CVSkillResponse;
import com.hr.user.cv.entity.Position;
import com.hr.user.cv.integration.JobServiceClient;
import com.hr.user.cv.repository.PositionRepository;

class CVProfileEventMapperTest {
    private final PositionRepository positions = mock(PositionRepository.class);
    private final JobServiceClient jobService = mock(JobServiceClient.class);
    private final CVProfileEventMapper mapper = new CVProfileEventMapper(positions, jobService);

    @Test
    void eventCarriesLevelLocationNameAndParentLocation() {
        UUID district = UUID.randomUUID();
        UUID city = UUID.randomUUID();
        Position middle = new Position();
        middle.setCode("MIDDLE");
        middle.setName("Middle");
        when(positions.findById(4L)).thenReturn(Optional.of(middle));
        when(jobService.locationName(district)).thenReturn("Cầu Giấy");
        when(jobService.locationParentId(district)).thenReturn(city);

        CVSkillResponse skill = new CVSkillResponse(1L, "Kế toán tổng hợp", 3);
        CVDetailResponse cv = new CVDetailResponse();
        cv.setUserId(UUID.randomUUID());
        cv.setPositionId(4L);
        cv.setLocationId(district);
        cv.setSkills(List.of(skill));

        CVProfileEventData data = mapper.toEventData(cv);

        assertThat(data.positionCode()).isEqualTo("MIDDLE");
        assertThat(data.locationName()).isEqualTo("Cầu Giấy");
        assertThat(data.locationParentId()).isEqualTo(city);
        assertThat(data.skills()).containsExactly(new CVProfileSkillEventData("Kế toán tổng hợp", 3));
    }

    @Test
    void noLocationMeansNoParent() {
        CVDetailResponse cv = new CVDetailResponse();
        cv.setUserId(UUID.randomUUID());
        cv.setSkills(List.of());

        CVProfileEventData data = mapper.toEventData(cv);

        assertThat(data.locationId()).isNull();
        assertThat(data.locationParentId()).isNull();
    }
}
