package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bookshare.common.BizException;
import com.example.bookshare.common.enums.BookMode;
import com.example.bookshare.common.enums.BookStatus;
import com.example.bookshare.model.dto.BookQueryDTO;
import com.example.bookshare.model.dto.BookSaveDTO;
import com.example.bookshare.model.entity.Book;
import com.example.bookshare.model.entity.BorrowRecord;
import com.example.bookshare.mapper.BookMapper;
import com.example.bookshare.mapper.BorrowRecordMapper;
import com.example.bookshare.security.SecurityUtils;
import com.example.bookshare.model.vo.BookDetailVO;
import com.example.bookshare.model.vo.BookListVO;
import com.example.bookshare.service.BookService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class BookServiceImpl implements BookService {

    private static final java.util.List<Integer> ACTIVE_STATUS =
            Arrays.asList(0, 1, 2, 6);

    private final BookMapper bookMapper;
    private final BorrowRecordMapper borrowRecordMapper;

    public IPage<BookListVO> page(BookQueryDTO q) {
        Page<BookListVO> page = new Page<>(q.safePage(), q.safeSize());
        return bookMapper.selectBookPage(page, q);
    }

    public BookDetailVO detail(Long id) {
        if (id == null || id <= 0) {
            throw new BizException("图书不存在");
        }
        BookDetailVO vo = bookMapper.selectDetailById(id);
        if (vo == null) {
            throw new BizException("图书不存在");
        }
        // 待审核/被拒绝的图书仅所有者与管理员可见（BR-07）
        Integer status = vo.getStatus();
        if (status != null && (status == BookStatus.PENDING.getCode()
                || status == BookStatus.REJECTED.getCode())) {
            boolean owner = SecurityUtils.isLogin() && Objects.equals(vo.getOwnerId(), SecurityUtils.userId());
            if (!owner && !SecurityUtils.isAdmin()) {
                throw new BizException("图书不存在");
            }
        }
        return vo;
    }

    @Transactional(rollbackFor = Exception.class)
    public void publish(BookSaveDTO dto, Long ownerId) {
        Book book = new Book();
        applyDto(book, dto);
        book.setOwnerId(ownerId);
        book.setStatus(BookStatus.PENDING.getCode());
        book.setViewCount(0);
        book.setFavoriteCount(0);
        bookMapper.insert(book);
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(BookSaveDTO dto, Long userId) {
        if (dto.getId() == null) {
            throw new BizException("参数缺失");
        }
        Book book = bookMapper.selectById(dto.getId());
        checkOwner(book, userId);

        boolean needReaudit = !Objects.equals(book.getMode(), dto.getMode())
                || !Objects.equals(book.getBorrowDays(), dto.getBorrowDays())
                || (StringUtils.hasText(dto.getCoverPath())
                    && !Objects.equals(book.getCoverPath(), dto.getCoverPath()));

        applyDto(book, dto);
        if (needReaudit) {
            book.setStatus(BookStatus.PENDING.getCode());
            book.setAuditRemark(null);
        }
        bookMapper.updateById(book);
    }

    /**
     * 审核：条件更新 0→1 / 0→4，影响行数为 0 说明已被他人处理（BR-09 / NFR-C2）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void audit(Long bookId, boolean pass, String remark) {
        if (bookId == null) {
            throw new BizException("参数缺失");
        }
        if (!pass && !StringUtils.hasText(remark)) {
            throw new BizException("拒绝时必须填写审核意见");
        }
        int target = pass ? BookStatus.AVAILABLE.getCode() : BookStatus.REJECTED.getCode();
        LambdaUpdateWrapper<Book> wrapper = new LambdaUpdateWrapper<Book>()
                .eq(Book::getId, bookId)
                .eq(Book::getStatus, BookStatus.PENDING.getCode())
                .set(Book::getStatus, target)
                .set(Book::getAuditRemark, remark);
        int rows = bookMapper.update(null, wrapper);
        if (rows == 0) {
            throw new BizException("该图书状态已变更，请刷新后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void offline(Long bookId, Long userId) {
        Book book = bookMapper.selectById(bookId);
        checkOwner(book, userId);
        if (!Objects.equals(book.getStatus(), BookStatus.AVAILABLE.getCode())) {
            throw new BizException("只有可借状态的图书才能下架");
        }
        if (hasActiveRecord(bookId)) {
            throw new BizException("该图书存在进行中的借阅，无法下架");
        }
        LambdaUpdateWrapper<Book> wrapper = new LambdaUpdateWrapper<Book>()
                .eq(Book::getId, bookId)
                .eq(Book::getStatus, BookStatus.AVAILABLE.getCode())
                .set(Book::getStatus, BookStatus.OFFLINE.getCode());
        if (bookMapper.update(null, wrapper) == 0) {
            throw new BizException("该图书状态已变更，请刷新后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long bookId, Long userId) {
        Book book = bookMapper.selectById(bookId);
        checkOwner(book, userId);
        if (hasActiveRecord(bookId)) {
            throw new BizException("该图书存在进行中的借阅，无法删除");
        }
        bookMapper.deleteById(bookId);
    }

    public Book requireBook(Long bookId) {
        Book book = bookMapper.selectById(bookId);
        if (book == null) {
            throw new BizException("图书不存在");
        }
        return book;
    }

    private boolean hasActiveRecord(Long bookId) {
        Long count = borrowRecordMapper.selectCount(new LambdaQueryWrapper<BorrowRecord>()
                .eq(BorrowRecord::getBookId, bookId)
                .in(BorrowRecord::getStatus, ACTIVE_STATUS));
        return count != null && count > 0;
    }

    private void checkOwner(Book book, Long userId) {
        if (book == null) {
            throw new BizException("图书不存在");
        }
        if (!SecurityUtils.isAdmin() && !Objects.equals(book.getOwnerId(), userId)) {
            throw new BizException(com.example.bookshare.common.ResultCode.FORBIDDEN, "无权操作该图书");
        }
    }

    private void applyDto(Book book, BookSaveDTO dto) {
        if (dto.getMode() != null && dto.getMode() == BookMode.DRIFT.getCode()
                && dto.getBorrowDays() == null) {
            // 漂流不产生应还日期，天数仅作占位
            dto.setBorrowDays(30);
        }
        book.setTitle(dto.getTitle());
        book.setAuthor(dto.getAuthor());
        book.setIsbn(dto.getIsbn());
        book.setCategoryId(dto.getCategoryId());
        book.setDescription(dto.getDescription());
        book.setMode(dto.getMode());
        book.setBorrowDays(dto.getBorrowDays());
        if (StringUtils.hasText(dto.getCoverPath())) {
            book.setCoverPath(dto.getCoverPath());
        }
    }
}
