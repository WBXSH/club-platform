package com.g01.club.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("activity")
public class Activity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String activityNo;

    private Long clubId;

    private Long applicantId;

    private String title;

    private String category;

    private String location;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private Integer expectedParticipants;

    private String description;

    private BigDecimal applyAmount;

    private BigDecimal approvedAmount;

    private BigDecimal actualAmount;

    private String status;

    private Long currentHandlerId;

    /** 乐观锁版本号：所有状态流转都按 version 做条件更新 */
    private Integer version;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
