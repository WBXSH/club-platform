package com.g01.club.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Schema(description = "新增/编辑活动草稿入参")
public class ActivitySaveDTO {

    @NotBlank(message = "活动名称不能为空")
    @Size(max = 100, message = "活动名称长度不能超过 100")
    private String title;

    @NotBlank(message = "活动类别不能为空")
    @Size(max = 20)
    private String category;

    @NotBlank(message = "活动地点不能为空")
    @Size(max = 100, message = "活动地点长度不能超过 100")
    private String location;

    @NotNull(message = "开始时间不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    @NotNull(message = "结束时间不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    @NotNull(message = "预计参与人数不能为空")
    @Min(value = 1, message = "预计参与人数至少为 1")
    private Integer expectedParticipants;

    @Size(max = 2000, message = "活动方案长度不能超过 2000")
    private String description;

    @NotNull(message = "申请金额不能为空")
    @DecimalMin(value = "0.01", message = "申请金额必须大于 0")
    private BigDecimal applyAmount;

    @Valid
    @Size(min = 1, message = "至少填写 1 条经费明细")
    private List<ActivityItemDTO> items;
}
