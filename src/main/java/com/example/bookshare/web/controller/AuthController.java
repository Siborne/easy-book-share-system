package com.example.bookshare.web.controller;

import cn.hutool.core.util.IdUtil;
import com.example.bookshare.model.dto.RegisterDTO;
import com.example.bookshare.service.AuthService;
import com.example.bookshare.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import javax.validation.Valid;

@Controller
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @GetMapping("/login")
    public String loginPage(@RequestParam(required = false) String error,
                            @RequestParam(required = false) String redirect,
                            Model model) {
        if (SecurityUtils.isLogin()) {
            return "redirect:/";
        }
        if (error != null && !error.isEmpty()) {
            model.addAttribute("error", error);
        }
        model.addAttribute("redirect", redirect);
        model.addAttribute("uuid", IdUtil.fastSimpleUUID());
        return "auth/login";
    }

    @GetMapping("/register")
    public String registerPage(Model model) {
        if (SecurityUtils.isLogin()) {
            return "redirect:/";
        }
        model.addAttribute("form", new RegisterDTO());
        return "auth/register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterDTO form,
                           BindingResult binding, Model model) {
        if (binding.hasErrors()) {
            return "auth/register";
        }
        try {
            authService.register(form);
        } catch (RuntimeException e) {
            model.addAttribute("error", e.getMessage());
            return "auth/register";
        }
        model.addAttribute("success", "注册成功，请登录");
        model.addAttribute("uuid", IdUtil.fastSimpleUUID());
        return "auth/login";
    }

    @GetMapping("/403")
    public String forbidden() {
        return "auth/403";
    }
}
