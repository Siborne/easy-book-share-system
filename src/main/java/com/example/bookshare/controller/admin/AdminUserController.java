package com.example.bookshare.controller.admin;

import com.example.bookshare.model.dto.UserQueryDTO;
import com.example.bookshare.model.dto.UserSaveDTO;
import com.example.bookshare.service.SysRoleService;
import com.example.bookshare.service.SysUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.validation.Valid;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 后台用户管理：分页、新增、编辑、启停、分配角色与删除。
 */
@Controller
@RequestMapping("/admin/user")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('sys:user')")
public class AdminUserController {

    private final SysUserService userService;
    private final SysRoleService roleService;

    @GetMapping
    public String page(UserQueryDTO query, Model model) {
        model.addAttribute("page", userService.page(query));
        model.addAttribute("q", query);
        model.addAttribute("roles", roleService.listEnabled());
        model.addAttribute("pageQuery", buildPageQuery(query));
        return "admin/user";
    }

    @PostMapping("/save")
    public String save(@Valid UserSaveDTO form, BindingResult binding, RedirectAttributes ra) {
        if (binding.hasErrors()) {
            ra.addFlashAttribute("error", binding.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/admin/user";
        }
        userService.save(form);
        ra.addFlashAttribute("success", form.getId() == null ? "用户已创建" : "用户已更新");
        return "redirect:/admin/user";
    }

    @PostMapping("/status/{id}")
    public String changeStatus(@PathVariable Long id, @RequestParam Integer status,
                               RedirectAttributes ra) {
        userService.changeStatus(id, status);
        ra.addFlashAttribute("success", status == 1 ? "用户已启用" : "用户已禁用");
        return "redirect:/admin/user";
    }

    @PostMapping("/delete/{id}")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        userService.delete(id);
        ra.addFlashAttribute("success", "用户已删除");
        return "redirect:/admin/user";
    }

    private String buildPageQuery(UserQueryDTO query) {
        StringBuilder sb = new StringBuilder("/admin/user?");
        if (query.getStatus() != null) {
            sb.append("status=").append(query.getStatus()).append("&");
        }
        if (query.getKeyword() != null && !query.getKeyword().isEmpty()) {
            sb.append("keyword=")
                    .append(URLEncoder.encode(query.getKeyword(), StandardCharsets.UTF_8))
                    .append("&");
        }
        return sb.substring(0, sb.length() - 1);
    }
}
