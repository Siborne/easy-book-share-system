package com.example.bookshare.task;

import com.example.bookshare.config.RabbitConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 死信监控（T-906）：只读队列深度并告警，不消费死信。
 *
 * <p>死信保留在 {@code book.dead.queue} 中，可在管理台查看并通过 Shovel 或手工重放；
 * 若在此处监听并 ACK，消息会被立即移出队列，反而失去排查与重放的原始报文。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeadLetterMonitorTask {

    private final AmqpAdmin amqpAdmin;

    @Scheduled(fixedDelayString = "${book.dead.monitor-interval-ms:300000}",
            initialDelayString = "${book.dead.monitor-initial-delay-ms:60000}")
    public void monitor() {
        try {
            QueueInformation info = amqpAdmin.getQueueInfo(RabbitConfig.DEAD_QUEUE);
            if (info != null && info.getMessageCount() > 0) {
                log.error("死信队列存在待处理消息: queue={}, count={}",
                        RabbitConfig.DEAD_QUEUE, info.getMessageCount());
            }
        } catch (RuntimeException e) {
            log.warn("死信队列监控失败，等待下轮: {}", e.getMessage());
        }
    }
}
