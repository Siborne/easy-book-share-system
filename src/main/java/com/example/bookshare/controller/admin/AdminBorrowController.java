package com.example.bookshare.controller.admin;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.common.PageQuery;
import com.example.bookshare.model.dto.BorrowQueryDTO;
import com.example.bookshare.model.vo.BorrowListVO;
import com.example.bookshare.service.BorrowService;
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

/**
 * 后台借阅监管：全量记录分页与筛选，强制关闭异常记录。
 */
@Controller
@RequestMapping("/admin/borrow")
@RequiredArgsConstructor
public class AdminBorrowController {

    private final BorrowService borrowService;

    @GetMapping
    @PreAuthorize("hasAuthority('borrow:manage')")
    public String page(BorrowQueryDTO query, Model model) {
        IPage<BorrowListVO> page = borrowService.page(query);
        model.addAttribute("page", page);
        model.addAttribute("q", query);
        model.addAttribute("pageQuery", PageQuery.of("/admin/borrow")
                .add("size", query.safeSize())
                .add("status", query.getStatus())
                .add("mode", query.getMode())
                .add("keyword", query.getKeyword())
                .build());
        return "admin/borrow";
    }

    @PostMapping("/force-close/{id}")
    @PreAuthorize("hasAuthority('borrow:manage')")
    public String forceClose(@PathVariable Long id,
                             @RequestParam String remark,
                             RedirectAttributes ra) {
        borrowService.forceClose(id, remark);
        ra.addFlashAttribute("success", "记录已强制关闭，图书恢复可借");
        return "redirect:/admin/borrow";
    }
}
