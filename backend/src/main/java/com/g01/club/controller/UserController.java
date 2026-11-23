package com.g01.club.controller;

import com.g01.club.common.PageResult;
import com.g01.club.common.Result;
import com.g01.club.dto.AdminCreateDTO;
import com.g01.club.dto.UserAuditDTO;
import com.g01.club.dto.UserStatusDTO;
import com.g01.club.security.RequireRole;
import com.g01.club.service.UserService;
import com.g01.club.vo.OptionVO;
import com.g01.club.vo.UserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "02-用户管理")
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @Operation(summary = "用户分页（管理员）")
    @RequireRole({"ADMIN"})
    @GetMapping
    public Result<PageResult<UserVO>> page(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String role,
                                           @RequestParam(required = false) Integer status,
                                           @RequestParam(defaultValue = "1") long pageNum,
                                           @RequestParam(defaultValue = "10") long pageSize) {
        return Result.ok(userService.page(keyword, role, status, pageNum, pageSize));
    }

    @Operation(summary = "用户下拉选项（登录即可）")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping("/options")
    public Result<List<OptionVO>> options(@RequestParam(required = false) String role) {
        return Result.ok(userService.options(role));
    }

    @Operation(summary = "待审核的审核员注册申请（管理员）")
    @RequireRole({"ADMIN"})
    @GetMapping("/pending-reviewers")
    public Result<List<UserVO>> pendingReviewers() {
        return Result.ok(userService.pendingReviewers());
    }

    @Operation(summary = "审核审核员注册申请（管理员）",
            description = "入参 {action: APPROVE/REJECT, comment}；通过后账号可登录，驳回必须填原因")
    @RequireRole({"ADMIN"})
    @PutMapping("/{id}/audit")
    public Result<Void> auditReviewer(@PathVariable Long id, @Valid @RequestBody UserAuditDTO dto) {
        userService.auditReviewer(id, dto);
        return Result.ok(null, "审核完成");
    }

    @Operation(summary = "创建管理员（仅管理员）",
            description = "管理员不能自助注册，只能由已登录的管理员创建；创建后直接启用")
    @RequireRole({"ADMIN"})
    @PostMapping("/admins")
    public Result<UserVO> createAdmin(@Valid @RequestBody AdminCreateDTO dto) {
        return Result.ok(userService.createAdmin(dto), "管理员创建成功");
    }

    @Operation(summary = "用户详情（管理员）")
    @RequireRole({"ADMIN"})
    @GetMapping("/{id}")
    public Result<UserVO> detail(@PathVariable Long id) {
        return Result.ok(userService.detail(id));
    }

    @Operation(summary = "启用/禁用用户（管理员）")
    @RequireRole({"ADMIN"})
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody UserStatusDTO dto) {
        userService.updateStatus(id, dto.getStatus());
        return Result.ok(null, "状态已更新");
    }
}
