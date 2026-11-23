package com.g01.club.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.g01.club.common.BusinessException;
import com.g01.club.common.PageResult;
import com.g01.club.common.ResultCode;
import com.g01.club.dto.ActivityItemDTO;
import com.g01.club.dto.ActivityQueryDTO;
import com.g01.club.dto.ActivitySaveDTO;
import com.g01.club.dto.CancelDTO;
import com.g01.club.dto.FinishDTO;
import com.g01.club.dto.FundApproveDTO;
import com.g01.club.dto.ReviewDTO;
import com.g01.club.entity.Activity;
import com.g01.club.entity.ActivityItem;
import com.g01.club.entity.Settlement;
import com.g01.club.enums.ActionEnum;
import com.g01.club.enums.ActivityStatus;
import com.g01.club.enums.ApprovalStep;
import com.g01.club.enums.SettlementStatus;
import com.g01.club.mapper.ActivityItemMapper;
import com.g01.club.mapper.ActivityMapper;
import com.g01.club.mapper.ClubMapper;
import com.g01.club.mapper.SettlementMapper;
import com.g01.club.security.LoginUser;
import com.g01.club.security.UserContext;
import com.g01.club.service.ActivityService;
import com.g01.club.service.DictService;
import com.g01.club.service.FileService;
import com.g01.club.service.NoGeneratorService;
import com.g01.club.service.OperationLogService;
import com.g01.club.vo.ActivityDetailVO;
import com.g01.club.vo.ActivityVO;
import com.g01.club.vo.ApprovalRecordVO;
import com.g01.club.vo.DictVO;
import com.g01.club.vo.StatusLogVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Slf4j
@RequiredArgsConstructor
public class ActivityServiceImpl implements ActivityService {

    private final ActivityMapper activityMapper;
    private final ActivityItemMapper itemMapper;
    private final ClubMapper clubMapper;
    private final SettlementMapper settlementMapper;
    private final OperationLogService logService;
    private final NoGeneratorService noGenerator;
    private final ActivitySupport support;
    private final ActivityDetailAssembler assembler;
    private final DictService dictService;
    private final FileService fileService;

    private static final Pattern FILE_URL_PATTERN = Pattern.compile("/api/files/([a-f0-9]{32})");

    @Value("${g01.biz.apply-limit:5000}")
    private BigDecimal applyLimit;

    @Value("${g01.biz.start-ahead-hours:24}")
    private long startAheadHours;

