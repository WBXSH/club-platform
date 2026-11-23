package com.g01.club.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class StatusLogVO {

    private Long id;
    private String bizType;
    private Long bizId;
    private String fromStatus;
    private String toStatus;
    private String operatorName;
    private String remark;
    private LocalDateTime createdAt;
}
