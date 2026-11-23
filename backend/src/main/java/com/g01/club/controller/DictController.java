package com.g01.club.controller;

import com.g01.club.common.Result;
import com.g01.club.security.RequireRole;
import com.g01.club.service.DictService;
import com.g01.club.vo.DictVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Tag(name = "04-数据字典")
@RestController
@RequestMapping("/api/dict")
@RequiredArgsConstructor
public class DictController {

    private final DictService dictService;

    @Operation(summary = "按类型查询字典项", description = "ACTIVITY_CATEGORY / REJECT_REASON / FUND_SUBJECT")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping("/{dictType}")
    public Result<List<DictVO>> byType(@PathVariable String dictType) {
        return Result.ok(dictService.listByType(dictType));
    }

    @Operation(summary = "全部字典（前端一次性缓存）")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping
    public Result<Map<String, List<DictVO>>> all() {
        return Result.ok(dictService.listAll());
    }
}