    @Override
    public PageResult<ActivityVO> page(ActivityQueryDTO query) {
        LoginUser user = UserContext.require();
        long pageNum = Math.max(query.getPageNum(), 1);
        long pageSize = Math.min(Math.max(query.getPageSize(), 1), 100);
        IPage<ActivityVO> page = activityMapper.selectActivityPage(new Page<>(pageNum, pageSize), query,
                user.getRole(), user.getId(), user.getClubId());
        for (ActivityVO vo : page.getRecords()) {
            fillLabels(vo);
        }
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public ActivityDetailVO detail(Long id) {
        Activity activity = load(id);
        assertCanView(activity);
        ActivityDetailVO detail = assembler.assemble(id);
        if (detail == null) {
            throw BusinessException.notFound("活动不存在");
        }
        return detail;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ActivityVO create(ActivitySaveDTO dto) {
        LoginUser user = UserContext.require();
        if (!user.isStudent()) {
            throw BusinessException.forbidden("只有学生可以发起活动申请");
        }
        if (user.getClubId() == null) {
            throw BusinessException.paramError("当前账号未关联社团，无法发起申请");
        }
        validateTime(dto);
        validateItems(dto);

        Activity activity = new Activity();
        activity.setClubId(user.getClubId());
        activity.setApplicantId(user.getId());
        activity.setTitle(dto.getTitle());
        activity.setCategory(dto.getCategory());
        activity.setLocation(dto.getLocation());
        activity.setStartTime(dto.getStartTime());
        activity.setEndTime(dto.getEndTime());
        activity.setExpectedParticipants(dto.getExpectedParticipants());
        activity.setDescription(dto.getDescription());
        activity.setApplyAmount(dto.getApplyAmount());
        activity.setStatus(ActivityStatus.DRAFT.name());
        activity.setVersion(0);
        activity.setCreatedAt(LocalDateTime.now());
        activity.setUpdatedAt(LocalDateTime.now());

        insertWithNoRetry(activity);
        saveItems(activity.getId(), dto.getItems());
        logService.logActivity(activity.getId(), null, ActivityStatus.DRAFT.name(), user.getId(),
                user.getRealName(), "创建活动草稿");
        log.info("创建活动草稿 id={} no={} applicant={}", activity.getId(), activity.getActivityNo(), user.getId());
        return activityMapper.selectActivityVoById(activity.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ActivityVO update(Long id, ActivitySaveDTO dto) {
        Activity activity = load(id);
        assertOwner(activity);
        if (!isEditable(activity.getStatus())) {
            throw BusinessException.statusConflict("当前状态 " + ActivityStatus.labelOf(activity.getStatus())
                    + " 不允许编辑");
        }
        validateTime(dto);
        validateItems(dto);

        LambdaUpdateWrapper<Activity> wrapper = new LambdaUpdateWrapper<Activity>()
                .eq(Activity::getId, id)
                .eq(Activity::getVersion, activity.getVersion())
                .set(Activity::getTitle, dto.getTitle())
                .set(Activity::getCategory, dto.getCategory())
                .set(Activity::getLocation, dto.getLocation())
                .set(Activity::getStartTime, dto.getStartTime())
                .set(Activity::getEndTime, dto.getEndTime())
                .set(Activity::getExpectedParticipants, dto.getExpectedParticipants())
                .set(Activity::getDescription, dto.getDescription())
                .set(Activity::getApplyAmount, dto.getApplyAmount())
                .setSql("version = version + 1");
        int rows = activityMapper.update(null, wrapper);
        if (rows == 0) {
            throw BusinessException.concurrent("单据已被其他人修改，请刷新后重试");
        }
        itemMapper.deleteByActivityId(id);
        saveItems(id, dto.getItems());
        log.info("编辑活动 id={} status={} operator={}", id, activity.getStatus(), UserContext.userId());
        ActivityVO vo = activityMapper.selectActivityVoById(id);
        fillLabels(vo);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Activity activity = load(id);
        assertOwner(activity);
        if (!ActivityStatus.DRAFT.name().equals(activity.getStatus())) {
            throw BusinessException.statusConflict("只有草稿状态可以删除");
        }
        activityMapper.deleteById(id);
        log.info("删除活动草稿 id={} operator={}", id, UserContext.userId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submit(Long id) {
        Activity activity = load(id);
        assertOwner(activity);
        String from = activity.getStatus();
        String to;
        Long handler;
        if (ActivityStatus.DRAFT.name().equals(from)) {
            to = ActivityStatus.PENDING_REVIEW.name();
            handler = support.resolveReviewer(activity.getClubId());
        } else if (ActivityStatus.REVIEW_REJECTED.name().equals(from)) {
            to = ActivityStatus.PENDING_REVIEW.name();
            handler = support.resolveReviewer(activity.getClubId());
        } else if (ActivityStatus.FUND_REJECTED.name().equals(from)) {
            // 经费驳回后重提：金额必须已调整到可批范围，否则直接给出超额提示
            if (activity.getApplyAmount().compareTo(applyLimit) > 0) {
                throw new BusinessException(ResultCode.FUND_EXCEED,
                        "申请金额仍超出单次活动上限 " + applyLimit + " 元，请先调整金额");
            }
            support.validateBudget(activity, activity.getApplyAmount());
            to = ActivityStatus.PENDING_FUND.name();
            handler = support.resolveFundHandler();
        } else {
            throw statusConflict(activity, ActivityStatus.PENDING_REVIEW);
        }
        support.validateBeforeSubmit(activity);
        transition(activity, from, to, handler, false, null, null,
                ActivityStatus.FUND_REJECTED.name().equals(from) ? "调整金额后重新提交" : "提交申请");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void review(Long id, ReviewDTO dto) {
        Activity activity = load(id);
        LoginUser user = UserContext.require();
        if (!user.isAdmin() && !user.isReviewer()) {
            throw BusinessException.forbidden("无审核权限");
        }
        assertNotSelf(activity);
        if (user.isReviewer() && !support.canReviewClub(user.getId(), user.getClubId(), activity.getClubId())) {
            throw BusinessException.forbidden("只能审核所指导社团的活动");
        }
        if (!ActivityStatus.PENDING_REVIEW.name().equals(activity.getStatus())) {
            throw statusConflict(activity, ActivityStatus.PENDING_FUND);
        }
        ActionEnum action = parseAction(dto.getAction());
        String from = activity.getStatus();
        if (action == ActionEnum.APPROVE) {
            transition(activity, from, ActivityStatus.PENDING_FUND.name(), support.resolveFundHandler(), false,
                    null, null, "审核通过" + suffix(dto.getComment()));
            logService.record(id, ApprovalStep.REVIEW.name(), action.name(), from,
                    ActivityStatus.PENDING_FUND.name(), dto.getComment());
        } else {
            if (dto.getComment() == null || dto.getComment().isBlank()) {
                throw BusinessException.paramError("驳回时必须填写审核意见");
            }
            transition(activity, from, ActivityStatus.REVIEW_REJECTED.name(), activity.getApplicantId(), false,
                    null, null, "审核驳回：" + dto.getComment());
            logService.record(id, ApprovalStep.REVIEW.name(), action.name(), from,
                    ActivityStatus.REVIEW_REJECTED.name(), dto.getComment());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void fundApprove(Long id, FundApproveDTO dto) {
        Activity activity = load(id);
        LoginUser user = UserContext.require();
        if (!user.isAdmin()) {
            throw BusinessException.forbidden("只有管理员可以进行经费审批");
        }
        assertNotSelf(activity);
        if (!ActivityStatus.PENDING_FUND.name().equals(activity.getStatus())) {
            throw statusConflict(activity, ActivityStatus.APPROVED);
        }
        ActionEnum action = parseAction(dto.getAction());
        String from = activity.getStatus();
        if (action == ActionEnum.APPROVE) {
            BigDecimal approved = dto.getApprovedAmount();
            if (approved == null) {
                throw BusinessException.paramError("批准金额不能为空");
            }
            if (approved.compareTo(activity.getApplyAmount()) > 0) {
                throw BusinessException.paramError("批准金额不能超过申请金额 " + activity.getApplyAmount());
            }
            if (approved.compareTo(applyLimit) > 0) {
                throw new BusinessException(ResultCode.FUND_EXCEED,
                        "批准金额超出单次活动上限 " + applyLimit + " 元");
            }
            support.validateBudget(activity, approved);
            // 1) 先做状态条件更新（并发/重复提交在此被拦下）
            transition(activity, from, ActivityStatus.APPROVED.name(), null, true, approved, null,
                    "经费批准 " + approved + " 元" + suffix(dto.getComment()));
            // 2) 再原子占用预算；影响行数 0 表示余额不足 -> 抛异常，整个事务回滚（活动回到 PENDING_FUND）
            int rows = clubMapper.increaseBudgetUsed(activity.getClubId(), approved);
            if (rows == 0) {
                throw new BusinessException(ResultCode.FUND_EXCEED, "社团剩余预算不足，本次审批已回滚");
            }
            logService.record(id, ApprovalStep.FUND.name(), action.name(), from,
                    ActivityStatus.APPROVED.name(), dto.getComment());
            log.info("经费批准 activityId={} approved={} operator={}", id, approved, user.getId());
        } else {
            if (dto.getComment() == null || dto.getComment().isBlank()) {
                throw BusinessException.paramError("经费驳回必须填写驳回原因");
            }
            transition(activity, from, ActivityStatus.FUND_REJECTED.name(), activity.getApplicantId(), false,
                    null, null, "经费超额驳回：" + dto.getComment());
            logService.record(id, ApprovalStep.FUND.name(), action.name(), from,
                    ActivityStatus.FUND_REJECTED.name(), dto.getComment());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void start(Long id) {
        Activity activity = load(id);
        assertOwner(activity);
        if (!ActivityStatus.APPROVED.name().equals(activity.getStatus())) {
            throw statusConflict(activity, ActivityStatus.IN_PROGRESS);
        }
        LocalDateTime earliest = activity.getStartTime().minusHours(startAheadHours);
        if (LocalDateTime.now().isBefore(earliest)) {
            throw BusinessException.statusConflict("活动开始前 " + startAheadHours + " 小时内才能开始活动（最早 "
                    + earliest.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) + "）");
        }
        transition(activity, activity.getStatus(), ActivityStatus.IN_PROGRESS.name(), activity.getApplicantId(),
                false, null, null, "活动开始");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finish(Long id, FinishDTO dto) {
        Activity activity = load(id);
        assertOwner(activity);
        if (!ActivityStatus.IN_PROGRESS.name().equals(activity.getStatus())) {
            throw statusConflict(activity, ActivityStatus.PENDING_SETTLEMENT);
        }
        if (activity.getApprovedAmount() == null) {
            throw BusinessException.statusConflict("活动尚未获得经费批准，无法结项");
        }
        if (dto.getActualAmount().compareTo(activity.getApprovedAmount()) > 0) {
            throw BusinessException.paramError("实际支出 " + dto.getActualAmount() + " 不能超过批准金额 "
                    + activity.getApprovedAmount());
        }
        Settlement settlement;
        boolean resubmit = false;
        Settlement existing = settlementMapper.selectEntityByActivityId(id);
        // 结项被驳回后重提时，旧的 attachment_urls 会在事务里被覆盖；
        // 先记下来，提交成功后清理不再被引用的旧票据，避免 MinIO 留下孤儿对象。
        String oldAttachmentUrls = existing == null ? null : existing.getAttachmentUrls();
        if (existing != null) {
            if (!SettlementStatus.REJECT.name().equals(existing.getStatus())) {
                throw BusinessException.concurrent("该活动已存在结项单（"
                        + SettlementStatus.labelOf(existing.getStatus()) + "），请勿重复提交");
            }
            // 结项被驳回后重新提交：settlement.activity_id 是唯一索引，不能插新单，只能把旧单恢复为待审批
            int rows = settlementMapper.resetRejectedToPending(existing.getId(), dto.getActualAmount(),
                    dto.getInvoiceCount(), dto.getSummary(), dto.getAttachmentUrls(), LocalDateTime.now());
            if (rows == 0) {
                throw BusinessException.concurrent("结项单状态已变化，请刷新后重试");
            }
            settlement = existing;
            settlement.setActualAmount(dto.getActualAmount());
            settlement.setStatus(SettlementStatus.PENDING.name());
            resubmit = true;
            log.info("结项驳回后重新提交 activityId={} settlementId={}", id, existing.getId());
        } else {
            settlement = new Settlement();
            settlement.setSettlementNo(noGenerator.nextSettlementNo());
            settlement.setActivityId(id);
            settlement.setApplicantId(UserContext.userId());
            settlement.setActualAmount(dto.getActualAmount());
            settlement.setInvoiceCount(dto.getInvoiceCount());
            settlement.setSummary(dto.getSummary());
            settlement.setAttachmentUrls(dto.getAttachmentUrls());
            settlement.setStatus(SettlementStatus.PENDING.name());
            settlement.setSubmittedAt(LocalDateTime.now());
            try {
                settlementMapper.insert(settlement);
            } catch (DuplicateKeyException ex) {
                throw BusinessException.concurrent("该活动已存在结项单，请勿重复提交");
            }
        }
        transition(activity, activity.getStatus(), ActivityStatus.PENDING_SETTLEMENT.name(),
                support.resolveFundHandler(), false, null, null, "活动结束并提交结项");
        logService.logSettlement(settlement.getId(),
                resubmit ? SettlementStatus.REJECT.name() : null, SettlementStatus.PENDING.name(),
                UserContext.userId(), UserContext.require().getRealName(),
                resubmit ? "结项材料补充后重新提交" : "提交结项材料");
        log.info("提交结项 activityId={} settlementId={} resubmit={}", id, settlement.getId(), resubmit);
        if (resubmit) {
            cleanupReplacedAttachmentsAfterCommit(oldAttachmentUrls, dto.getAttachmentUrls());
        }
    }

    /** 结项重提提交成功后，删除被替换掉的旧票据对象；仍被引用的文件会自动跳过 */
    private void cleanupReplacedAttachmentsAfterCommit(String oldUrls, String newUrls) {
        Set<String> kept = parseFileUrls(newUrls);
        List<String> removed = parseFileUrls(oldUrls).stream().filter(url -> !kept.contains(url)).toList();
        if (removed.isEmpty()) {
            return;
        }
        Runnable task = () -> {
            for (String url : removed) {
                Matcher matcher = FILE_URL_PATTERN.matcher(url);
                if (!matcher.find()) {
                    continue;
                }
                String fileId = matcher.group(1);
                try {
                    boolean deleted = fileService.delete(fileId);
                    log.info("结项重提清理旧票据 id={} deleted={}", fileId, deleted);
                } catch (Exception ex) {
                    // 旧票据可能已被手工清理，不能影响已经提交成功的结项
                    log.warn("结项重提清理旧票据失败 id={}: {}", fileId, ex.getMessage());
                }
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    private Set<String> parseFileUrls(String urls) {
        Set<String> result = new HashSet<>();
        if (urls == null || urls.isBlank()) {
            return result;
        }
        for (String url : urls.split(",")) {
            String trimmed = url.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id, CancelDTO dto) {
        Activity activity = load(id);
        LoginUser user = UserContext.require();
        String from = activity.getStatus();
        boolean studentScope = List.of(ActivityStatus.DRAFT.name(), ActivityStatus.REVIEW_REJECTED.name(),
                ActivityStatus.FUND_REJECTED.name()).contains(from);
        boolean adminScope = List.of(ActivityStatus.PENDING_REVIEW.name(), ActivityStatus.PENDING_FUND.name(),
                ActivityStatus.APPROVED.name(), ActivityStatus.IN_PROGRESS.name()).contains(from);

        if (!adminScope && !studentScope) {
            throw statusConflict(activity, ActivityStatus.CANCELLED);
        }
        if (user.isAdmin()) {
            if (!adminScope) {
                throw BusinessException.statusConflict("管理员只能取消审核中及之后的未结项活动");
            }
            if (dto.getReason() == null || dto.getReason().isBlank()) {
                throw BusinessException.paramError("管理员取消活动必须填写原因");
            }
        } else {
            if (!studentScope) {
                throw BusinessException.forbidden("当前状态不允许学生取消，请联系管理员");
            }
            assertOwner(activity);
        }
        transition(activity, from, ActivityStatus.CANCELLED.name(), null, true, null, null,
                "取消活动" + suffix(dto.getReason()));
        // 已占用预算需释放（APPROVED / IN_PROGRESS 的批准金额已在经费审批时占用）
        if (adminScope && activity.getApprovedAmount() != null
                && (ActivityStatus.APPROVED.name().equals(from) || ActivityStatus.IN_PROGRESS.name().equals(from))) {
            int rows = clubMapper.decreaseBudgetUsed(activity.getClubId(), activity.getApprovedAmount());
            if (rows == 0) {
                // SQL 带 budget_used >= amount 条件：影响行数为 0 说明预算已被并发改动，必须回滚而不是静默跳过
                throw BusinessException.statusConflict("社团预算已发生变动，本次取消释放预算失败，请刷新后重试");
            }
        }
    }

    @Override
    public List<StatusLogVO> logs(Long id) {
        Activity activity = load(id);
        assertCanView(activity);
        return assembler.assemble(id).getLogs();
    }

    @Override
    public List<ApprovalRecordVO> records(Long id) {
        Activity activity = load(id);
        assertCanView(activity);
        return assembler.assemble(id).getRecords();
    }

    /**
     * 流式导出 CSV。
     *
     * <p>三个要点：
     * <ol>
     *   <li><b>先准备、后落笔</b>：字典标签与「第一页数据」都在写任何字节之前完成，
     *       这样数据库异常时响应尚未提交，仍可由全局异常处理器返回统一 JSON 错误。</li>
     *   <li><b>已落笔就不回 JSON</b>：一旦开始写响应，任何异常都只记日志并中断流。
     *       否则 Spring 会往已提交的响应里追加 JSON，客户端拿到"半 CSV 半 JSON"的坏文件。</li>
     *   <li><b>用 BufferedWriter 而不是 PrintWriter</b>：PrintWriter 会吞掉 IOException 只置错误位，
     *       客户端断开时无法感知；BufferedWriter 让 IO 异常正常抛出，能及时停止后续查库。</li>
     * </ol>
     *
     * <p>关于 close：这里只 flush 不 close。response 的输出流由 Servlet 容器负责关闭，
     * 自己 close 后 Spring 还会再 flushBuffer，容易抛 IllegalStateException / 二次关闭异常。
     */
    @Override
    public void exportCsv(ActivityQueryDTO query, OutputStream out) throws IOException {
        LoginUser user = UserContext.require();

        // ---------- 写之前的准备工作（失败仍可返回 JSON） ----------
        Map<String, String> categoryLabels = categoryLabelMap();
        query.setPageNum(1);
        query.setPageSize(EXPORT_PAGE_SIZE);
        IPage<ActivityVO> page = activityMapper.selectActivityPage(new Page<>(1, EXPORT_PAGE_SIZE), query,
                user.getRole(), user.getId(), user.getClubId());

        // ---------- 开始写响应（此后不能再返回 JSON） ----------
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
        writer.write('\uFEFF');
        writer.write(CSV_HEADER);
        writer.write("\r\n");
        writeCsvRows(writer, page.getRecords(), categoryLabels);
        writer.flush();

        long total = page.getTotal();
        long pageNum = 1;
        try {
            while (pageNum * EXPORT_PAGE_SIZE < total) {
                if (pageNum >= EXPORT_MAX_PAGES) {
                    log.warn("导出达到单次上限 {} 页（{} 行），已截断 total={}",
                            EXPORT_MAX_PAGES, EXPORT_MAX_PAGES * EXPORT_PAGE_SIZE, total);
                    break;
                }
                pageNum++;
                query.setPageNum(pageNum);
                page = activityMapper.selectActivityPage(new Page<>(pageNum, EXPORT_PAGE_SIZE), query,
                        user.getRole(), user.getId(), user.getClubId());
                if (page.getRecords().isEmpty()) {
                    break;
                }
                writeCsvRows(writer, page.getRecords(), categoryLabels);
                // 每页 flush 一次，客户端边下边收，服务端内存不随总量增长
                writer.flush();
            }
        } catch (IOException ex) {
            // 客户端断开 / 网络异常：无法补救，记录后中断
            log.warn("导出中断（IO），已写入 {} 页：{}", pageNum, ex.getMessage());
            throw ex;
        } catch (RuntimeException ex) {
            // 响应已提交，绝不能再让全局异常处理器追加 JSON
            log.error("导出中断（DB/业务异常），已写入 {} 页，客户端将收到不完整文件", pageNum, ex);
            throw new IOException("导出中断，已写入 " + pageNum + " 页", ex);
        }
        writer.flush();
    }

    private void writeCsvRows(BufferedWriter writer, List<ActivityVO> rows,
                              Map<String, String> categoryLabels) throws IOException {
        for (ActivityVO vo : rows) {
            writer.write(csv(vo.getActivityNo()));
            writer.write(',');
            writer.write(csv(vo.getTitle()));
            writer.write(',');
            writer.write(csv(vo.getClubName()));
            writer.write(',');
            writer.write(csv(vo.getApplicantName()));
            writer.write(',');
            writer.write(csv(categoryLabels.getOrDefault(vo.getCategory(), vo.getCategory())));
            writer.write(',');
            writer.write(csv(vo.getLocation()));
            writer.write(',');
            writer.write(vo.getStartTime() == null ? "" : vo.getStartTime().format(DATE_TIME));
            writer.write(',');
            writer.write(vo.getEndTime() == null ? "" : vo.getEndTime().format(DATE_TIME));
            writer.write(',');
            writer.write(vo.getApplyAmount() == null ? "" : vo.getApplyAmount().toPlainString());
            writer.write(',');
            writer.write(vo.getApprovedAmount() == null ? "" : vo.getApprovedAmount().toPlainString());
            writer.write(',');
            writer.write(vo.getActualAmount() == null ? "" : vo.getActualAmount().toPlainString());
            writer.write(',');
            writer.write(csv(ActivityStatus.labelOf(vo.getStatus())));
            writer.write(',');
            writer.write(vo.getCreatedAt() == null ? "" : vo.getCreatedAt().format(DATE_TIME));
            writer.write("\r\n");
        }
    }

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int EXPORT_PAGE_SIZE = 100;
    /** 单次导出上限 500 页 × 100 = 5 万行，超出截断并告警，避免一次请求打爆 DB */
    private static final int EXPORT_MAX_PAGES = 500;
    private static final String CSV_HEADER =
            "业务单号,活动名称,社团,申请人,类别,地点,开始时间,结束时间,申请金额,批准金额,实际支出,状态,创建时间";

    // ------------------------------------------------------------------ helpers

    private Activity load(Long id) {
        Activity activity = activityMapper.selectById(id);
        if (activity == null) {
            throw BusinessException.notFound("活动不存在或已删除");
        }
        return activity;
    }

    private void assertOwner(Activity activity) {
        if (!activity.getApplicantId().equals(UserContext.userId())) {
            throw BusinessException.forbidden("只能操作本人创建的活动");
        }
    }

    private void assertCanView(Activity activity) {
        LoginUser user = UserContext.require();
        if (user.isAdmin()) {
            return;
        }
        if (user.isReviewer()) {
            if (!support.canReviewClub(user.getId(), user.getClubId(), activity.getClubId())) {
                throw BusinessException.forbidden("无权查看该社团的活动");
            }
            return;
        }
        if (!activity.getApplicantId().equals(user.getId())) {
            throw BusinessException.forbidden("只能查看本人创建的活动");
        }
    }

    private void assertNotSelf(Activity activity) {
        if (activity.getApplicantId().equals(UserContext.userId())) {
            throw BusinessException.forbidden("任何人不得审批自己提交的单据");
        }
    }

    private boolean isEditable(String status) {
        return ActivityStatus.DRAFT.name().equals(status)
                || ActivityStatus.REVIEW_REJECTED.name().equals(status)
                || ActivityStatus.FUND_REJECTED.name().equals(status);
    }

    private BusinessException statusConflict(Activity activity, ActivityStatus to) {
        return BusinessException.statusConflict("当前状态 " + ActivityStatus.labelOf(activity.getStatus())
                + " 不允许流转到 " + to.getLabel());
    }

    private ActionEnum parseAction(String action) {
        ActionEnum parsed = ActionEnum.of(action);
        if (parsed == null) {
            throw BusinessException.paramError("action 只能是 APPROVE 或 REJECT");
        }
        return parsed;
    }

    /**
     * 状态流转唯一入口：条件更新 + 版本号校验 + 写状态日志。
     */
    private void transition(Activity activity, String from, String to, Long handlerId, boolean clearHandler,
                            BigDecimal approvedAmount, BigDecimal actualAmount, String remark) {
        LoginUser user = UserContext.require();
        int rows = activityMapper.casUpdateStatus(activity.getId(), from, to, activity.getVersion(),
                approvedAmount, actualAmount, handlerId, clearHandler);
        if (rows == 0) {
            throw BusinessException.concurrent("操作冲突，请刷新后重试");
        }
        logService.logActivity(activity.getId(), from, to, user.getId(), user.getRealName(), remark);
        log.info("状态流转 activityId={} {}->{} operator={}", activity.getId(), from, to, user.getId());
    }

    private void validateTime(ActivitySaveDTO dto) {
        if (dto.getStartTime() == null || dto.getEndTime() == null) {
            throw BusinessException.paramError("活动开始/结束时间不能为空");
        }
        if (!dto.getEndTime().isAfter(dto.getStartTime())) {
            throw BusinessException.paramError("结束时间必须晚于开始时间");
        }
    }

    private void validateItems(ActivitySaveDTO dto) {
        if (dto.getItems() == null || dto.getItems().isEmpty()) {
            throw BusinessException.paramError("至少填写 1 条经费明细");
        }
        BigDecimal sum = dto.getItems().stream().map(ActivityItemDTO::getAmount)
                .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(dto.getApplyAmount()) != 0) {
            throw BusinessException.paramError("经费明细合计 " + sum + " 与申请金额 " + dto.getApplyAmount() + " 不一致");
        }
    }

    private void saveItems(Long activityId, List<ActivityItemDTO> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        List<ActivityItem> entities = new ArrayList<>(items.size());
        for (ActivityItemDTO dto : items) {
            ActivityItem item = new ActivityItem();
            item.setActivityId(activityId);
            item.setItemName(dto.getItemName());
            item.setItemType(dto.getItemType());
            item.setAmount(dto.getAmount());
            item.setRemark(dto.getRemark());
            entities.add(item);
        }
        // 批量插入：一条 SQL 写完，避免逐条往返
        itemMapper.insertBatch(entities);
    }

    private void insertWithNoRetry(Activity activity) {
        for (int i = 0; i < 3; i++) {
            activity.setActivityNo(noGenerator.nextActivityNo());
            try {
                activityMapper.insert(activity);
                return;
            } catch (DuplicateKeyException ex) {
                log.warn("活动单号冲突，重试第 {} 次: {}", i + 1, activity.getActivityNo());
            }
        }
        throw BusinessException.concurrent("单号生成冲突，请稍后重试");
    }

    private void fillLabels(ActivityVO vo) {
        if (vo == null) {
            return;
        }
        vo.setStatusLabel(ActivityStatus.labelOf(vo.getStatus()));
        vo.setCategoryLabel(categoryLabelMap().getOrDefault(vo.getCategory(), vo.getCategory()));
    }

    private Map<String, String> categoryLabelMap() {
        Map<String, String> map = new HashMap<>();
        for (DictVO d : dictService.listByType("ACTIVITY_CATEGORY")) {
            map.put(d.getDictCode(), d.getDictLabel());
        }
        return map;
    }

    private String suffix(String text) {
        return text == null || text.isBlank() ? "" : "：" + text;
    }

    private String csv(String value) {
        if (value == null) {
            return "";
        }
        String escaped = value.replace("\"", "\"\"");
        return escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")
                ? "\"" + escaped + "\"" : escaped;
    }
}
