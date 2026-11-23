package com.g01.club.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ApprovalRecordVO {

    private Long id;
    private String step;
    private String stepLabel;
    private Long handlerId;
    private String handlerName;
    private String action;
    private String actionLabel;
    private String fromStatus;
    private String fromStatusLabel;
    private String toStatus;
    private String toStatusLabel;
    private String comment;
    private LocalDateTime createdAt;
}
