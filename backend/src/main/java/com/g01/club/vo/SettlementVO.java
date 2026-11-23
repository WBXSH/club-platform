package com.g01.club.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class SettlementVO {

    private Long id;
    private String settlementNo;
    private Long activityId;
    private String activityNo;
    private String activityTitle;
    private Long clubId;
    private String clubName;
    private Long applicantId;
    private String applicantName;
    private BigDecimal actualAmount;
    private BigDecimal approvedAmount;
    private Integer invoiceCount;
    private String summary;
    private String attachmentUrls;
    /** 附件列表（attachmentUrls 按逗号拆分） */
    private List<String> attachments;
    private String status;
    private String statusLabel;
    private Long auditorId;
    private String auditorName;
    private String auditComment;
    private LocalDateTime submittedAt;
    private LocalDateTime auditedAt;
}
