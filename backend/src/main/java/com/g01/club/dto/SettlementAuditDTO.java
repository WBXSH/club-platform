package com.g01.club.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class SettlementAuditDTO {

    @NotBlank(message = "审批动作不能为空")
    private String action;

    @Size(max = 500, message = "意见长度不能超过 500")
    private String comment;
}
