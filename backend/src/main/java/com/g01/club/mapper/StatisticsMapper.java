package com.g01.club.mapper;

import com.g01.club.dto.StatScopeDTO;
import com.g01.club.vo.FundByClubVO;
import com.g01.club.vo.StatusDistributionVO;
import com.g01.club.vo.TrendVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Mapper
public interface StatisticsMapper {

    /** 活动维度聚合：总数、已结项数、实际支出、在途占用 */
    Map<String, Object> selectActivityAgg(@Param("s") StatScopeDTO scope);

    /** 预算总额：口径为范围内社团 budget_total 之和 */
    BigDecimal selectTotalBudget(@Param("s") StatScopeDTO scope);

    /** 审核通过率：已审核数 / 通过数 */
    Map<String, Object> selectApproveStat(@Param("s") StatScopeDTO scope);

    /** 平均审批时长（小时），按 REVIEW 步骤：提交时间取 status_log 首次进入 PENDING_REVIEW 的时间 */
    BigDecimal selectAvgApprovalHours(@Param("s") StatScopeDTO scope);

    /** 各社团经费与使用率 */
    List<FundByClubVO> selectFundByClub(@Param("s") StatScopeDTO scope);

    /** 月度趋势 */
    List<TrendVO> selectTrend(@Param("s") StatScopeDTO scope);

    /** 状态分布 */
    List<StatusDistributionVO> selectStatusDistribution(@Param("s") StatScopeDTO scope);
}
