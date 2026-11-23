package com.g01.club.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ActivityVO {

    private Long id;
    private String activityNo;
    private String title;
    private String category;
    private String categoryLabel;
    private Long clubId;
    private String clubName;
    private Long applicantId;
    private String applicantName;
    private String location;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer expectedParticipants;
    private BigDecimal applyAmount;
    private BigDecimal approvedAmount;
    private BigDecimal actualAmount;
    private String status;
    private String statusLabel;
    private Long currentHandlerId;
    private String currentHandlerName;
    private Integer version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
