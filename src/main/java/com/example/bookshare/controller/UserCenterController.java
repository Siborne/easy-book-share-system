package com.example.bookshare.controller;

import com.example.bookshare.model.dto.BookQueryDTO;
import com.example.bookshare.model.dto.PasswordDTO;
import com.example.bookshare.model.dto.ProfileDTO;
import com.example.bookshare.common.PageQuery;
import com.example.bookshare.model.entity.SysUser;
import com.example.bookshare.service.BookService;
import com.example.bookshare.service.SysUserService;
import com.example.bookshare.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.validation.Valid;

@Controller
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserCenterController {

    private final BookService bookService;
    private final SysUserService userService;

    @GetMapping("/books")
    public String myBooks(BookQueryDTO query, Model model) {
        query.setOwnerId(SecurityUtils.userId());
        model.addAttribute("page", bookService.page(query));
        model.addAttribute("q", query);
        model.addAttribute("pageQuery", buildQuery(query));
        return "front/user-books";
    }

    @GetMapping("/profile")
    public String profile(Model model) {
        SysUser user = userService.requireUser(SecurityUtils.userId());
        ProfileDTO form = new ProfileDTO();
        form.setNickname(user.getNickname());
        form.setEmail(user.getEmail());
        form.setPhone(user.getPhone());
        model.addAttribute("form", form);
        model.addAttribute("user", user);
        model.addAttribute("roleNames", String.join("、",
                SecurityUtils.current().getRoles().stream()
                        .map(this::roleLabel)
                        .collect(java.util.stream.Collectors.toList())));
        return "front/profile";
    }

    @PostMapping("/profile")
    public String saveProfile(@Valid @ModelAttribute("form") ProfileDTO form,
                              BindingResult binding, RedirectAttributes ra) {
        if (binding.hasErrors()) {
            ra.addFlashAttribute("error", binding.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/user/profile";
        }
        userService.updateProfile(SecurityUtils.userId(), form);
        ra.addFlashAttribute("success", "个人资料已更新");
        return "redirect:/user/profile";
    }

    @PostMapping("/password")
    public String changePassword(@Valid @ModelAttribute("passwordForm") PasswordDTO form,
                                 BindingResult binding, RedirectAttributes ra) {
        if (binding.hasErrors()) {
            ra.addFlashAttribute("error", binding.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/user/profile";
        }
        try {
            userService.changePassword(SecurityUtils.userId(), form);
        } catch (RuntimeException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/user/profile";
        }
        ra.addFlashAttribute("success", "密码已修改，下次登录请使用新密码");
        return "redirect:/user/profile";
    }

    private String roleLabel(String roleCode) {
        if ("ROLE_SUPER_ADMIN".equals(roleCode)) {
            return "超级管理员";
        }
        if ("ROLE_ADMIN".equals(roleCode)) {
            return "管理员";
        }
        if ("ROLE_USER".equals(roleCode)) {
            return "普通用户";
        }
        return roleCode;
    }

    private String buildQuery(BookQueryDTO q) {
        return PageQuery.of("/user/books")
                .add("size", q.safeSize())
                .add("status", q.getStatus())
                .build();
    }
}
