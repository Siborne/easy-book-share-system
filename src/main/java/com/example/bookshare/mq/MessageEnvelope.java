package com.example.bookshare.mq;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * MQ 消息统一信封：只带业务主键与最小快照，消费端按主键重新查库。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MessageEnvelope implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 全局唯一消息 ID，用于站内信幂等。 */
    private String messageId;

    /** 业务主键，如 borrow_record.id。 */
    private Long bizId;

    /** 接收人主键。 */
    private Long userId;

    /** 附加文本，如审核意见、书名快照。 */
    private String extra;
}
