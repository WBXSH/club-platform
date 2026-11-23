package com.g01.club.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "审核入参（审核驳回时意见必填）")
public class ReviewDTO {

    @NotBlank(message = "审核动作不能为空")
    @Schema(description = "APPROVE / REJECT")
    private String action;

    @Size(max = 500, message = "意见长度不能超过 500")
    private String comment;
}
