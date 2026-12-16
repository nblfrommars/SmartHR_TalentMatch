package com.smarthr.job.dto.req;

import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateJobReq extends JobReq {

    @PositiveOrZero
    private Integer version;
}
