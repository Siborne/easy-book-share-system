package com.example.bookshare.mq;

import com.example.bookshare.common.enums.MessageType;
import com.example.bookshare.config.RabbitConfig;
import com.example.bookshare.model.entity.Book;
import com.example.bookshare.model.entity.BorrowRecord;
import com.example.bookshare.model.entity.SysUser;
import com.example.bookshare.mapper.BookMapper;
import com.example.bookshare.mapper.BorrowRecordMapper;
import com.example.bookshare.mapper.SysUserMapper;
import com.example.bookshare.service.MessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 借阅申请通知：给图书所有者写一条站内信（T-902）。
 */
@Component
@RequiredArgsConstructor
public class BorrowApplyConsumer {

    private final BorrowRecordMapper borrowRecordMapper;
    private final BookMapper bookMapper;
    private final SysUserMapper sysUserMapper;
    private final MessageService messageService;

    @RabbitListener(queues = RabbitConfig.APPLY_QUEUE)
    public void onApply(MessageEnvelope envelope) {
        BorrowRecord record = borrowRecordMapper.selectById(envelope.getBizId());
        if (record == null) {
            return;
        }
        Book book = bookMapper.selectById(record.getBookId());
        SysUser borrower = sysUserMapper.selectById(record.getBorrowerId());
        String bookTitle = book == null ? "图书" : book.getTitle();
        String borrowerName = displayName(borrower);
        messageService.send(envelope.getMessageId(), record.getOwnerId(),
                MessageType.BORROW_APPLY.getCode(), record.getId(),
                "收到新的借阅申请",
                borrowerName + " 申请借阅《" + bookTitle + "》，请及时处理。");
    }

    private String displayName(SysUser user) {
        if (user == null) {
            return "用户";
        }
        return StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername();
    }
}
