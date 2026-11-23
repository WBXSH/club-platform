package com.g01.club.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ActivityItemDTO {

    @NotBlank(message = "明细名称不能为空")
    @Size(max = 50, message = "明细名称长度不能超过 50")
    private String itemName;

    @NotBlank(message = "经费科目不能为空")
    @Size(max = 20)
    private String itemType;

    @DecimalMin(value = "0.01", message = "明细金额必须大于 0")
    private BigDecimal amount;

    @Size(max = 200, message = "备注长度不能超过 200")
    private String remark;
}
