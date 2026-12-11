package com.example.bookshare.web.controller;

import com.example.bookshare.model.dto.BookQueryDTO;
import com.example.bookshare.model.entity.Notice;
import com.example.bookshare.service.BookService;
import com.example.bookshare.service.NoticeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@Controller
@RequiredArgsConstructor
public class IndexController {

    private final BookService bookService;
    private final NoticeService noticeService;

    @GetMapping({"/", "/index"})
    public String index(Model model) {
        BookQueryDTO latest = new BookQueryDTO();
        latest.setStatus(1);
        latest.setSize(8);
        model.addAttribute("latestBooks", bookService.page(latest).getRecords());

        BookQueryDTO hot = new BookQueryDTO();
        hot.setStatus(1);
        hot.setSort("hot");
        hot.setSize(6);
        model.addAttribute("hotBooks", bookService.page(hot).getRecords());

        List<Notice> notices = noticeService.latest(5);
        model.addAttribute("notices", notices);
        return "front/index";
    }
}
