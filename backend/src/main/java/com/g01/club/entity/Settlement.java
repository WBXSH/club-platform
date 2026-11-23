package com.g01.club.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("settlement")
public class Settlement {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String settlementNo;

    private Long activityId;

    private Long applicantId;

    private BigDecimal actualAmount;

    private Integer invoiceCount;

    private String summary;

    private String attachmentUrls;

    private String status;

    private Long auditorId;

    private String auditComment;

    private LocalDateTime submittedAt;

    private LocalDateTime auditedAt;
}
