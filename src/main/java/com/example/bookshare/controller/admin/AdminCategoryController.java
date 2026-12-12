package com.example.bookshare.controller.admin;

import com.example.bookshare.common.BizException;
import com.example.bookshare.common.PageQuery;
import com.example.bookshare.model.entity.BookCategory;
import com.example.bookshare.service.CategoryService;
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
@RequestMapping("/admin/category")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('category:manage')")
public class AdminCategoryController {

    private final CategoryService categoryService;

    @GetMapping
    public String list(@RequestParam(defaultValue = "1") int page,
                       @RequestParam(defaultValue = "10") int size,
                       @RequestParam(required = false) String keyword,
                       Model model) {
        int safePage = Math.max(page, 1);
        int safeSize = size < 1 ? 10 : Math.min(size, 100);
        model.addAttribute("page", categoryService.page(keyword, safePage, safeSize));
        model.addAttribute("keyword", keyword);
        model.addAttribute("pageQuery", PageQuery.of("/admin/category")
                .add("size", safeSize)
                .add("keyword", keyword)
                .build());
        return "admin/category";
    }

    @PostMapping("/save")
    public String save(BookCategory category, RedirectAttributes ra) {
        try {
            categoryService.save(category);
            ra.addFlashAttribute("success", "保存成功");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/category";
    }

    @PostMapping("/delete/{id}")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try {
            categoryService.delete(id);
            ra.addFlashAttribute("success", "已删除");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/category";
    }
}
