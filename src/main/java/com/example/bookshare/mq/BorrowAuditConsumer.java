package com.example.bookshare.mq;

import com.example.bookshare.common.enums.MessageType;
import com.example.bookshare.config.RabbitConfig;
import com.example.bookshare.model.entity.Book;
import com.example.bookshare.model.entity.BorrowRecord;
import com.example.bookshare.mapper.BookMapper;
import com.example.bookshare.mapper.BorrowRecordMapper;
import com.example.bookshare.service.MessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;

/**
 * 审核结果通知：通过、拒绝、归还完成三种场景都通知申请人（T-903）。
 */
@Component
@RequiredArgsConstructor
public class BorrowAuditConsumer {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final BorrowRecordMapper borrowRecordMapper;
    private final BookMapper bookMapper;
    private final MessageService messageService;

    @RabbitListener(queues = RabbitConfig.AUDIT_QUEUE)
    public void onAudit(MessageEnvelope envelope) {
        BorrowRecord record = borrowRecordMapper.selectById(envelope.getBizId());
        if (record == null) {
            return;
        }
        Book book = bookMapper.selectById(record.getBookId());
        String bookTitle = book == null ? "图书" : book.getTitle();
        String title;
        String content;
        switch (record.getStatus()) {
            case 1:
                title = "借阅申请已通过";
                content = "《" + bookTitle + "》的申请已通过"
                        + (record.getDueTime() == null ? "，请与所有者约定交接。"
                        : "，请于 " + DATE.format(record.getDueTime()) + " 前归还。");
                break;
            case 4:
                title = "借阅申请被拒绝";
                content = "《" + bookTitle + "》的申请被拒绝"
                        + (record.getAuditRemark() == null ? "。" : "，原因：" + record.getAuditRemark() + "。");
                break;
            case 3:
                title = "归还已完成";
                content = "《" + bookTitle + "》已确认归还，欢迎去评价本次借阅。";
                break;
            case 6:
                title = "借阅已逾期";
                content = "《" + bookTitle + "》已逾期，请尽快归还。";
                break;
            default:
                return;
        }
        messageService.send(envelope.getMessageId(), record.getBorrowerId(),
                MessageType.BORROW_AUDIT.getCode(), record.getId(), title, content);
    }
}
