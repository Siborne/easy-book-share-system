package com.example.bookshare.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.bookshare.common.enums.BookMode;
import com.example.bookshare.common.enums.BorrowStatus;
import com.example.bookshare.common.enums.MessageType;
import com.example.bookshare.mapper.BookMapper;
import com.example.bookshare.mapper.BorrowRecordMapper;
import com.example.bookshare.model.entity.Book;
import com.example.bookshare.model.entity.BorrowRecord;
import com.example.bookshare.service.MessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 逾期兜底扫描（T-713）：每日扫描已过应还时间且仍处于借出中的记录。
 *
 * <p>延迟消息可能因 broker 不可用或消息丢失而缺席，这里按库补一次状态流转。
 * 状态更新使用条件更新，重复扫描不会重复通知；站内信 messageId 带应还时间，
 * 同一借阅记录的同一次逾期只落一条。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OverdueScanTask {

    private static final int BATCH_SIZE = 200;

    private final BorrowRecordMapper borrowRecordMapper;
    private final BookMapper bookMapper;
    private final MessageService messageService;

    @Scheduled(cron = "${borrow.overdue.scan-cron:0 0 2 * * *}")
    public void scan() {
        List<BorrowRecord> overdue = borrowRecordMapper.selectList(
                new LambdaQueryWrapper<BorrowRecord>()
                        .eq(BorrowRecord::getMode, BookMode.BORROW.getCode())
                        .eq(BorrowRecord::getStatus, BorrowStatus.LENT.getCode())
                        .isNotNull(BorrowRecord::getDueTime)
                        .lt(BorrowRecord::getDueTime, LocalDateTime.now())
                        .last("LIMIT " + BATCH_SIZE));
        if (overdue == null || overdue.isEmpty()) {
            return;
        }
        for (BorrowRecord record : overdue) {
            markOverdue(record);
        }
    }

    private void markOverdue(BorrowRecord record) {
        int rows = borrowRecordMapper.update(null, new LambdaUpdateWrapper<BorrowRecord>()
                .eq(BorrowRecord::getId, record.getId())
                .eq(BorrowRecord::getStatus, BorrowStatus.LENT.getCode())
                .lt(BorrowRecord::getDueTime, LocalDateTime.now())
                .set(BorrowRecord::getStatus, BorrowStatus.OVERDUE.getCode())
                .set(BorrowRecord::getOverdueFlag, 1));
        if (rows == 0) {
            return;
        }
        Book book = bookMapper.selectById(record.getBookId());
        String bookTitle = book == null ? "图书" : book.getTitle();
        String messageId = "overdue-scan:" + record.getId() + ":"
                + record.getDueTime().toLocalDate();
        messageService.send(messageId + ":borrower", record.getBorrowerId(),
                MessageType.OVERDUE.getCode(), record.getId(),
                "借阅已逾期", "《" + bookTitle + "》已逾期，请尽快归还。");
        messageService.send(messageId + ":owner", record.getOwnerId(),
                MessageType.OVERDUE.getCode(), record.getId(),
                "借出图书已逾期", "你借出的《" + bookTitle + "》已逾期，可联系借阅者或强制关闭。");
        log.info("逾期扫描处理完成: recordId={}", record.getId());
    }
}
