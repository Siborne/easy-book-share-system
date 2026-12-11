package com.example.bookshare.controller.admin;

import com.example.bookshare.common.Result;
import com.example.bookshare.model.vo.ChartItemVO;
import com.example.bookshare.service.ChartService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 看板数据接口：统一返回 {code:200,data:[{name,value}]}（T-1007）。
 */
@RestController
@RequestMapping("/admin/chart")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('chart:view')")
public class ChartController {

    private final ChartService chartService;

    @GetMapping("/category")
    public Result<List<ChartItemVO>> category() {
        return Result.success(chartService.categoryDistribution());
    }

    @GetMapping("/monthly")
    public Result<List<ChartItemVO>> monthly() {
        return Result.success(chartService.monthlyTrend());
    }

    @GetMapping("/hot")
    public Result<List<ChartItemVO>> hot() {
        return Result.success(chartService.hotTop());
    }

    @GetMapping("/book-status")
    public Result<List<ChartItemVO>> bookStatus() {
        return Result.success(chartService.bookStatus());
    }

    @GetMapping("/borrow-status")
    public Result<List<ChartItemVO>> borrowStatus() {
        return Result.success(chartService.borrowStatus());
    }

    @GetMapping("/overview")
    public Result<java.util.Map<String, Long>> overview() {
        return Result.success(chartService.overview());
    }
}
