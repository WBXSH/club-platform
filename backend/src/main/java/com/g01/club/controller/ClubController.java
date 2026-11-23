package com.g01.club.controller;

import com.g01.club.common.PageResult;
import com.g01.club.common.Result;
import com.g01.club.dto.ClubSaveDTO;
import com.g01.club.security.RequireRole;
import com.g01.club.service.ClubService;
import com.g01.club.vo.ClubVO;
import com.g01.club.vo.OptionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "03-社团管理")
@RestController
@RequestMapping("/api/clubs")
@RequiredArgsConstructor
public class ClubController {

    private final ClubService clubService;

    @Operation(summary = "社团分页（登录即可）")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping
    public Result<PageResult<ClubVO>> page(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String category,
                                           @RequestParam(required = false) Integer status,
                                           @RequestParam(defaultValue = "1") long pageNum,
                                           @RequestParam(defaultValue = "10") long pageSize) {
        return Result.ok(clubService.page(keyword, category, status, pageNum, pageSize));
    }

    @Operation(summary = "社团下拉选项")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping("/options")
    public Result<List<OptionVO>> options() {
        return Result.ok(clubService.options());
    }

    @Operation(summary = "社团详情（含预算使用率）")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping("/{id}")
    public Result<ClubVO> detail(@PathVariable Long id) {
        return Result.ok(clubService.detail(id));
    }

    @Operation(summary = "新增社团（管理员）")
    @RequireRole({"ADMIN"})
    @PostMapping
    public Result<ClubVO> create(@Valid @RequestBody ClubSaveDTO dto) {
        return Result.ok(clubService.create(dto), "新增成功");
    }

    @Operation(summary = "编辑社团（管理员）")
    @RequireRole({"ADMIN"})
    @PutMapping("/{id}")
    public Result<ClubVO> update(@PathVariable Long id, @Valid @RequestBody ClubSaveDTO dto) {
        return Result.ok(clubService.update(id, dto), "保存成功");
    }

    @Operation(summary = "删除社团（逻辑删除，有在途单据则拒绝）")
    @RequireRole({"ADMIN"})
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        clubService.delete(id);
        return Result.ok(null, "已删除");
    }
}
