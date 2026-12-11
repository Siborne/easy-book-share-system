package com.example.bookshare.controller;

import com.example.bookshare.model.dto.BookQueryDTO;
import com.example.bookshare.model.vo.HomeIndexVO;
import com.example.bookshare.service.BookService;
import com.example.bookshare.service.HomeCacheService;
import com.example.bookshare.service.NoticeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
public class IndexController {

    private final BookService bookService;
    private final NoticeService noticeService;
    private final HomeCacheService homeCacheService;

    @GetMapping({"/", "/index"})
    public String index(Model model) {
        HomeIndexVO home = homeCacheService.get(this::loadHome);
        model.addAttribute("latestBooks", home.getLatestBooks());
        model.addAttribute("hotBooks", home.getHotBooks());
        model.addAttribute("notices", home.getNotices());
        return "front/index";
    }

    private HomeIndexVO loadHome() {
        BookQueryDTO latest = new BookQueryDTO();
        latest.setStatus(1);
        latest.setSize(10);
        HomeIndexVO home = new HomeIndexVO();
        home.setLatestBooks(bookService.page(latest).getRecords());
        home.setHotBooks(bookService.hotBooks(5));
        home.setNotices(noticeService.latest(5));
        return home;
    }
}
