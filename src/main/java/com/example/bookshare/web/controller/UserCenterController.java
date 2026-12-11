package com.example.bookshare.web.controller;

import com.example.bookshare.model.dto.BookQueryDTO;
import com.example.bookshare.service.BookService;
import com.example.bookshare.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserCenterController {

    private final BookService bookService;

    @GetMapping("/books")
    public String myBooks(BookQueryDTO query, Model model) {
        query.setOwnerId(SecurityUtils.userId());
        model.addAttribute("page", bookService.page(query));
        model.addAttribute("q", query);
        model.addAttribute("pageQuery", buildQuery(query));
        return "front/user-books";
    }

    private String buildQuery(BookQueryDTO q) {
        StringBuilder sb = new StringBuilder("/user/books?size=").append(q.safeSize());
        if (q.getStatus() != null) {
            sb.append("&status=").append(q.getStatus());
        }
        return sb.toString();
    }
}
