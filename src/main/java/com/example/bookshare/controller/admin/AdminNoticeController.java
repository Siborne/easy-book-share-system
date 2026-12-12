package com.example.bookshare.controller.admin;

import com.example.bookshare.model.dto.NoticeQueryDTO;
import com.example.bookshare.model.dto.NoticeSaveDTO;
import com.example.bookshare.common.PageQuery;
import com.example.bookshare.security.SecurityUtils;
import com.example.bookshare.service.NoticeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.validation.Valid;

/**
 * 后台公告管理：分页、新增、编辑、上下线与逻辑删除。
 */
@Controller
@RequestMapping("/admin/notice")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('notice:manage')")
public class AdminNoticeController {

    private final NoticeService noticeService;

    @GetMapping
    public String page(NoticeQueryDTO query, Model model) {
        model.addAttribute("page", noticeService.page(query));
        model.addAttribute("q", query);
        model.addAttribute("pageQuery", buildPageQuery(query));
        return "admin/notice";
    }

    @PostMapping("/save")
    public String save(@Valid NoticeSaveDTO form, BindingResult binding,
                       RedirectAttributes ra) {
        if (binding.hasErrors()) {
            ra.addFlashAttribute("error", binding.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/admin/notice";
        }
        noticeService.save(form, SecurityUtils.userId());
        ra.addFlashAttribute("success", form.getId() == null ? "公告已发布" : "公告已更新");
        return "redirect:/admin/notice";
    }

    @PostMapping("/status/{id}")
    public String changeStatus(@PathVariable Long id, @RequestParam Integer status,
                               RedirectAttributes ra) {
        noticeService.changeStatus(id, status);
        ra.addFlashAttribute("success", status == 1 ? "公告已上线" : "公告已下线");
        return "redirect:/admin/notice";
    }

    @PostMapping("/delete/{id}")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        noticeService.delete(id);
        ra.addFlashAttribute("success", "公告已删除");
        return "redirect:/admin/notice";
    }

    private String buildPageQuery(NoticeQueryDTO query) {
        return PageQuery.of("/admin/notice")
                .add("size", query.safeSize())
                .add("status", query.getStatus())
                .add("keyword", query.getKeyword())
                .build();
    }
}
