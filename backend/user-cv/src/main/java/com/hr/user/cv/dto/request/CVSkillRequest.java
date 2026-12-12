package com.hr.user.cv.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.Data;

@Data
public class CVSkillRequest {

    private Long skillId;

    @JsonAlias("title")
    @Size(max = 100, message = "Tên kỹ năng tối đa 100 ký tự")
    private String skill; // title vẫn được hỗ trợ để tương thích request cũ

    @NotNull
    @Min(0)
    private Integer yearsOfExperience;
}
