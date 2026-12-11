package com.example.bookshare.mq;

import com.example.bookshare.common.RedisKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;

/**
 * 借阅通知发送器：事务提交后再投递，避免消费端读不到未提交数据。
 *
 * <p>同一记录同一场景用 Redis 键去重 24 小时，保证重复点击审核/归还不会重复发信。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BorrowNotifyPublisher {

    private static final Duration DEDUP_TTL = Duration.ofHours(24);

    private final MessageProducer messageProducer;
    private final StringRedisTemplate stringRedisTemplate;

    public void apply(Long recordId, Long ownerId) {
        publish("apply", recordId, () -> messageProducer.sendApply(recordId, ownerId));
    }

    public void audit(Long recordId, Long borrowerId, String scene) {
        publish(scene, recordId, () -> messageProducer.sendAudit(recordId, borrowerId));
    }

    public void overdue(Long recordId, Long ownerId, long delayMs) {
        afterCommit(() -> messageProducer.sendDelay(recordId, ownerId, delayMs));
    }

    private void publish(String scene, Long recordId, Runnable action) {
        String key = RedisKeys.borrowNotify(recordId, scene);
        Boolean first = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", DEDUP_TTL);
        if (!Boolean.TRUE.equals(first)) {
            return;
        }
        afterCommit(action);
    }

    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    action.run();
                } catch (RuntimeException e) {
                    log.error("事务提交后发送 MQ 失败", e);
                }
            }
        });
    }
}
