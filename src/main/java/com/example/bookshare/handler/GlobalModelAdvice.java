package com.example.bookshare.handler;

import com.example.bookshare.security.SecurityUtils;
import com.example.bookshare.service.MessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * 导航栏未读红点：登录用户每次渲染页面时取一次未读数（命中 Redis 时只有一次 GET）。
 */
@ControllerAdvice
@RequiredArgsConstructor
public class GlobalModelAdvice {

    private final MessageService messageService;

    @ModelAttribute("navUnread")
    public long navUnread() {
        if (!SecurityUtils.isLogin()) {
            return 0L;
        }
        try {
            return messageService.unreadCount(SecurityUtils.userId());
        } catch (RuntimeException e) {
            return 0L;
        }
    }
}
