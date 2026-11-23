package com.g01.club.controller;

import com.g01.club.common.PageResult;
import com.g01.club.common.Result;
import com.g01.club.dto.ActivityQueryDTO;
import com.g01.club.dto.ActivitySaveDTO;
import com.g01.club.dto.CancelDTO;
import com.g01.club.dto.FinishDTO;
import com.g01.club.dto.FundApproveDTO;
import com.g01.club.dto.ReviewDTO;
import com.g01.club.security.RequireRole;
import com.g01.club.service.ActivityService;
import com.g01.club.vo.ActivityDetailVO;
import com.g01.club.vo.ActivityVO;
import com.g01.club.vo.ApprovalRecordVO;
import com.g01.club.vo.StatusLogVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "05-活动单据（核心）")
@RestController
@RequestMapping("/api/activities")
@RequiredArgsConstructor
public class ActivityController {

    private final ActivityService activityService;

    @Operation(summary = "活动多条件分页", description = "关键字/状态/社团/类别/时间区间/只看我的，按角色限定数据范围")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping
    public Result<PageResult<ActivityVO>> page(@ModelAttribute ActivityQueryDTO query) {
        return Result.ok(activityService.page(query));
    }

    @Operation(summary = "导出 CSV（管理员）", description = "流式输出：边查库边写响应，大结果集不会占用大量堆内存")
    @RequireRole({"ADMIN"})
    @GetMapping("/export")
    public ResponseEntity<StreamingResponseBody> export(@ModelAttribute ActivityQueryDTO query) {
        // 登录态由 WebMvcConfig 里 TTL 包装的异步执行器自动传递到异步线程，
        // 不需要手动 set/clear UserContext（拦截器已在当前线程完成鉴权）
        StreamingResponseBody body = outputStream -> activityService.exportCsv(query, outputStream);
        String filename = URLEncoder.encode("活动单据导出.csv", StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(body);
    }

    @Operation(summary = "活动详情（多表关联 VO）")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping("/{id}")
    public Result<ActivityDetailVO> detail(@PathVariable Long id) {
        return Result.ok(activityService.detail(id));
    }

    @Operation(summary = "新增活动草稿（学生）")
    @RequireRole({"STUDENT"})
    @PostMapping
    public Result<ActivityVO> create(@Valid @RequestBody ActivitySaveDTO dto) {
        return Result.ok(activityService.create(dto), "草稿已保存");
    }

    @Operation(summary = "编辑活动（学生本人，仅草稿/被驳回）")
    @RequireRole({"STUDENT"})
    @PutMapping("/{id}")
    public Result<ActivityVO> update(@PathVariable Long id, @Valid @RequestBody ActivitySaveDTO dto) {
        return Result.ok(activityService.update(id, dto), "保存成功");
    }

    @Operation(summary = "删除草稿（学生本人）")
    @RequireRole({"STUDENT"})
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        activityService.delete(id);
        return Result.ok(null, "已删除");
    }

    @Operation(summary = "提交申请")
    @RequireRole({"STUDENT"})
    @PostMapping("/{id}/submit")
    public Result<Void> submit(@PathVariable Long id) {
        activityService.submit(id);
        return Result.ok(null, "已提交");
    }

    @Operation(summary = "重新提交（审核驳回/经费驳回后）")
    @RequireRole({"STUDENT"})
    @PostMapping("/{id}/resubmit")
    public Result<Void> resubmit(@PathVariable Long id) {
        activityService.submit(id);
        return Result.ok(null, "已重新提交");
    }

    @Operation(summary = "审核（通过/驳回）", description = "入参 {action, comment}，驳回时 comment 必填")
    @RequireRole({"REVIEWER", "ADMIN"})
    @PostMapping("/{id}/review")
    public Result<Void> review(@PathVariable Long id, @Valid @RequestBody ReviewDTO dto) {
        activityService.review(id, dto);
        return Result.ok(null, "审核完成");
    }

    @Operation(summary = "经费审批（批准/超额驳回）", description = "入参 {action, approvedAmount, comment}")
    @RequireRole({"ADMIN"})
    @PostMapping("/{id}/fund-approve")
    public Result<Void> fundApprove(@PathVariable Long id, @Valid @RequestBody FundApproveDTO dto) {
        activityService.fundApprove(id, dto);
        return Result.ok(null, "审批完成");
    }

    @Operation(summary = "开始活动")
    @RequireRole({"STUDENT"})
    @PostMapping("/{id}/start")
    public Result<Void> start(@PathVariable Long id) {
        activityService.start(id);
        return Result.ok(null, "活动已开始");
    }

    @Operation(summary = "结束并提交结项", description = "事务内写 settlement 并流转到 PENDING_SETTLEMENT")
    @RequireRole({"STUDENT"})
    @PostMapping("/{id}/finish")
    public Result<Void> finish(@PathVariable Long id, @Valid @RequestBody FinishDTO dto) {
        activityService.finish(id, dto);
        return Result.ok(null, "结项材料已提交");
    }

    @Operation(summary = "取消活动")
    @RequireRole({"STUDENT", "ADMIN"})
    @PostMapping("/{id}/cancel")
    public Result<Void> cancel(@PathVariable Long id, @RequestBody(required = false) CancelDTO dto) {
        activityService.cancel(id, dto == null ? new CancelDTO() : dto);
        return Result.ok(null, "活动已取消");
    }

    @Operation(summary = "状态日志时间线")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping("/{id}/logs")
    public Result<List<StatusLogVO>> logs(@PathVariable Long id) {
        return Result.ok(activityService.logs(id));
    }

    @Operation(summary = "审批处理记录")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping("/{id}/records")
    public Result<List<ApprovalRecordVO>> records(@PathVariable Long id) {
        return Result.ok(activityService.records(id));
    }
}
