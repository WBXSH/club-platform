package com.g01.club.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.g01.club.common.BusinessException;
import com.g01.club.common.PageResult;
import com.g01.club.dto.SettlementAuditDTO;
import com.g01.club.dto.SettlementQueryDTO;
import com.g01.club.entity.Activity;
import com.g01.club.entity.Settlement;
import com.g01.club.enums.ActionEnum;
import com.g01.club.enums.ActivityStatus;
import com.g01.club.enums.ApprovalStep;
import com.g01.club.enums.SettlementStatus;
import com.g01.club.mapper.ActivityMapper;
import com.g01.club.mapper.ClubMapper;
import com.g01.club.mapper.SettlementMapper;
import com.g01.club.security.LoginUser;
import com.g01.club.security.UserContext;
import com.g01.club.service.OperationLogService;
import com.g01.club.service.SettlementService;
import com.g01.club.vo.SettlementVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;

@Service
@Slf4j
@RequiredArgsConstructor
public class SettlementServiceImpl implements SettlementService {

    private final SettlementMapper settlementMapper;
    private final ActivityMapper activityMapper;
    private final ClubMapper clubMapper;
    private final OperationLogService logService;

    @Override
    public PageResult<SettlementVO> page(SettlementQueryDTO query) {
        LoginUser user = UserContext.require();
        long pageNum = Math.max(query.getPageNum(), 1);
        long pageSize = Math.min(Math.max(query.getPageSize(), 1), 100);
        IPage<SettlementVO> page = settlementMapper.selectSettlementPage(new Page<>(pageNum, pageSize), query,
                user.getRole(), user.getId(), user.getClubId());
        page.getRecords().forEach(this::fillLabels);
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public SettlementVO detail(Long id) {
        Settlement settlement = settlementMapper.selectById(id);
        if (settlement == null) {
            throw BusinessException.notFound("结项单不存在");
        }
        Activity activity = activityMapper.selectById(settlement.getActivityId());
        if (activity == null) {
            throw BusinessException.notFound("关联活动不存在");
        }
        LoginUser user = UserContext.require();
        if (user.isReviewer()) {
            Long advisor = getClubAdvisor(activity.getClubId());
            boolean sameScope = user.getId().equals(advisor)
                    || (user.getClubId() != null && user.getClubId().equals(activity.getClubId()));
            if (!sameScope) {
                throw BusinessException.forbidden("无权查看该结项单");
            }
        } else if (!user.isAdmin() && !settlement.getApplicantId().equals(user.getId())) {
            throw BusinessException.forbidden("只能查看本人的结项单");
        }
        SettlementVO vo = settlementMapper.selectSettlementVoById(id);
        fillLabels(vo);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void audit(Long id, SettlementAuditDTO dto) {
        LoginUser user = UserContext.require();
        if (!user.isAdmin()) {
            throw BusinessException.forbidden("只有管理员可以进行结项审批");
        }
        Settlement settlement = settlementMapper.selectById(id);
        if (settlement == null) {
            throw BusinessException.notFound("结项单不存在");
        }
        if (settlement.getApplicantId().equals(user.getId())) {
            throw BusinessException.forbidden("任何人不得审批自己提交的单据");
        }
        Activity activity = activityMapper.selectById(settlement.getActivityId());
        if (activity == null) {
            throw BusinessException.notFound("关联活动不存在");
        }
        if (!ActivityStatus.PENDING_SETTLEMENT.name().equals(activity.getStatus())) {
            throw BusinessException.statusConflict("当前活动状态 "
                    + ActivityStatus.labelOf(activity.getStatus()) + " 不允许结项审批");
        }
        if (!SettlementStatus.PENDING.name().equals(settlement.getStatus())) {
            throw BusinessException.statusConflict("该结项单已处理，请勿重复审批");
        }
        ActionEnum action = parseAuditAction(dto.getAction());
        // 脏数据兜底：实际支出为 null 时，下面 compareTo 会直接 NPE
        if (settlement.getActualAmount() == null) {
            throw BusinessException.paramError("实际支出金额不能为空，请让申请人重新提交结项材料");
        }

        if (action == ActionEnum.APPROVE) {
            BigDecimal approved = activity.getApprovedAmount() == null ? BigDecimal.ZERO : activity.getApprovedAmount();
            if (settlement.getActualAmount().compareTo(approved) > 0) {
                throw BusinessException.paramError("实际支出 " + settlement.getActualAmount()
                        + " 不能超过批准金额 " + approved);
            }
            int rows = activityMapper.casUpdateStatus(activity.getId(), ActivityStatus.PENDING_SETTLEMENT.name(),
                    ActivityStatus.SETTLED.name(), activity.getVersion(), null, settlement.getActualAmount(), null, true);
            if (rows == 0) {
                throw BusinessException.concurrent("活动状态已被他人变更，请刷新后重试");
            }
            // 按实际金额回写预算：释放 批准金额 - 实际支出 的差额
            BigDecimal diff = approved.subtract(settlement.getActualAmount());
            if (diff.compareTo(BigDecimal.ZERO) > 0) {
                // decreaseBudgetUsed 的 SQL 带 budget_used >= amount 条件，影响行数为 0 说明预算已被并发改动，
                // 必须抛异常回滚，不能"静默不释放"，否则活动已 SETTLED 而预算仍被占用，账实不符
                int released = clubMapper.decreaseBudgetUsed(activity.getClubId(), diff);
                if (released == 0) {
                    throw BusinessException.statusConflict("社团预算已发生变动，本次结项释放差额失败，请刷新后重试");
                }
            }
            applyAudit(settlement, SettlementStatus.PASS.name(), dto.getComment());
            logService.logActivity(activity.getId(), ActivityStatus.PENDING_SETTLEMENT.name(),
                    ActivityStatus.SETTLED.name(), user.getId(), user.getRealName(), "结项审批通过");
            logService.logSettlement(settlement.getId(), SettlementStatus.PENDING.name(),
                    SettlementStatus.PASS.name(), user.getId(), user.getRealName(), "结项审批通过");
            logService.record(activity.getId(), ApprovalStep.SETTLE.name(), action.name(),
                    ActivityStatus.PENDING_SETTLEMENT.name(), ActivityStatus.SETTLED.name(), dto.getComment());
            log.info("结项通过 activityId={} settlementId={} actual={}", activity.getId(), id,
                    settlement.getActualAmount());
        } else {
            if (dto.getComment() == null || dto.getComment().isBlank()) {
                throw BusinessException.paramError("结项驳回必须填写驳回原因");
            }
            int rows = activityMapper.casUpdateStatus(activity.getId(), ActivityStatus.PENDING_SETTLEMENT.name(),
                    ActivityStatus.IN_PROGRESS.name(), activity.getVersion(), null, null,
                    activity.getApplicantId(), false);
            if (rows == 0) {
                throw BusinessException.concurrent("活动状态已被他人变更，请刷新后重试");
            }
            applyAudit(settlement, SettlementStatus.REJECT.name(), dto.getComment());
            logService.logActivity(activity.getId(), ActivityStatus.PENDING_SETTLEMENT.name(),
                    ActivityStatus.IN_PROGRESS.name(), user.getId(), user.getRealName(),
                    "结项驳回：" + dto.getComment());
            logService.logSettlement(settlement.getId(), SettlementStatus.PENDING.name(),
                    SettlementStatus.REJECT.name(), user.getId(), user.getRealName(), "结项驳回");
            logService.record(activity.getId(), ApprovalStep.SETTLE.name(), action.name(),
                    ActivityStatus.PENDING_SETTLEMENT.name(), ActivityStatus.IN_PROGRESS.name(), dto.getComment());
        }
    }

    /**
     * 结项审批动作：按 §3.3 使用 PASS / REJECT，同时兼容 APPROVE 写法
     */
    private ActionEnum parseAuditAction(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BusinessException.paramError("审批动作不能为空");
        }
        String value = raw.trim().toUpperCase();
        if ("PASS".equals(value) || "APPROVE".equals(value)) {
            return ActionEnum.APPROVE;
        }
        if ("REJECT".equals(value)) {
            return ActionEnum.REJECT;
        }
        throw BusinessException.paramError("action 支持 PASS / APPROVE 或 REJECT");
    }

    /**
     * 结项单状态更新：用 status 做 CAS（只允许 PENDING → PASS/REJECT）。
     * 影响行数为 0 说明已被并发处理（例如管理员双击、两个管理员同时审批），直接拒绝，避免覆盖审批意见。
     */
    private void applyAudit(Settlement settlement, String status, String comment) {
        int rows = settlementMapper.casAudit(settlement.getId(), status, UserContext.userId(),
                comment, LocalDateTime.now());
        if (rows == 0) {
            throw BusinessException.concurrent("该结项单已被其他管理员处理，请刷新后重试");
        }
        settlement.setStatus(status);
        settlement.setAuditorId(UserContext.userId());
        settlement.setAuditComment(comment);
        settlement.setAuditedAt(LocalDateTime.now());
    }

    private Long getClubAdvisor(Long clubId) {
        com.g01.club.entity.Club club = clubMapper.selectById(clubId);
        return club == null ? null : club.getAdvisorUserId();
    }

    private void fillLabels(SettlementVO vo) {
        if (vo == null) {
            return;
        }
        vo.setStatusLabel(SettlementStatus.labelOf(vo.getStatus()));
        if (vo.getAttachmentUrls() != null && !vo.getAttachmentUrls().isBlank()) {
            vo.setAttachments(Arrays.stream(vo.getAttachmentUrls().split(","))
                    .map(String::trim).filter(s -> !s.isEmpty()).toList());
        }
    }
}
