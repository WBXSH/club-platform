package com.g01.club.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class StatisticsOverviewVO {

    /** 活动总数 */
    private Long activityTotal;
    /** 已结项数 */
    private Long settledCount;
    /** 预算总额（口径：范围内社团 budget_total 之和） */
    private BigDecimal totalBudget;
    /** 实际支出合计（口径：SETTLED 活动的 actual_amount） */
    private BigDecimal totalActual;
    /** 在途占用（APPROVED ~ PENDING_SETTLEMENT 的 approved_amount） */
    private BigDecimal budgetOccupied;
    /** 经费使用率（%）= 实际支出 / 预算总额 */
    private BigDecimal fundUsageRate;
    /** 预算占用率（%）= 在途占用 / 预算总额 */
    private BigDecimal budgetOccupiedRate;
    /** 申请通过率（%）= 审核通过数 / 已审核数 */
    private BigDecimal approveRate;
    /** 平均审批时长（小时） */
    private BigDecimal avgApprovalHours;
    /** 待我处理数量 */
    private Long pendingCount;
    /** 各状态分布（供环形/柱状图复用） */
    private java.util.List<StatusDistributionVO> statusDistribution;
}
