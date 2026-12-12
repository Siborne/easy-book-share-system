package com.example.bookshare.controller.admin;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.common.PageQuery;
import com.example.bookshare.model.entity.SysRole;
import com.example.bookshare.service.SysMenuService;
import com.example.bookshare.service.SysRoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * 后台角色管理：分页、增删改与菜单绑定。
 */
@Controller
@RequestMapping("/admin/role")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('sys:role')")
public class AdminRoleController {

    private final SysRoleService roleService;
    private final SysMenuService menuService;

    @GetMapping
    public String page(@RequestParam(required = false) String keyword,
                       @RequestParam(defaultValue = "1") int page,
                       @RequestParam(defaultValue = "10") int size,
                       Model model) {
        int safePage = Math.max(page, 1);
        int safeSize = size < 1 ? 10 : Math.min(size, 100);
        IPage<SysRole> rolePage = roleService.page(keyword, safePage, safeSize);
        model.addAttribute("page", rolePage);
        model.addAttribute("keyword", keyword);
        model.addAttribute("menus", menuService.tree());
        java.util.Map<Long, java.util.List<Long>> menuIdsByRole = new java.util.HashMap<>();
        rolePage.getRecords()
                .forEach(role -> menuIdsByRole.put(role.getId(), roleService.menuIdsOf(role.getId())));
        model.addAttribute("menuIdsByRole", menuIdsByRole);
        model.addAttribute("pageQuery", PageQuery.of("/admin/role")
                .add("size", safeSize)
                .add("keyword", keyword)
                .build());
        return "admin/role";
    }

    @PostMapping("/save")
    public String save(SysRole form, RedirectAttributes ra) {
        roleService.save(form);
        ra.addFlashAttribute("success", form.getId() == null ? "角色已创建" : "角色已更新");
        return "redirect:/admin/role";
    }

    @PostMapping("/menus/{id}")
    public String bindMenus(@PathVariable Long id,
                            @RequestParam(required = false) List<Long> menuIds,
                            RedirectAttributes ra) {
        roleService.bindMenus(id, menuIds);
        ra.addFlashAttribute("success", "菜单权限已保存，相关用户重新登录后生效");
        return "redirect:/admin/role";
    }

    @PostMapping("/delete/{id}")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        roleService.delete(id);
        ra.addFlashAttribute("success", "角色已删除");
        return "redirect:/admin/role";
    }
}
