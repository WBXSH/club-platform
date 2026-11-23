package com.g01.club.controller;

import com.g01.club.common.PageResult;
import com.g01.club.common.Result;
import com.g01.club.dto.SettlementAuditDTO;
import com.g01.club.dto.SettlementQueryDTO;
import com.g01.club.security.RequireRole;
import com.g01.club.service.SettlementService;
import com.g01.club.vo.SettlementVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "06-结项报销")
@RestController
@RequestMapping("/api/settlements")
public class SettlementController {

    private final SettlementService settlementService;

    public SettlementController(SettlementService settlementService) {
        this.settlementService = settlementService;
    }

    @Operation(summary = "结项分页", description = "按状态/社团/时间筛选，按角色限定数据范围")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping
    public Result<PageResult<SettlementVO>> page(@ModelAttribute SettlementQueryDTO query) {
        return Result.ok(settlementService.page(query));
    }

    @Operation(summary = "结项详情（含活动信息）")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping("/{id}")
    public Result<SettlementVO> detail(@PathVariable Long id) {
        return Result.ok(settlementService.detail(id));
    }

    @Operation(summary = "结项审批（通过/驳回）", description = "入参 {action: PASS/REJECT, comment}")
    @RequireRole({"ADMIN"})
    @PostMapping("/{id}/audit")
    public Result<Void> audit(@PathVariable Long id, @Valid @RequestBody SettlementAuditDTO dto) {
        settlementService.audit(id, dto);
        return Result.ok(null, "结项审批完成");
    }
}
