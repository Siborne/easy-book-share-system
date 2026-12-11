package com.example.bookshare.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.dto.BorrowApplyDTO;
import com.example.bookshare.model.dto.BorrowQueryDTO;
import com.example.bookshare.model.vo.BorrowListVO;
import com.example.bookshare.security.SecurityUtils;
import com.example.bookshare.service.BorrowService;
import com.example.bookshare.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.validation.Valid;
@Controller
@RequestMapping("/user/borrows")
@RequiredArgsConstructor
public class BorrowController {

    private final BorrowService borrowService;
    private final ReviewService reviewService;

    @GetMapping
    public String page(@RequestParam(defaultValue = "mine") String tab,
                       BorrowQueryDTO query, Model model) {
        boolean received = "received".equals(tab);
        Long userId = SecurityUtils.userId();
        query.setOwnerId(received ? userId : null);
        query.setBorrowerId(received ? null : userId);
        model.addAttribute("tab", received ? "received" : "mine");
        model.addAttribute("status", query.getStatus());
        IPage<BorrowListVO> page = borrowService.page(query);
        if (!received) {
            page.getRecords().forEach(r -> {
                r.setCanReview(reviewService.canReview(r.getId(), userId));
                com.example.bookshare.model.vo.BookReviewVO review =
                        reviewService.myReviewOf(r.getId(), userId);
                if (review != null) {
                    r.setReviewId(review.getId());
                    r.setReviewRating(review.getRating());
                    r.setReviewContent(review.getContent());
                    r.setReviewEditable(review.getEditable());
                }
            });
        }
        model.addAttribute("page", page);
        model.addAttribute("pageQuery", buildPageQuery(received, query.getStatus()));
        return received ? "front/borrow-received" : "front/borrow-mine";
    }

    @PostMapping("/apply")
    public String apply(@Valid @ModelAttribute("form") BorrowApplyDTO form,
                        BindingResult binding, RedirectAttributes ra) {
        if (binding.hasErrors()) {
            ra.addFlashAttribute("error", binding.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/book/detail/" + form.getBookId();
        }
        borrowService.apply(form, SecurityUtils.userId(), SecurityUtils.isAdmin());
        ra.addFlashAttribute("success", "申请已提交，等待所有者确认");
        return "redirect:/user/borrows?tab=mine";
    }

    @PostMapping("/cancel/{id}")
    public String cancel(@PathVariable Long id, RedirectAttributes ra) {
        borrowService.cancel(id, SecurityUtils.userId());
        ra.addFlashAttribute("success", "申请已取消");
        return "redirect:/user/borrows?tab=mine";
    }

    @PostMapping("/return/{id}")
    public String returnApply(@PathVariable Long id, RedirectAttributes ra) {
        borrowService.returnApply(id, SecurityUtils.userId());
        ra.addFlashAttribute("success", "归还申请已提交，等待所有者确认");
        return "redirect:/user/borrows?tab=mine";
    }

    @PostMapping("/drift-confirm/{id}")
    public String confirmDrift(@PathVariable Long id, RedirectAttributes ra) {
        borrowService.confirmDrift(id, SecurityUtils.userId());
        ra.addFlashAttribute("success", "已确认收到，本次漂流完成");
        return "redirect:/user/borrows?tab=mine";
    }

    @PostMapping("/audit/{id}")
    public String audit(@PathVariable Long id,
                        @RequestParam boolean pass,
                        @RequestParam(required = false) String remark,
                        RedirectAttributes ra) {
        borrowService.audit(id, pass, remark, SecurityUtils.userId());
        ra.addFlashAttribute("success", pass ? "已通过申请" : "已拒绝申请");
        return "redirect:/user/borrows?tab=received";
    }

    @PostMapping("/confirm-return/{id}")
    public String confirmReturn(@PathVariable Long id, RedirectAttributes ra) {
        borrowService.confirmReturn(id, SecurityUtils.userId());
        ra.addFlashAttribute("success", "已确认归还，图书恢复可借");
        return "redirect:/user/borrows?tab=received";
    }

    @PostMapping("/reject-return/{id}")
    public String rejectReturn(@PathVariable Long id,
                               @RequestParam(required = false) String remark,
                               RedirectAttributes ra) {
        borrowService.rejectReturn(id, remark, SecurityUtils.userId());
        ra.addFlashAttribute("success", "已驳回归还申请");
        return "redirect:/user/borrows?tab=received";
    }

    private String buildPageQuery(boolean received, Integer status) {
        StringBuilder sb = new StringBuilder("/user/borrows?tab=")
                .append(received ? "received" : "mine");
        if (status != null) {
            sb.append("&status=").append(status);
        }
        return sb.toString();
    }
}
