package com.g01.club.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ClubVO {

    private Long id;
    private String name;
    private String category;
    private Long leaderUserId;
    private String leaderName;
    private Long advisorUserId;
    private String advisorName;
    private BigDecimal budgetTotal;
    private BigDecimal budgetUsed;
    /** 预算使用率（0-100，保留 2 位小数） */
    private BigDecimal budgetRate;
    private String description;
    private Integer status;
    private LocalDateTime createdAt;
    /** 该社团活动总数 */
    private Long activityCount;
}
