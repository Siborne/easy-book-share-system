package com.example.bookshare.controller.admin;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 后台数据看板页面（T-1008）。
 *
 * <p>图表数据由 {@link ChartController} 异步提供，页面本身只负责布局。
 */
@Controller
@PreAuthorize("hasAuthority('chart:view')")
public class DashboardController {

    @GetMapping("/admin/dashboard")
    public String dashboard() {
        return "admin/dashboard";
    }
}
