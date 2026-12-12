package com.example.bookshare.controller;

import com.example.bookshare.common.BizException;
import com.example.bookshare.common.PageQuery;
import com.example.bookshare.model.dto.BookQueryDTO;
import com.example.bookshare.model.dto.BookSaveDTO;
import com.example.bookshare.model.entity.Book;
import com.example.bookshare.model.vo.BookDetailVO;
import com.example.bookshare.service.BookService;
import com.example.bookshare.service.BookViewService;
import com.example.bookshare.service.CategoryService;
import com.example.bookshare.service.FavoriteService;
import com.example.bookshare.service.FileService;
import com.example.bookshare.service.ReviewService;
import com.example.bookshare.security.SecurityUtils;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.validation.Valid;
@Controller
@RequestMapping("/book")
@RequiredArgsConstructor
public class BookController {

    private final BookService bookService;
    private final BookViewService bookViewService;
    private final CategoryService categoryService;
    private final FavoriteService favoriteService;
    private final ReviewService reviewService;
    private final FileService fileService;

    @GetMapping("/list")
    public String list(BookQueryDTO query, Model model) {
        query.setStatus(1);
        query.setOwnerId(null);
        model.addAttribute("page", bookService.page(query));
        model.addAttribute("categories", categoryService.listEnabled());
        model.addAttribute("q", query);
        model.addAttribute("pageQuery", buildQuery(query));
        model.addAttribute("viewQueryCard", buildViewQuery(query, "card"));
        model.addAttribute("viewQueryList", buildViewQuery(query, "list"));
        return "front/book-list";
    }

    @GetMapping("/detail/{id}")
    public String detail(@PathVariable Long id,
                         @RequestParam(defaultValue = "1") int page,
                         @RequestParam(defaultValue = "10") int size,
                         Model model) {
        BookDetailVO vo = bookService.detail(id);
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 50);
        model.addAttribute("book", vo);
        model.addAttribute("isOwner", SecurityUtils.isLogin()
                && vo.getOwnerId() != null
                && vo.getOwnerId().equals(SecurityUtils.userId()));
        model.addAttribute("favorited", favoriteService.isFavorited(id, SecurityUtils.isLogin()
                ? SecurityUtils.userId() : null));
        model.addAttribute("reviews", reviewService.pageByBook(id, safePage, safeSize));
        model.addAttribute("averageRating", reviewService.averageOf(id));
        model.addAttribute("messages", reviewService.messagesOf(id));
        model.addAttribute("reviewPageQuery", PageQuery.of("/book/detail/" + id)
                .add("size", safeSize)
                .build());
        bookViewService.record(id);
        return "front/book-detail";
    }

    @GetMapping("/publish")
    public String publishPage(Model model) {
        BookSaveDTO form = new BookSaveDTO();
        form.setMode(1);
        form.setBorrowDays(30);
        model.addAttribute("form", form);
        model.addAttribute("formAction", "/book/publish");
        model.addAttribute("categories", categoryService.listEnabled());
        return "front/book-publish";
    }

    @PostMapping("/publish")
    public String publish(@Valid @ModelAttribute("form") BookSaveDTO form,
                          BindingResult binding,
                          @RequestParam(value = "coverFile", required = false) MultipartFile coverFile,
                          Model model, RedirectAttributes ra) {
        if (binding.hasErrors()) {
            model.addAttribute("categories", categoryService.listEnabled());
            return "front/book-publish";
        }
        try {
            if (coverFile != null && !coverFile.isEmpty()) {
                form.setCoverPath(fileService.storeBookCover(coverFile, SecurityUtils.userId()));
            }
            bookService.publish(form, SecurityUtils.userId());
        } catch (BizException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("categories", categoryService.listEnabled());
            return "front/book-publish";
        }
        ra.addFlashAttribute("success", "发布成功，等待管理员审核");
        return "redirect:/user/books";
    }

    @GetMapping("/edit/{id}")
    public String editPage(@PathVariable Long id, Model model, RedirectAttributes ra) {
        Book book = bookService.requireBook(id);
        Long userId = SecurityUtils.userId();
        if (!SecurityUtils.isAdmin() && !book.getOwnerId().equals(userId)) {
            throw new BizException("无权操作该图书");
        }
        BookSaveDTO form = new BookSaveDTO();
        form.setId(book.getId());
        form.setTitle(book.getTitle());
        form.setAuthor(book.getAuthor());
        form.setIsbn(book.getIsbn());
        form.setCategoryId(book.getCategoryId());
        form.setDescription(book.getDescription());
        form.setMode(book.getMode());
        form.setBorrowDays(book.getBorrowDays());
        form.setCoverPath(book.getCoverPath());
        model.addAttribute("form", form);
        model.addAttribute("formAction", "/book/edit/" + id);
        model.addAttribute("categories", categoryService.listEnabled());
        return "front/book-publish";
    }

    @PostMapping("/edit/{id}")
    public String edit(@PathVariable Long id,
                       @Valid @ModelAttribute("form") BookSaveDTO form,
                       BindingResult binding,
                       @RequestParam(value = "coverFile", required = false) MultipartFile coverFile,
                       Model model, RedirectAttributes ra) {
        form.setId(id);
        if (binding.hasErrors()) {
            model.addAttribute("categories", categoryService.listEnabled());
            return "front/book-publish";
        }
        try {
            if (coverFile != null && !coverFile.isEmpty()) {
                form.setCoverPath(fileService.storeBookCover(coverFile, SecurityUtils.userId()));
            }
            bookService.update(form, SecurityUtils.userId());
        } catch (BizException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("categories", categoryService.listEnabled());
            return "front/book-publish";
        }
        ra.addFlashAttribute("success", "保存成功");
        return "redirect:/user/books";
    }

    @PostMapping("/offline/{id}")
    public String offline(@PathVariable Long id, RedirectAttributes ra) {
        try {
            bookService.offline(id, SecurityUtils.userId());
            ra.addFlashAttribute("success", "已下架");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/user/books";
    }

    @PostMapping("/delete/{id}")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try {
            bookService.delete(id, SecurityUtils.userId());
            ra.addFlashAttribute("success", "已删除");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/user/books";
    }

    private String buildQuery(BookQueryDTO q) {
        return PageQuery.of("/book/list")
                .add("size", q.safeSize())
                .add("view", "list".equals(q.safeView()) ? "list" : null)
                .add("keyword", q.getKeyword())
                .add("categoryId", q.getCategoryId())
                .add("mode", q.getMode())
                .add("sort", q.getSort() != null && !"create".equals(q.getSort()) ? q.getSort() : null)
                .build();
    }

    private String buildViewQuery(BookQueryDTO q, String view) {
        return PageQuery.of("/book/list")
                .add("size", q.safeSize())
                .add("view", "list".equals(view) ? "list" : null)
                .add("keyword", q.getKeyword())
                .add("categoryId", q.getCategoryId())
                .add("mode", q.getMode())
                .add("sort", q.getSort() != null && !"create".equals(q.getSort()) ? q.getSort() : null)
                .build();
    }
}
