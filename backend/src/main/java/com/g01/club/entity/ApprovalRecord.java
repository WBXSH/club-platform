package com.g01.club.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("approval_record")
public class ApprovalRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long activityId;

    private String step;

    private Long handlerId;

    private String action;

    private String fromStatus;

    private String toStatus;

    private String comment;

    private LocalDateTime createdAt;
}
