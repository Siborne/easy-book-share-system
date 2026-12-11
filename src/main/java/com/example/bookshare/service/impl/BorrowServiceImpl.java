package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bookshare.common.BizException;
import com.example.bookshare.common.enums.BookMode;
import com.example.bookshare.common.enums.BookStatus;
import com.example.bookshare.common.enums.BorrowStatus;
import com.example.bookshare.common.RedisKeys;
import com.example.bookshare.mapper.BookMapper;
import com.example.bookshare.mapper.BorrowRecordMapper;
import com.example.bookshare.mapper.SysUserMapper;
import com.example.bookshare.model.dto.BorrowApplyDTO;
import com.example.bookshare.model.dto.BorrowQueryDTO;
import com.example.bookshare.model.entity.Book;
import com.example.bookshare.model.entity.BorrowRecord;
import com.example.bookshare.model.entity.SysUser;
import com.example.bookshare.model.vo.BorrowListVO;
import com.example.bookshare.mq.BorrowNotifyPublisher;
import com.example.bookshare.service.BorrowService;
import com.example.bookshare.service.BookCacheService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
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
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class BorrowServiceImpl implements BorrowService {

    /** 申请防重锁时长，对应 FR-BORROW-01 的 10 秒。 */
    private static final Duration APPLY_LOCK_TTL = Duration.ofSeconds(10);

    /** 进行中的记录状态：待审核、借出中、待确认归还、已逾期。 */
    private static final Set<Integer> ACTIVE_STATUS = Set.of(
            BorrowStatus.PENDING.getCode(),
            BorrowStatus.LENT.getCode(),
            BorrowStatus.RETURNING.getCode(),
            BorrowStatus.OVERDUE.getCode());

    private final BorrowRecordMapper borrowRecordMapper;
    private final BookMapper bookMapper;
    private final SysUserMapper sysUserMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final BorrowNotifyPublisher notifyPublisher;
    private final BookCacheService bookCacheService;

    /** 逾期演示分钟数，未配置时为 null（Q-14）。 */
    @Value("${borrow.demo-due-minutes:}")
    private Integer demoDueMinutes;

    @Override
    public Long apply(BorrowApplyDTO dto, Long userId, boolean isAdmin) {
        if (dto == null || dto.getBookId() == null) {
            throw new BizException("请选择图书");
        }
        if (isAdmin) {
            throw new BizException("管理员不参与借阅申请");
        }
        checkApplyable(dto.getBookId(), userId);

        String lockKey = RedisKeys.borrowLock(dto.getBookId(), userId);
        Boolean locked = stringRedisTemplate.opsForValue()
                .setIfAbsent(lockKey, "1", APPLY_LOCK_TTL);
        if (!Boolean.TRUE.equals(locked)) {
            throw new BizException("操作过于频繁，请 10 秒后重试");
        }

        Book book = bookMapper.selectById(dto.getBookId());
        BorrowRecord record = new BorrowRecord();
        record.setBookId(book.getId());
        record.setOwnerId(book.getOwnerId());
        record.setBorrowerId(userId);
        record.setMode(book.getMode());
        record.setStatus(BorrowStatus.PENDING.getCode());
        record.setApplyRemark(StringUtils.hasText(dto.getRemark()) ? dto.getRemark().trim() : null);
        record.setApplyTime(LocalDateTime.now());
        record.setOverdueFlag(0);
        borrowRecordMapper.insert(record);
        notifyPublisher.apply(record.getId(), record.getOwnerId());
        return record.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void audit(Long recordId, boolean pass, String remark, Long userId) {
        BorrowRecord record = requireRecord(recordId);
        requireOwner(record, userId);
        if (!Objects.equals(record.getStatus(), BorrowStatus.PENDING.getCode())) {
            throw new BizException("该申请已处理，请刷新后重试");
        }
        if (!pass && !StringUtils.hasText(remark)) {
            throw new BizException("拒绝时必须填写审核意见");
        }

        int target = pass ? BorrowStatus.LENT.getCode() : BorrowStatus.REJECTED.getCode();
        LambdaUpdateWrapper<BorrowRecord> recordWrapper = new LambdaUpdateWrapper<BorrowRecord>()
                .eq(BorrowRecord::getId, recordId)
                .eq(BorrowRecord::getStatus, BorrowStatus.PENDING.getCode())
                .set(BorrowRecord::getStatus, target)
                .set(BorrowRecord::getAuditRemark, remark)
                .set(BorrowRecord::getApproveTime, LocalDateTime.now());
        if (pass) {
            recordWrapper.set(BorrowRecord::getDueTime, dueTimeOf(record));
        }
        if (borrowRecordMapper.update(null, recordWrapper) == 0) {
            throw new BizException("该申请已处理，请刷新后重试");
        }

        if (pass) {
            LambdaUpdateWrapper<Book> bookWrapper = new LambdaUpdateWrapper<Book>()
                    .eq(Book::getId, record.getBookId())
                    .eq(Book::getStatus, BookStatus.AVAILABLE.getCode())
                    .set(Book::getStatus, BookStatus.LENT.getCode());
            if (bookMapper.update(null, bookWrapper) == 0) {
                throw new BizException("该图书状态已变更，无法通过申请");
            }
            scheduleOverdue(recordId, record.getOwnerId());
            bookCacheService.evictBook(record.getBookId());
        }
        notifyPublisher.audit(recordId, record.getBorrowerId(), pass ? "pass" : "reject");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long recordId, Long userId) {
        requireRecord(recordId);
        int rows = borrowRecordMapper.update(null, new LambdaUpdateWrapper<BorrowRecord>()
                .eq(BorrowRecord::getId, recordId)
                .eq(BorrowRecord::getBorrowerId, userId)
                .eq(BorrowRecord::getStatus, BorrowStatus.PENDING.getCode())
                .set(BorrowRecord::getStatus, BorrowStatus.CANCELED.getCode()));
        if (rows == 0) {
            throw new BizException("只有待审核的申请才能取消");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnApply(Long recordId, Long userId) {
        requireRecord(recordId);
        int rows = borrowRecordMapper.update(null, new LambdaUpdateWrapper<BorrowRecord>()
                .eq(BorrowRecord::getId, recordId)
                .eq(BorrowRecord::getBorrowerId, userId)
                .in(BorrowRecord::getStatus, BorrowStatus.LENT.getCode(), BorrowStatus.OVERDUE.getCode())
                .set(BorrowRecord::getStatus, BorrowStatus.RETURNING.getCode())
                .set(BorrowRecord::getReturnApplyTime, LocalDateTime.now()));
        if (rows == 0) {
            throw new BizException("当前状态不支持提交归还");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmReturn(Long recordId, Long userId) {
        BorrowRecord record = requireRecord(recordId);
        requireOwner(record, userId);
        int rows = borrowRecordMapper.update(null, new LambdaUpdateWrapper<BorrowRecord>()
                .eq(BorrowRecord::getId, recordId)
                .eq(BorrowRecord::getStatus, BorrowStatus.RETURNING.getCode())
                .set(BorrowRecord::getStatus, BorrowStatus.FINISHED.getCode())
                .set(BorrowRecord::getReturnTime, LocalDateTime.now()));
        if (rows == 0) {
            throw new BizException("该记录状态已变更，请刷新后重试");
        }
        releaseBook(record.getBookId());
        bookCacheService.evictBook(record.getBookId());
        notifyPublisher.audit(recordId, record.getBorrowerId(), "returned");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectReturn(Long recordId, String remark, Long userId) {
        BorrowRecord record = requireRecord(recordId);
        requireOwner(record, userId);
        if (!StringUtils.hasText(remark)) {
            throw new BizException("驳回时必须填写原因");
        }
        int rows = borrowRecordMapper.update(null, new LambdaUpdateWrapper<BorrowRecord>()
                .eq(BorrowRecord::getId, recordId)
                .eq(BorrowRecord::getStatus, BorrowStatus.RETURNING.getCode())
                .set(BorrowRecord::getStatus,
                        record.getOverdueFlag() != null && record.getOverdueFlag() == 1
                                ? BorrowStatus.OVERDUE.getCode() : BorrowStatus.LENT.getCode())
                .set(BorrowRecord::getAuditRemark, remark)
                .set(BorrowRecord::getReturnApplyTime, null));
        if (rows == 0) {
            throw new BizException("该记录状态已变更，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmDrift(Long recordId, Long userId) {
        BorrowRecord record = requireRecord(recordId);
        if (!Objects.equals(record.getBorrowerId(), userId)) {
            throw new BizException("只有接收方才能确认收到");
        }
        if (!Objects.equals(record.getMode(), BookMode.DRIFT.getCode())) {
            throw new BizException("只有漂流记录才能确认收到");
        }
        int rows = borrowRecordMapper.update(null, new LambdaUpdateWrapper<BorrowRecord>()
                .eq(BorrowRecord::getId, recordId)
                .eq(BorrowRecord::getStatus, BorrowStatus.LENT.getCode())
                .set(BorrowRecord::getStatus, BorrowStatus.FINISHED.getCode())
                .set(BorrowRecord::getReturnTime, LocalDateTime.now()));
        if (rows == 0) {
            throw new BizException("该记录状态已变更，请刷新后重试");
        }
        releaseBook(record.getBookId());
        bookCacheService.evictBook(record.getBookId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void forceClose(Long recordId, String remark) {
        if (!StringUtils.hasText(remark)) {
            throw new BizException("强制关闭必须填写原因");
        }
        BorrowRecord record = requireRecord(recordId);
        int rows = borrowRecordMapper.update(null, new LambdaUpdateWrapper<BorrowRecord>()
                .eq(BorrowRecord::getId, recordId)
                .in(BorrowRecord::getStatus, ACTIVE_STATUS)
                .set(BorrowRecord::getStatus, BorrowStatus.FINISHED.getCode())
                .set(BorrowRecord::getAuditRemark, remark)
                .set(BorrowRecord::getReturnTime, LocalDateTime.now()));
        if (rows == 0) {
            throw new BizException("该记录已终结，无需关闭");
        }
        releaseBook(record.getBookId());
        bookCacheService.evictBook(record.getBookId());
    }

    @Override
    public IPage<BorrowListVO> page(BorrowQueryDTO query) {
        Page<BorrowListVO> page = new Page<>(query.safePage(), query.safeSize());
        IPage<BorrowListVO> result = borrowRecordMapper.selectBorrowPage(page, query);
        List<BorrowListVO> records = result.getRecords();
        if (records == null || records.isEmpty()) {
            return result;
        }
        Set<Long> userIds = records.stream()
                .flatMap(r -> Stream.of(r.getOwnerId(), r.getBorrowerId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> names = userIds.isEmpty()
                ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, this::displayName, (a, b) -> a));
        records.forEach(r -> {
            r.setOwnerName(names.get(r.getOwnerId()));
            r.setBorrowerName(names.get(r.getBorrowerId()));
            r.setStatusName(BorrowStatus.descOf(r.getStatus()));
        });
        return result;
    }

    @Override
    public BorrowRecord requireRecord(Long recordId) {
        if (recordId == null) {
            throw new BizException("记录不存在");
        }
        BorrowRecord record = borrowRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BizException("记录不存在");
        }
        return record;
    }

    /**
     * 申请校验的统一入口，BR-01/02/03 三条规则集中在此（T-703）。
     */
    private void checkApplyable(Long bookId, Long userId) {
        Book book = bookMapper.selectById(bookId);
        if (book == null) {
            throw new BizException("图书不存在");
        }
        if (Objects.equals(book.getOwnerId(), userId)) {
            throw new BizException("不能申请自己发布的图书");
        }
        if (!Objects.equals(book.getStatus(), BookStatus.AVAILABLE.getCode())) {
            throw new BizException("该图书当前不可申请");
        }
        Long active = borrowRecordMapper.selectCount(new LambdaQueryWrapper<BorrowRecord>()
                .eq(BorrowRecord::getBookId, bookId)
                .in(BorrowRecord::getStatus, ACTIVE_STATUS));
        if (active != null && active > 0) {
            throw new BizException("该图书已被申请");
        }
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null || !Objects.equals(user.getStatus(), 1)) {
            throw new BizException("账号状态异常，无法申请");
        }
    }

    private LocalDateTime dueTimeOf(BorrowRecord record) {
        if (Objects.equals(record.getMode(), BookMode.DRIFT.getCode())) {
            return null;
        }
        Book book = bookMapper.selectById(record.getBookId());
        int days = book.getBorrowDays() == null ? 30 : book.getBorrowDays();
        if (demoDueMinutes != null && demoDueMinutes > 0) {
            return LocalDateTime.now().plusMinutes(demoDueMinutes);
        }
        return LocalDateTime.now().plusDays(days);
    }

    /**
     * 借阅通过后投递延迟消息，到期由 broker 转进逾期队列。
     */
    private void scheduleOverdue(Long recordId, Long ownerId) {
        if (demoDueMinutes == null || demoDueMinutes <= 0) {
            return;
        }
        long delayMs = Duration.ofMinutes(demoDueMinutes).toMillis();
        notifyPublisher.overdue(recordId, ownerId, delayMs);
    }

    private void releaseBook(Long bookId) {
        int rows = bookMapper.update(null, new LambdaUpdateWrapper<Book>()
                .eq(Book::getId, bookId)
                .eq(Book::getStatus, BookStatus.LENT.getCode())
                .set(Book::getStatus, BookStatus.AVAILABLE.getCode()));
        if (rows == 0) {
            throw new BizException("该图书状态已变更，请刷新后重试");
        }
    }

    private void requireOwner(BorrowRecord record, Long userId) {
        if (!Objects.equals(record.getOwnerId(), userId)) {
            throw new BizException("无权操作他人的图书借阅");
        }
    }

    private String displayName(SysUser user) {
        return StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername();
    }
}
