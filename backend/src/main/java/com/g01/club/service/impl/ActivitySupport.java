package com.g01.club.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.g01.club.common.BusinessException;
import com.g01.club.entity.Activity;
import com.g01.club.entity.ActivityItem;
import com.g01.club.entity.Club;
import com.g01.club.entity.SysUser;
import com.g01.club.enums.RoleEnum;
import com.g01.club.mapper.ActivityItemMapper;
import com.g01.club.mapper.ClubMapper;
import com.g01.club.mapper.SysUserMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * 活动流程的通用支撑逻辑：提交前校验、待办人解析、数据范围校验。
 * 抽出来是为了让 ActivityServiceImpl 只保留状态机主干。
 */
@Component
public class ActivitySupport {

    private final ClubMapper clubMapper;
    private final SysUserMapper userMapper;
    private final ActivityItemMapper itemMapper;

    public ActivitySupport(ClubMapper clubMapper, SysUserMapper userMapper, ActivityItemMapper itemMapper) {
        this.clubMapper = clubMapper;
        this.userMapper = userMapper;
        this.itemMapper = itemMapper;
    }

    public void validateBeforeSubmit(Activity activity) {
        requireText(activity.getTitle(), "活动名称不能为空");
        requireText(activity.getCategory(), "活动类别不能为空");
        requireText(activity.getLocation(), "活动地点不能为空");
        if (activity.getStartTime() == null || activity.getEndTime() == null) {
            throw BusinessException.paramError("活动时间不能为空");
        }
        if (!activity.getEndTime().isAfter(activity.getStartTime())) {
            throw BusinessException.paramError("结束时间必须晚于开始时间");
        }
        if (activity.getApplyAmount() == null || activity.getApplyAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw BusinessException.paramError("申请金额必须大于 0");
        }
        List<ActivityItem> items = itemMapper.selectList(new LambdaQueryWrapper<ActivityItem>()
                .eq(ActivityItem::getActivityId, activity.getId()));
        if (items.isEmpty()) {
            throw BusinessException.paramError("至少需要 1 条经费明细");
        }
        BigDecimal sum = items.stream().map(ActivityItem::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(activity.getApplyAmount()) != 0) {
            throw BusinessException.paramError("经费明细合计 " + sum + " 与申请金额 " + activity.getApplyAmount() + " 不一致");
        }
    }

    public void validateBudget(Activity activity, BigDecimal amount) {
        Club club = clubMapper.selectById(activity.getClubId());
        if (club == null) {
            throw BusinessException.notFound("所属社团不存在");
        }
        BigDecimal remaining = club.getBudgetTotal().subtract(club.getBudgetUsed());
        if (amount.compareTo(remaining) > 0) {
            throw new BusinessException(com.g01.club.common.ResultCode.FUND_EXCEED,
                    "申请金额 " + amount + " 超出社团剩余预算 " + remaining);
        }
    }

    /**
     * 审核人：社团指导老师；未配置时退化为第一个启用的审核员
     */
    public Long resolveReviewer(Long clubId) {
        Club club = clubMapper.selectById(clubId);
        if (club != null && club.getAdvisorUserId() != null) {
            return club.getAdvisorUserId();
        }
        return firstUserIdByRole(RoleEnum.REVIEWER);
    }

    /**
     * 经费审批人：第一个启用的管理员
     */
    public Long resolveFundHandler() {
        return firstUserIdByRole(RoleEnum.ADMIN);
    }

    /**
     * 审核员数据范围：所指导社团 或 本人所属社团
     */
    public boolean canReviewClub(Long reviewerId, Long userClubId, Long activityClubId) {
        Club club = clubMapper.selectById(activityClubId);
        if (club != null && reviewerId.equals(club.getAdvisorUserId())) {
            return true;
        }
        return userClubId != null && userClubId.equals(activityClubId);
    }

    private Long firstUserIdByRole(RoleEnum role) {
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getRole, role.name())
                .eq(SysUser::getStatus, 1)
                .orderByAsc(SysUser::getId)
                .last("LIMIT 1"));
        return users.isEmpty() ? null : users.get(0).getId();
    }

    private void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw BusinessException.paramError(message);
        }
    }
}
