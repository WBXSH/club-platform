package com.g01.club.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "经费审批入参")
public class FundApproveDTO {

    @NotBlank(message = "审批动作不能为空")
    @Schema(description = "APPROVE / REJECT")
    private String action;

    @DecimalMin(value = "0.01", message = "批准金额必须大于 0")
    @Schema(description = "批准金额（action=APPROVE 时必填）")
    private BigDecimal approvedAmount;

    @Size(max = 500, message = "意见长度不能超过 500")
    private String comment;
}
