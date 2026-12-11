package com.example.bookshare.web.controller.admin;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 临时占位：数据看板、用户/角色/菜单、公告、借阅监管、书评管理尚未实现。
 * 目的：分阶段交付期间避免侧边栏点击 404，页面明确标注"未实现"。
 * 对应模块实现后应删除本类中的映射（docs/04 阶段 4.3/5/7/8）。
 */
@Controller
public class PlaceholderController {

    @GetMapping({"/admin/dashboard", "/admin/user", "/admin/role", "/admin/menu",
            "/admin/notice", "/admin/borrow", "/admin/review",
            "/user/borrows", "/user/favorites", "/user/messages"})
    public String placeholder() {
        return "placeholder";
    }
}
