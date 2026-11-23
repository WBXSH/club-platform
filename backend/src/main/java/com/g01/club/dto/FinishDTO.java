package com.g01.club.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class FinishDTO {

    @NotNull(message = "实际支出不能为空")
    @DecimalMin(value = "0.01", message = "实际支出必须大于 0")
    private BigDecimal actualAmount;

    @NotNull(message = "票据张数不能为空")
    @Min(value = 1, message = "票据张数至少 1 张")
    private Integer invoiceCount;

    @Size(max = 1000, message = "结项总结长度不能超过 1000")
    private String summary;

    @Size(max = 1000, message = "附件地址长度不能超过 1000")
    private String attachmentUrls;
}
