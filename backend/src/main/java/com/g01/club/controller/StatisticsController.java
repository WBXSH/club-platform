package com.g01.club.controller;

import com.g01.club.common.Result;
import com.g01.club.dto.StatisticsQueryDTO;
import com.g01.club.security.RequireRole;
import com.g01.club.service.StatisticsService;
import com.g01.club.vo.FundByClubVO;
import com.g01.club.vo.StatisticsOverviewVO;
import com.g01.club.vo.StatusDistributionVO;
import com.g01.club.vo.TrendVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "07-统计看板")
@RestController
@RequestMapping("/api/statistics")
public class StatisticsController {

    private final StatisticsService statisticsService;

    public StatisticsController(StatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    @Operation(summary = "总览卡片", description = "活动数、经费使用率、预算占用率、通过率、平均审批时长")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping("/overview")
    public Result<StatisticsOverviewVO> overview(@ModelAttribute StatisticsQueryDTO query) {
        return Result.ok(statisticsService.overview(query));
    }

    @Operation(summary = "各社团经费与使用率")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping("/fund-by-club")
    public Result<List<FundByClubVO>> fundByClub(@ModelAttribute StatisticsQueryDTO query) {
        return Result.ok(statisticsService.fundByClub(query));
    }

    @Operation(summary = "月度趋势（近 6 个月）")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping("/trend")
    public Result<List<TrendVO>> trend(@ModelAttribute StatisticsQueryDTO query) {
        return Result.ok(statisticsService.trend(query));
    }

    @Operation(summary = "状态分布")
    @RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
    @GetMapping("/status-distribution")
    public Result<List<StatusDistributionVO>> statusDistribution(@ModelAttribute StatisticsQueryDTO query) {
        return Result.ok(statisticsService.statusDistribution(query));
    }
}
