package com.yq.travel.backend.controller.system;

import com.yq.travel.entity.vo.system.VisitStatsVO;
import com.yq.travel.entity.vo.system.VisitTrendVO;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.service.system.LogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 统计分析控制层
 *
 * @author Ray.Hao
 * @since 2025-12-15
 */
@Tag(name = "11.统计分析")
@RestController
@RequestMapping("/api/v1/statistics")
@RequiredArgsConstructor
public class StatisticsController {

    private final LogService logService;

    @Operation(summary = "访问趋势统计")
    @GetMapping("/visits/trend")
    public Result<VisitTrendVO> getVisitTrend(
            @Parameter(description = "开始时间", example = "2024-01-01") @RequestParam("startDate") String startDate,
            @Parameter(description = "结束时间", example = "2024-12-31") @RequestParam("endDate") String endDate
    ) {
        LocalDate start = LocalDate.parse(startDate);
        LocalDate end = LocalDate.parse(endDate);
        VisitTrendVO data = logService.getVisitTrend(start, end);
        return Result.success(data);
    }

    @Operation(summary = "访问概览统计")
    @GetMapping("/visits/overview")
    public Result<VisitStatsVO> getVisitOverview() {
        VisitStatsVO result = logService.getVisitStats();
        return Result.success(result);
    }
}
