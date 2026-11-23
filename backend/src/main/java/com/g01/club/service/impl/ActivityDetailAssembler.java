package com.g01.club.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.g01.club.entity.ApprovalRecord;
import com.g01.club.entity.ActivityItem;
import com.g01.club.entity.StatusLog;
import com.g01.club.entity.SysUser;
import com.g01.club.enums.ActionEnum;
import com.g01.club.enums.ActivityStatus;
import com.g01.club.enums.ApprovalStep;
import com.g01.club.enums.SettlementStatus;
import com.g01.club.mapper.ActivityItemMapper;
import com.g01.club.mapper.ActivityMapper;
import com.g01.club.mapper.ApprovalRecordMapper;
import com.g01.club.mapper.SettlementMapper;
import com.g01.club.mapper.StatusLogMapper;
import com.g01.club.mapper.SysUserMapper;
import com.g01.club.security.LoginUser;
import com.g01.club.security.UserContext;
import com.g01.club.service.DictService;
import com.g01.club.vo.ActivityDetailVO;
import com.g01.club.vo.ActivityItemVO;
import com.g01.club.vo.ActivityVO;
import com.g01.club.vo.ApprovalRecordVO;
import com.g01.club.vo.DictVO;
import com.g01.club.vo.SettlementVO;
import com.g01.club.vo.StatusLogVO;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 活动详情装配：一次取回主单 + 明细 + 处理记录 + 状态日志 + 结项单，避免前端多次往返。
 */
@Component
public class ActivityDetailAssembler {

    private final ActivityMapper activityMapper;
    private final ActivityItemMapper itemMapper;
    private final ApprovalRecordMapper recordMapper;
    private final StatusLogMapper logMapper;
    private final SettlementMapper settlementMapper;
    private final SysUserMapper userMapper;
    private final DictService dictService;

    public ActivityDetailAssembler(ActivityMapper activityMapper, ActivityItemMapper itemMapper,
                                   ApprovalRecordMapper recordMapper, StatusLogMapper logMapper,
                                   SettlementMapper settlementMapper, SysUserMapper userMapper,
                                   DictService dictService) {
        this.activityMapper = activityMapper;
        this.itemMapper = itemMapper;
        this.recordMapper = recordMapper;
        this.logMapper = logMapper;
        this.settlementMapper = settlementMapper;
        this.userMapper = userMapper;
        this.dictService = dictService;
    }

    public ActivityDetailVO assemble(Long id) {
        ActivityVO vo = activityMapper.selectActivityVoById(id);
        if (vo == null) {
            return null;
        }
        vo.setStatusLabel(ActivityStatus.labelOf(vo.getStatus()));
        Map<String, String> categoryLabels = dictService.listByType("ACTIVITY_CATEGORY").stream()
                .collect(Collectors.toMap(DictVO::getDictCode, DictVO::getDictLabel, (a, b) -> a));
        vo.setCategoryLabel(categoryLabels.get(vo.getCategory()));

        ActivityDetailVO detail = new ActivityDetailVO();
        detail.setActivity(vo);
        detail.setItems(buildItems(id, categoryLabelMap()));
        detail.setRecords(buildRecords(id));
        detail.setLogs(buildLogs(id));
        detail.setSettlement(buildSettlement(id));
        detail.setActions(buildActions(vo));
        return detail;
    }

    private Map<String, String> categoryLabelMap() {
        Map<String, String> map = new HashMap<>();
        for (DictVO d : dictService.listByType("FUND_SUBJECT")) {
            map.put(d.getDictCode(), d.getDictLabel());
        }
        return map;
    }

    private List<ActivityItemVO> buildItems(Long activityId, Map<String, String> typeLabels) {
        List<ActivityItem> items = itemMapper.selectList(new LambdaQueryWrapper<ActivityItem>()
                .eq(ActivityItem::getActivityId, activityId).orderByAsc(ActivityItem::getId));
        List<ActivityItemVO> result = new ArrayList<>(items.size());
        for (ActivityItem item : items) {
            ActivityItemVO vo = new ActivityItemVO();
            vo.setId(item.getId());
            vo.setItemName(item.getItemName());
            vo.setItemType(item.getItemType());
            vo.setItemTypeLabel(typeLabels.get(item.getItemType()));
            vo.setAmount(item.getAmount());
            vo.setRemark(item.getRemark());
            result.add(vo);
        }
        return result;
    }

