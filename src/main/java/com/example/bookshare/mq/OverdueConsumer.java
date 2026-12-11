package com.example.bookshare.mq;

import com.example.bookshare.common.RedisKeys;
import com.example.bookshare.common.enums.BookMode;
import com.example.bookshare.common.enums.BorrowStatus;
import com.example.bookshare.common.enums.MessageType;
import com.example.bookshare.config.RabbitConfig;
import com.example.bookshare.mapper.BookMapper;
import com.example.bookshare.mapper.BorrowRecordMapper;
import com.example.bookshare.model.entity.Book;
import com.example.bookshare.model.entity.BorrowRecord;
import com.example.bookshare.service.MessageService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 逾期消费：延迟消息到期后把仍处于借出中的记录置为逾期，并通知双方（T-905/T-713）。
 *
 * <p>重复投递时状态条件更新会返回 0 行，直接跳过；漂流记录不参与逾期（Q-04）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OverdueConsumer {

    private static final Duration IDEMPOTENT_TTL = Duration.ofHours(24);

    private final BorrowRecordMapper borrowRecordMapper;
    private final BookMapper bookMapper;
    private final MessageService messageService;
    private final StringRedisTemplate stringRedisTemplate;

    @RabbitListener(queues = RabbitConfig.OVERDUE_QUEUE)
    public void onOverdue(MessageEnvelope envelope) {
        String key = RedisKeys.messageIdem(envelope.getMessageId());
        Boolean first = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", IDEMPOTENT_TTL);
        if (!Boolean.TRUE.equals(first)) {
            return;
        }
        BorrowRecord record = borrowRecordMapper.selectById(envelope.getBizId());
        if (record == null || !Integer.valueOf(BookMode.BORROW.getCode()).equals(record.getMode())) {
            return;
        }
        int rows = borrowRecordMapper.update(null, new LambdaUpdateWrapper<BorrowRecord>()
                .eq(BorrowRecord::getId, record.getId())
                .eq(BorrowRecord::getStatus, BorrowStatus.LENT.getCode())
                .set(BorrowRecord::getStatus, BorrowStatus.OVERDUE.getCode())
                .set(BorrowRecord::getOverdueFlag, 1));
        if (rows == 0) {
            return;
        }
        Book book = bookMapper.selectById(record.getBookId());
        String bookTitle = book == null ? "图书" : book.getTitle();
        messageService.send(envelope.getMessageId() + ":borrower", record.getBorrowerId(),
                MessageType.OVERDUE.getCode(), record.getId(),
                "借阅已逾期", "《" + bookTitle + "》已逾期，请尽快归还。");
        messageService.send(envelope.getMessageId() + ":owner", record.getOwnerId(),
                MessageType.OVERDUE.getCode(), record.getId(),
                "借出图书已逾期", "你借出的《" + bookTitle + "》已逾期，可联系借阅者或强制关闭。");
        log.info("逾期处理完成: recordId={}", record.getId());
    }
}
