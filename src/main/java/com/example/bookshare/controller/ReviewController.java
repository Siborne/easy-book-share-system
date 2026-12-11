package com.example.bookshare.controller;

import com.example.bookshare.model.dto.MessageSaveDTO;
import com.example.bookshare.model.dto.ReviewSaveDTO;
import com.example.bookshare.security.SecurityUtils;
import com.example.bookshare.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.validation.Valid;

@Controller
@RequestMapping("/review")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('review:add')")
public class ReviewController {

    private final ReviewService reviewService;

    @PostMapping("/add")
    public String add(@Valid @ModelAttribute ReviewSaveDTO form, BindingResult binding,
                      RedirectAttributes ra) {
        if (binding.hasErrors()) {
            ra.addFlashAttribute("error", binding.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/user/borrows?tab=mine";
        }
        reviewService.add(form, SecurityUtils.userId());
        ra.addFlashAttribute("success", "书评已发表");
        return "redirect:/book/detail/" + (form.getBookId() != null ? form.getBookId() : form.getRecordId());
    }

    @PostMapping("/update")
    public String update(@Valid @ModelAttribute ReviewSaveDTO form, BindingResult binding,
                         RedirectAttributes ra) {
        if (binding.hasErrors()) {
            ra.addFlashAttribute("error", binding.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/user/borrows?tab=mine";
        }
        reviewService.update(form, SecurityUtils.userId());
        ra.addFlashAttribute("success", "书评已更新");
        return "redirect:/user/borrows?tab=mine";
    }

    @PostMapping("/delete/{id}")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        reviewService.removeOwn(id, SecurityUtils.userId());
        ra.addFlashAttribute("success", "书评已删除");
        return "redirect:/user/borrows?tab=mine";
    }

    @PostMapping("/message")
    public String message(@Valid @ModelAttribute MessageSaveDTO form, BindingResult binding,
                          RedirectAttributes ra) {
        if (binding.hasErrors()) {
            ra.addFlashAttribute("error", binding.getAllErrors().get(0).getDefaultMessage());
            return "redirect:/book/detail/" + form.getBookId();
        }
        reviewService.addMessage(form, SecurityUtils.userId());
        ra.addFlashAttribute("success", "留言已发布");
        return "redirect:/book/detail/" + form.getBookId();
    }
}