    private List<ApprovalRecordVO> buildRecords(Long activityId) {
        List<ApprovalRecord> records = recordMapper.selectList(new LambdaQueryWrapper<ApprovalRecord>()
                .eq(ApprovalRecord::getActivityId, activityId)
                .orderByAsc(ApprovalRecord::getCreatedAt).orderByAsc(ApprovalRecord::getId));
        Map<Long, String> names = userNameMap(records.stream().map(ApprovalRecord::getHandlerId).toList());
        List<ApprovalRecordVO> result = new ArrayList<>(records.size());
        for (ApprovalRecord r : records) {
            ApprovalRecordVO vo = new ApprovalRecordVO();
            vo.setId(r.getId());
            vo.setStep(r.getStep());
            vo.setStepLabel(ApprovalStep.labelOf(r.getStep()));
            vo.setHandlerId(r.getHandlerId());
            vo.setHandlerName(names.get(r.getHandlerId()));
            vo.setAction(r.getAction());
            ActionEnum action = ActionEnum.of(r.getAction());
            vo.setActionLabel(action == null ? r.getAction() : action.getLabel());
            vo.setFromStatus(r.getFromStatus());
            vo.setFromStatusLabel(ActivityStatus.labelOf(r.getFromStatus()));
            vo.setToStatus(r.getToStatus());
            vo.setToStatusLabel(ActivityStatus.labelOf(r.getToStatus()));
            vo.setComment(r.getComment());
            vo.setCreatedAt(r.getCreatedAt());
            result.add(vo);
        }
        return result;
    }

    private List<StatusLogVO> buildLogs(Long activityId) {
        List<StatusLog> logs = logMapper.selectList(new LambdaQueryWrapper<StatusLog>()
                .eq(StatusLog::getBizType, "ACTIVITY")
                .eq(StatusLog::getBizId, activityId)
                .orderByAsc(StatusLog::getCreatedAt).orderByAsc(StatusLog::getId));
        List<StatusLogVO> result = new ArrayList<>(logs.size());
        for (StatusLog l : logs) {
            StatusLogVO vo = new StatusLogVO();
            vo.setId(l.getId());
            vo.setBizType(l.getBizType());
            vo.setBizId(l.getBizId());
            vo.setFromStatus(l.getFromStatus());
            vo.setToStatus(l.getToStatus());
            vo.setOperatorName(l.getOperatorName());
            vo.setRemark(l.getRemark());
            vo.setCreatedAt(l.getCreatedAt());
            result.add(vo);
        }
        return result;
    }

    private SettlementVO buildSettlement(Long activityId) {
        SettlementVO vo = settlementMapper.selectByActivityId(activityId);
        if (vo == null) {
            return null;
        }
        vo.setStatusLabel(SettlementStatus.labelOf(vo.getStatus()));
        if (vo.getAttachmentUrls() != null && !vo.getAttachmentUrls().isBlank()) {
            vo.setAttachments(Arrays.stream(vo.getAttachmentUrls().split(","))
                    .map(String::trim).filter(s -> !s.isEmpty()).toList());
        }
        return vo;
    }

    /**
     * 按角色 + 状态推导可执行动作，仅供前端渲染按钮；后端每个接口仍会独立校验。
     */
    private List<String> buildActions(ActivityVO vo) {
        LoginUser user = UserContext.require();
        List<String> actions = new ArrayList<>();
        boolean owner = user.getId().equals(vo.getApplicantId());
        String status = vo.getStatus();

        if (user.isStudent() && owner) {
            switch (status) {
                case "DRAFT" -> actions.addAll(List.of("edit", "delete", "submit", "cancel"));
                case "REVIEW_REJECTED" -> actions.addAll(List.of("edit", "submit", "cancel"));
                case "FUND_REJECTED" -> actions.addAll(List.of("edit", "resubmit", "cancel"));
                case "APPROVED" -> actions.add("start");
                case "IN_PROGRESS" -> actions.add("finish");
                default -> {
                }
            }
        }
        boolean notSelf = !owner;
        if ((user.isAdmin() || user.isReviewer()) && notSelf) {
            if ("PENDING_REVIEW".equals(status)) {
                actions.add("review");
            }
            if (user.isAdmin() && "PENDING_FUND".equals(status)) {
                actions.add("fundApprove");
            }
            if (user.isAdmin() && "PENDING_SETTLEMENT".equals(status)) {
                actions.add("audit");
            }
        }
        if (user.isAdmin() && List.of("PENDING_REVIEW", "PENDING_FUND", "APPROVED", "IN_PROGRESS").contains(status)) {
            actions.add("cancel");
        }
        return actions;
    }

    private Map<Long, String> userNameMap(List<Long> ids) {
        List<Long> distinct = ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            return Map.of();
        }
        return userMapper.selectBatchIds(distinct).stream()
                .collect(Collectors.toMap(SysUser::getId, SysUser::getRealName, (a, b) -> a));
    }
}
