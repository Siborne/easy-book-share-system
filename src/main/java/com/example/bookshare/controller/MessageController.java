package com.example.bookshare.controller;

import com.example.bookshare.security.SecurityUtils;
import com.example.bookshare.service.MessageService;
import com.example.bookshare.common.PageQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 站内信中心：分页、单条已读、全部已读（T-907）。
 */
@Controller
@RequestMapping("/user/messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messageService;

    @GetMapping
    public String page(@RequestParam(defaultValue = "1") int page,
                       @RequestParam(defaultValue = "10") int size,
                       @RequestParam(defaultValue = "false") boolean unread,
                       Model model) {
        Long userId = SecurityUtils.userId();
        int safePage = Math.max(page, 1);
        int safeSize = size < 1 ? 10 : Math.min(size, 100);
        model.addAttribute("page", messageService.page(userId, safePage, safeSize, unread));
        model.addAttribute("unread", unread);
        model.addAttribute("unreadCount", messageService.unreadCount(userId));
        model.addAttribute("pageQuery", PageQuery.of("/user/messages")
                .add("size", safeSize)
                .add("unread", unread)
                .build());
        return "front/user-messages";
    }

    @PostMapping("/read/{id}")
    public String read(@PathVariable Long id,
                       @RequestParam(defaultValue = "false") boolean unread,
                       RedirectAttributes ra) {
        boolean ok = messageService.markRead(id, SecurityUtils.userId());
        if (!ok) {
            ra.addFlashAttribute("error", "消息不存在或已读");
        }
        return "redirect:/user/messages?unread=" + unread;
    }

    @PostMapping("/read-all")
    public String readAll(RedirectAttributes ra) {
        int rows = messageService.markAllRead(SecurityUtils.userId());
        ra.addFlashAttribute("success", "已将 " + rows + " 条消息标记为已读");
        return "redirect:/user/messages";
    }
}
