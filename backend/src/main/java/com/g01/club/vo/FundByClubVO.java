package com.g01.club.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class FundByClubVO {

    private Long clubId;
    private String clubName;
    private BigDecimal budgetTotal;
    private BigDecimal budgetUsed;
    /** 已结项实际支出 */
    private BigDecimal actualAmount;
    /** 经费使用率（%）= actualAmount / budgetTotal */
    private BigDecimal usageRate;
    /** 预算占用率（%）= budgetUsed / budgetTotal */
    private BigDecimal occupiedRate;
    private Long settledCount;
    private Long activityCount;
}
