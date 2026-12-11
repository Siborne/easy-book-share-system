package com.example.bookshare.mq;

import com.example.bookshare.config.RabbitConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 统一消息发送入口。MQ 不可用时只记录日志，不阻断主业务事务（NFR-R3 降级）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessageProducer {

    private final RabbitTemplate rabbitTemplate;

    public void sendApply(Long recordId, Long ownerId) {
        send(RabbitConfig.BOOK_EXCHANGE, RabbitConfig.APPLY_KEY,
                new MessageEnvelope(newId(), recordId, ownerId, null));
    }

    public void sendAudit(Long recordId, Long borrowerId) {
        send(RabbitConfig.BOOK_EXCHANGE, RabbitConfig.AUDIT_KEY,
                new MessageEnvelope(newId(), recordId, borrowerId, null));
    }

    public void sendOverdue(Long recordId, Long userId) {
        send(RabbitConfig.BOOK_EXCHANGE, RabbitConfig.AUDIT_KEY,
                new MessageEnvelope(newId(), recordId, userId, null));
    }

    public void sendView(Long bookId) {
        send(RabbitConfig.BOOK_EXCHANGE, RabbitConfig.VIEW_KEY,
                new MessageEnvelope(newId(), bookId, null, null));
    }

    /**
     * 发送延迟消息，到期后由 broker 转发到逾期队列。
     *
     * @param recordId 借阅记录主键
     * @param ownerId  所有者主键
     * @param delayMs  延迟毫秒数
     */
    public void sendDelay(Long recordId, Long ownerId, long delayMs) {
        MessagePostProcessor ttl = message -> {
            message.getMessageProperties().setExpiration(Long.toString(Math.max(delayMs, 0L)));
            return message;
        };
        send(RabbitConfig.DELAY_EXCHANGE, RabbitConfig.DELAY_KEY,
                new MessageEnvelope(newId(), recordId, ownerId, null), ttl);
    }

    private void send(String exchange, String routingKey, MessageEnvelope envelope) {
        send(exchange, routingKey, envelope, null);
    }

    private void send(String exchange, String routingKey, MessageEnvelope envelope,
                      MessagePostProcessor processor) {
        try {
            if (processor == null) {
                rabbitTemplate.convertAndSend(exchange, routingKey, envelope);
            } else {
                rabbitTemplate.convertAndSend(exchange, routingKey, envelope, processor);
            }
        } catch (RuntimeException e) {
            log.error("MQ 发送失败，已降级: exchange={}, routingKey={}, bizId={}",
                    exchange, routingKey, envelope.getBizId(), e);
        }
    }

    private String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
