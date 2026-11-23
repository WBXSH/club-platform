package com.g01.club.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.g01.club.dto.StatScopeDTO;
import com.g01.club.dto.StatisticsQueryDTO;
import com.g01.club.entity.Activity;
import com.g01.club.entity.Club;
import com.g01.club.enums.ActivityStatus;
import com.g01.club.mapper.ActivityMapper;
import com.g01.club.mapper.ClubMapper;
import com.g01.club.mapper.StatisticsMapper;
import com.g01.club.security.LoginUser;
import com.g01.club.security.UserContext;
import com.g01.club.service.StatisticsService;
import com.g01.club.vo.FundByClubVO;
import com.g01.club.vo.StatisticsOverviewVO;
import com.g01.club.vo.StatusDistributionVO;
import com.g01.club.vo.TrendVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class StatisticsServiceImpl implements StatisticsService {

    private final StatisticsMapper statisticsMapper;
    private final ActivityMapper activityMapper;
    private final ClubMapper clubMapper;

    @Override
    public StatisticsOverviewVO overview(StatisticsQueryDTO query) {
        StatScopeDTO scope = buildScope(query);
        StatisticsOverviewVO vo = new StatisticsOverviewVO();

        Map<String, Object> agg = statisticsMapper.selectActivityAgg(scope);
        long activityTotal = asLong(agg, "activityTotal");
        long settledCount = asLong(agg, "settledCount");
        BigDecimal totalActual = asDecimal(agg, "totalActual");
        BigDecimal occupied = asDecimal(agg, "budgetOccupied");

        BigDecimal totalBudget = statisticsMapper.selectTotalBudget(scope);
        Map<String, Object> approve = statisticsMapper.selectApproveStat(scope);
        long reviewed = asLong(approve, "reviewedCount");
        long approved = asLong(approve, "approvedCount");
        BigDecimal avgHours = statisticsMapper.selectAvgApprovalHours(scope);

        vo.setActivityTotal(activityTotal);
        vo.setSettledCount(settledCount);
        vo.setTotalBudget(totalBudget);
        vo.setTotalActual(totalActual);
        vo.setBudgetOccupied(occupied);
        vo.setFundUsageRate(percent(totalActual, totalBudget));
        vo.setBudgetOccupiedRate(percent(occupied, totalBudget));
        vo.setApproveRate(reviewed == 0 ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(approved).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(reviewed), 2, RoundingMode.HALF_UP));
        vo.setAvgApprovalHours(avgHours == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : avgHours);
        vo.setStatusDistribution(statusDistribution(query));
        vo.setPendingCount(pendingCount());
        return vo;
    }

    @Override
    public List<FundByClubVO> fundByClub(StatisticsQueryDTO query) {
        StatScopeDTO scope = buildScope(query);
        List<FundByClubVO> list = statisticsMapper.selectFundByClub(scope);
        for (FundByClubVO vo : list) {
            vo.setUsageRate(percent(vo.getActualAmount(), vo.getBudgetTotal()));
            vo.setOccupiedRate(percent(vo.getBudgetUsed(), vo.getBudgetTotal()));
        }
        return list;
    }

    @Override
    public List<TrendVO> trend(StatisticsQueryDTO query) {
        StatScopeDTO scope = buildScope(query);
        YearMonth end = YearMonth.now();
        YearMonth start = end.minusMonths(5);
        scope.setSince(start.atDay(1).toString());
        // 近 6 个月固定 6 个点，无数据的月份补 0
        List<TrendVO> raw = statisticsMapper.selectTrend(scope);
        Map<String, TrendVO> byMonth = new LinkedHashMap<>();
        for (int i = 0; i < 6; i++) {
            String month = start.plusMonths(i).toString();
            TrendVO vo = new TrendVO();
            vo.setMonth(month);
            vo.setActivityCount(0L);
            vo.setActualAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            byMonth.put(month, vo);
        }
        for (TrendVO vo : raw) {
            TrendVO target = byMonth.get(vo.getMonth());
            if (target != null) {
                target.setActivityCount(vo.getActivityCount());
                target.setActualAmount(vo.getActualAmount() == null
                        ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : vo.getActualAmount());
            }
        }
        return new ArrayList<>(byMonth.values());
    }

    @Override
    public List<StatusDistributionVO> statusDistribution(StatisticsQueryDTO query) {
        StatScopeDTO scope = buildScope(query);
        List<StatusDistributionVO> raw = statisticsMapper.selectStatusDistribution(scope);
        Map<String, Long> counts = new LinkedHashMap<>();
        for (StatusDistributionVO vo : raw) {
            counts.put(vo.getStatus(), vo.getCount());
        }
        List<StatusDistributionVO> result = new ArrayList<>();
        for (ActivityStatus status : ActivityStatus.values()) {
            result.add(new StatusDistributionVO(status.name(), status.getLabel(),
                    counts.getOrDefault(status.name(), 0L)));
        }
        return result;
    }

    /**
     * 待我处理：审核员=待审核；管理员=待经费审批+待结项；学生=草稿+被驳回
     */
    private long pendingCount() {
        LoginUser user = UserContext.require();
        if (user.isReviewer()) {
            List<Long> clubIds = advisedClubIds(user.getId());
            if (clubIds.isEmpty()) {
                return 0L;
            }
            return activityMapper.selectCount(new LambdaQueryWrapper<Activity>()
                    .eq(Activity::getStatus, ActivityStatus.PENDING_REVIEW.name())
                    .in(Activity::getClubId, clubIds));
        }
        if (user.isAdmin()) {
            return activityMapper.selectCount(new LambdaQueryWrapper<Activity>()
                    .in(Activity::getStatus, ActivityStatus.PENDING_FUND.name(),
                            ActivityStatus.PENDING_SETTLEMENT.name()));
        }
        return activityMapper.selectCount(new LambdaQueryWrapper<Activity>()
                .eq(Activity::getApplicantId, user.getId())
                .in(Activity::getStatus, ActivityStatus.DRAFT.name(),
                        ActivityStatus.REVIEW_REJECTED.name(), ActivityStatus.FUND_REJECTED.name()));
    }

    private List<Long> advisedClubIds(Long userId) {
        List<Club> clubs = clubMapper.selectList(new LambdaQueryWrapper<Club>()
                .eq(Club::getAdvisorUserId, userId));
        List<Long> ids = new ArrayList<>();
        for (Club club : clubs) {
            ids.add(club.getId());
        }
        LoginUser user = UserContext.require();
        if (user.getClubId() != null && !ids.contains(user.getClubId())) {
            ids.add(user.getClubId());
        }
        return ids;
    }

    private StatScopeDTO buildScope(StatisticsQueryDTO query) {
        LoginUser user = UserContext.require();
        StatScopeDTO scope = new StatScopeDTO();
        scope.setRole(user.getRole());
        scope.setUserId(user.getId());
        scope.setUserClubId(user.getClubId());
        scope.setClubId(user.isAdmin() ? query.getClubId() : (user.isStudent() ? user.getClubId() : null));
        String[] range = resolveRange(query);
        scope.setStartDate(range[0]);
        scope.setEndDate(range[1]);
        return scope;
    }

    /**
     * 时间范围：month/quarter/year/custom。
     * 预设范围只限定起点（本月/本季/本年至今），避免把"开始时间在未来"的已排期活动排除掉；
     * 自定义范围按前端传入的起止日期精确过滤。
     */
    private String[] resolveRange(StatisticsQueryDTO query) {
        String range = query.getRange() == null ? "year" : query.getRange();
        if ("custom".equalsIgnoreCase(range)) {
            return new String[]{query.getStartDate(), query.getEndDate()};
        }
        LocalDate today = LocalDate.now();
        LocalDate start;
        switch (range.toLowerCase()) {
            case "month" -> start = today.withDayOfMonth(1);
            case "quarter" -> start = today.minusMonths((today.getMonthValue() - 1) % 3).withDayOfMonth(1);
            default -> start = today.withDayOfYear(1);
        }
        return new String[]{start.toString(), null};
    }

    private BigDecimal percent(BigDecimal numerator, BigDecimal denominator) {
        if (numerator == null || denominator == null || denominator.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return numerator.multiply(BigDecimal.valueOf(100)).divide(denominator, 2, RoundingMode.HALF_UP);
    }

    private long asLong(Map<String, Object> map, String key) {
        if (map == null) {
            return 0L;
        }
        Object value = map.get(key);
        return value instanceof Number n ? n.longValue() : 0L;
    }

    private BigDecimal asDecimal(Map<String, Object> map, String key) {
        if (map == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        Object value = map.get(key);
        if (value instanceof BigDecimal d) {
            return d;
        }
        if (value instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue()).setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }
}
