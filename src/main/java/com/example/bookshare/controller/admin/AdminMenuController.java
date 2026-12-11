package com.example.bookshare.controller.admin;

import com.example.bookshare.model.entity.SysMenu;
import com.example.bookshare.service.SysMenuService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 后台菜单管理：树形展示与增删改。
 */
@Controller
@RequestMapping("/admin/menu")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('sys:menu')")
public class AdminMenuController {

    private final SysMenuService menuService;

    @GetMapping
    public String tree(Model model) {
        model.addAttribute("menus", menuService.tree());
        return "admin/menu";
    }

    @PostMapping("/save")
    public String save(SysMenu form, RedirectAttributes ra) {
        menuService.save(form);
        ra.addFlashAttribute("success", form.getId() == null ? "菜单已创建" : "菜单已更新");
        return "redirect:/admin/menu";
    }

    @PostMapping("/delete/{id}")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        menuService.delete(id);
        ra.addFlashAttribute("success", "菜单已删除");
        return "redirect:/admin/menu";
    }
}
