package com.example.bookshare.web.controller.admin;

import com.example.bookshare.common.BizException;
import com.example.bookshare.model.dto.BookQueryDTO;
import com.example.bookshare.service.BookService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/books")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('book:audit')")
public class AdminBookController {

    private final BookService bookService;

    @GetMapping
    public String list(BookQueryDTO query, Model model) {
        // 不限定 status 表示"全部"，status=0 表示"待审核"
        model.addAttribute("page", bookService.page(query));
        model.addAttribute("q", query);
        model.addAttribute("pageQuery", buildQuery(query));
        return "admin/book-audit";
    }

    @PostMapping("/audit")
    public String audit(@RequestParam Long bookId,
                        @RequestParam boolean pass,
                        @RequestParam(required = false) String remark,
                        RedirectAttributes ra) {
        try {
            bookService.audit(bookId, pass, remark);
            ra.addFlashAttribute("success", pass ? "已通过审核" : "已拒绝");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/books?status=0";
    }

    private String buildQuery(BookQueryDTO q) {
        StringBuilder sb = new StringBuilder("/admin/books?size=").append(q.safeSize());
        if (q.getStatus() != null) {
            sb.append("&status=").append(q.getStatus());
        }
        if (q.getKeyword() != null && !q.getKeyword().isEmpty()) {
            sb.append("&keyword=").append(q.getKeyword());
        }
        return sb.toString();
    }
}
