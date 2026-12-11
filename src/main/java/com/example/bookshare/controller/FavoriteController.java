package com.example.bookshare.controller;

import com.example.bookshare.security.SecurityUtils;
import com.example.bookshare.service.FavoriteService;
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

@Controller
@RequestMapping("/user/favorites")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('favorite:add')")
public class FavoriteController {

    private final FavoriteService favoriteService;

    @GetMapping
    public String page(@RequestParam(defaultValue = "1") int page,
                       @RequestParam(defaultValue = "12") int size,
                       Model model) {
        model.addAttribute("page", favoriteService.page(SecurityUtils.userId(), page, size));
        model.addAttribute("pageQuery", "/user/favorites?size=" + Math.min(size, 100));
        return "front/user-favorites";
    }

    @PostMapping("/toggle/{bookId}")
    public String toggle(@PathVariable Long bookId, RedirectAttributes ra) {
        boolean favorited = favoriteService.toggle(bookId, SecurityUtils.userId());
        ra.addFlashAttribute("success", favorited ? "已加入收藏" : "已取消收藏");
        return "redirect:/book/detail/" + bookId;
    }
}
