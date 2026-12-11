package com.example.bookshare.controller.admin;

import com.example.bookshare.service.ReviewService;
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

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 后台书评与留言管理：隐藏/恢复违规内容。
 */
@Controller
@RequestMapping("/admin/review")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('review:delete')")
public class AdminReviewController {

    private final ReviewService reviewService;

    @GetMapping
    public String page(@RequestParam(defaultValue = "review") String tab,
                       @RequestParam(required = false) String keyword,
                       @RequestParam(defaultValue = "1") int page,
                       @RequestParam(defaultValue = "10") int size,
                       Model model) {
        boolean messageTab = "message".equals(tab);
        model.addAttribute("tab", messageTab ? "message" : "review");
        model.addAttribute("keyword", keyword);
        model.addAttribute("page", messageTab
                ? reviewService.adminMessagePage(keyword, page, size)
                : reviewService.adminPage(keyword, page, size));
        model.addAttribute("pageQuery", buildPageQuery(messageTab, keyword, size));
        return "admin/review";
    }

    @PostMapping("/status/{id}")
    public String changeStatus(@PathVariable Long id, @RequestParam Integer status,
                               RedirectAttributes ra) {
        reviewService.changeStatus(id, status);
        ra.addFlashAttribute("success", status == 1 ? "书评已恢复" : "书评已隐藏");
        return "redirect:/admin/review";
    }

    @PostMapping("/message/status/{id}")
    public String changeMessageStatus(@PathVariable Long id, @RequestParam Integer status,
                                      RedirectAttributes ra) {
        reviewService.changeMessageStatus(id, status);
        ra.addFlashAttribute("success", status == 1 ? "留言已恢复" : "留言已隐藏");
        return "redirect:/admin/review?tab=message";
    }

    @PostMapping("/delete/{id}")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        reviewService.adminRemove(id);
        ra.addFlashAttribute("success", "书评已删除");
        return "redirect:/admin/review";
    }

    @PostMapping("/message/delete/{id}")
    public String deleteMessage(@PathVariable Long id, RedirectAttributes ra) {
        reviewService.adminRemoveMessage(id);
        ra.addFlashAttribute("success", "留言已删除");
        return "redirect:/admin/review?tab=message";
    }

    private String buildPageQuery(boolean messageTab, String keyword, int size) {
        StringBuilder sb = new StringBuilder("/admin/review?tab=")
                .append(messageTab ? "message" : "review")
                .append("&size=").append(Math.min(size, 100));
        if (keyword != null && !keyword.isEmpty()) {
            sb.append("&keyword=")
                    .append(URLEncoder.encode(keyword, StandardCharsets.UTF_8));
        }
        return sb.toString();
    }
}
