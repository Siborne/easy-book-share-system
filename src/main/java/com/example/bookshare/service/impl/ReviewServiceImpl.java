package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bookshare.common.BizException;
import com.example.bookshare.common.ResultCode;
import com.example.bookshare.common.enums.BorrowStatus;
import com.example.bookshare.mapper.BookMapper;
import com.example.bookshare.mapper.BookMessageMapper;
import com.example.bookshare.mapper.BookReviewMapper;
import com.example.bookshare.mapper.BorrowRecordMapper;
import com.example.bookshare.mapper.SysUserMapper;
import com.example.bookshare.model.dto.MessageSaveDTO;
import com.example.bookshare.model.dto.ReviewSaveDTO;
import com.example.bookshare.model.entity.BookMessage;
import com.example.bookshare.model.entity.BookReview;
import com.example.bookshare.model.entity.BorrowRecord;
import com.example.bookshare.model.entity.SysUser;
import com.example.bookshare.model.vo.BookMessageVO;
import com.example.bookshare.model.vo.BookReviewVO;
import com.example.bookshare.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReviewServiceImpl implements ReviewService {

    private static final Duration EDIT_WINDOW = Duration.ofHours(24);

    private final BookReviewMapper reviewMapper;
    private final BookMessageMapper messageMapper;
    private final BorrowRecordMapper borrowRecordMapper;
    private final BookMapper bookMapper;
    private final SysUserMapper sysUserMapper;

    @Override
    public boolean canReview(Long recordId, Long userId) {
        if (recordId == null || userId == null) {
            return false;
        }
        BorrowRecord record = borrowRecordMapper.selectById(recordId);
        if (record == null
                || !Objects.equals(record.getBorrowerId(), userId)
                || !Objects.equals(record.getStatus(), BorrowStatus.FINISHED.getCode())) {
            return false;
        }
        Long reviewed = reviewMapper.selectCount(new LambdaQueryWrapper<BookReview>()
                .eq(BookReview::getBorrowRecordId, recordId));
        return reviewed == null || reviewed == 0;
    }

    @Override
    public BookReviewVO myReviewOf(Long recordId, Long userId) {
        if (recordId == null || userId == null) {
            return null;
        }
        BookReview review = reviewMapper.selectOne(new LambdaQueryWrapper<BookReview>()
                .eq(BookReview::getBorrowRecordId, recordId)
                .eq(BookReview::getUserId, userId));
        if (review == null) {
            return null;
        }
        BookReviewVO vo = new BookReviewVO();
        vo.setId(review.getId());
        vo.setBookId(review.getBookId());
        vo.setBorrowRecordId(review.getBorrowRecordId());
        vo.setUserId(review.getUserId());
        vo.setRating(review.getRating());
        vo.setContent(review.getContent());
        vo.setCreateTime(review.getCreateTime());
        vo.setEditable(review.getCreateTime() == null
                || !review.getCreateTime().plus(EDIT_WINDOW).isBefore(LocalDateTime.now()));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void add(ReviewSaveDTO dto, Long userId) {
        BorrowRecord record = borrowRecordMapper.selectById(dto.getRecordId());
        if (record == null || !Objects.equals(record.getBorrowerId(), userId)) {
            throw new BizException(ResultCode.FORBIDDEN, "无权评价该借阅");
        }
        if (!Objects.equals(record.getStatus(), BorrowStatus.FINISHED.getCode())) {
            throw new BizException("借阅完成后才能评价");
        }
        Long reviewed = reviewMapper.selectCount(new LambdaQueryWrapper<BookReview>()
                .eq(BookReview::getBorrowRecordId, dto.getRecordId()));
        if (reviewed != null && reviewed > 0) {
            throw new BizException("该借阅已评价");
        }
        BookReview review = new BookReview();
        review.setBookId(record.getBookId());
        review.setBorrowRecordId(dto.getRecordId());
        review.setUserId(userId);
        review.setRating(dto.getRating());
        review.setContent(StringUtils.hasText(dto.getContent()) ? dto.getContent().trim() : null);
        review.setStatus(1);
        try {
            reviewMapper.insert(review);
        } catch (DuplicateKeyException e) {
            throw new BizException("该借阅已评价");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(ReviewSaveDTO dto, Long userId) {
        if (dto.getId() == null) {
            throw new BizException("参数缺失");
        }
        BookReview review = reviewMapper.selectById(dto.getId());
        if (review == null || !Objects.equals(review.getUserId(), userId)) {
            throw new BizException(ResultCode.FORBIDDEN, "无权修改该评价");
        }
        if (review.getCreateTime() != null
                && review.getCreateTime().plus(EDIT_WINDOW).isBefore(LocalDateTime.now())) {
            throw new BizException("已超过可修改时间");
        }
        BookReview update = new BookReview();
        update.setId(dto.getId());
        update.setRating(dto.getRating());
        update.setContent(StringUtils.hasText(dto.getContent()) ? dto.getContent().trim() : null);
        reviewMapper.updateById(update);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeOwn(Long reviewId, Long userId) {
        int rows = reviewMapper.update(null, new LambdaUpdateWrapper<BookReview>()
                .eq(BookReview::getId, reviewId)
                .eq(BookReview::getUserId, userId)
                .set(BookReview::getDeleted, 1));
        if (rows == 0) {
            throw new BizException(ResultCode.FORBIDDEN, "无权删除该评价");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminRemove(Long reviewId) {
        int rows = reviewMapper.update(null, new LambdaUpdateWrapper<BookReview>()
                .eq(BookReview::getId, reviewId)
                .set(BookReview::getDeleted, 1));
        if (rows == 0) {
            throw new BizException("书评不存在");
        }
    }

    @Override
    public IPage<BookReviewVO> pageByBook(Long bookId, int page, int size) {
        Page<BookReviewVO> pager = new Page<>(Math.max(page, 1), size < 1 ? 10 : Math.min(size, 50));
        IPage<BookReviewVO> result = reviewMapper.selectReviewPage(pager, bookId, 1);
        fillUsers(result.getRecords());
        return result;
    }

    @Override
    public double averageOf(Long bookId) {
        Double avg = reviewMapper.selectAverage(bookId);
        return avg == null ? 0D : Math.round(avg * 10) / 10D;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addMessage(MessageSaveDTO dto, Long userId) {
        if (bookMapper.selectById(dto.getBookId()) == null) {
            throw new BizException("图书不存在");
        }
        BookMessage message = new BookMessage();
        message.setBookId(dto.getBookId());
        message.setUserId(userId);
        message.setContent(dto.getContent().trim());
        message.setStatus(1);
        messageMapper.insert(message);
    }

    @Override
    public List<BookMessageVO> messagesOf(Long bookId) {
        List<BookMessageVO> list = messageMapper.selectMessageList(bookId);
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> userIds = list.stream().map(BookMessageVO::getUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> names = namesOf(userIds);
        list.forEach(m -> m.setUserName(names.getOrDefault(m.getUserId(), "匿名")));
        return list;
    }

    @Override
    public IPage<BookReviewVO> adminPage(String keyword, int page, int size) {
        Page<BookReviewVO> pager = new Page<>(Math.max(page, 1), size < 1 ? 10 : Math.min(size, 100));
        IPage<BookReviewVO> result = reviewMapper.selectAdminReviewPage(pager, keyword);
        fillUsers(result.getRecords());
        return result;
    }

    @Override
    public IPage<BookMessageVO> adminMessagePage(String keyword, int page, int size) {
        Page<BookMessageVO> pager = new Page<>(Math.max(page, 1), size < 1 ? 10 : Math.min(size, 100));
        IPage<BookMessageVO> result = messageMapper.selectAdminMessagePage(pager, keyword);
        List<BookMessageVO> records = result.getRecords();
        if (records != null && !records.isEmpty()) {
            Map<Long, String> names = namesOf(records.stream().map(BookMessageVO::getUserId)
                    .filter(Objects::nonNull).collect(Collectors.toSet()));
            records.forEach(m -> m.setUserName(names.getOrDefault(m.getUserId(), "匿名")));
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long reviewId, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("状态参数不合法");
        }
        int rows = reviewMapper.update(null, new LambdaUpdateWrapper<BookReview>()
                .eq(BookReview::getId, reviewId)
                .set(BookReview::getStatus, status));
        if (rows == 0) {
            throw new BizException("书评不存在");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeMessageStatus(Long messageId, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("状态参数不合法");
        }
        int rows = messageMapper.update(null, new LambdaUpdateWrapper<BookMessage>()
                .eq(BookMessage::getId, messageId)
                .set(BookMessage::getStatus, status));
        if (rows == 0) {
            throw new BizException("留言不存在");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adminRemoveMessage(Long messageId) {
        int rows = messageMapper.update(null, new LambdaUpdateWrapper<BookMessage>()
                .eq(BookMessage::getId, messageId)
                .set(BookMessage::getDeleted, 1));
        if (rows == 0) {
            throw new BizException("留言不存在");
        }
    }

    private void fillUsers(List<BookReviewVO> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        Map<Long, SysUser> users = usersOf(records.stream().map(BookReviewVO::getUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        records.forEach(r -> {
            SysUser user = users.get(r.getUserId());
            r.setUserName(user == null ? "匿名" : displayName(user));
            r.setUserAvatar(user == null ? null : user.getAvatarPath());
        });
    }

    private Map<Long, String> namesOf(Set<Long> userIds) {
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return sysUserMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, this::displayName, (a, b) -> a));
    }

    private Map<Long, SysUser> usersOf(Set<Long> userIds) {
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return sysUserMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, user -> user, (a, b) -> a));
    }

    private String displayName(SysUser user) {
        return StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername();
    }
}
