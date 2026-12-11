package com.example.bookshare.task;

import com.example.bookshare.common.RedisKeys;
import com.example.bookshare.mapper.BookMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 浏览量定时回写：每 5 分钟把 {@code book:view:*} 增量批量落库（T-1005）。
 *
 * <p>MQ 消费端已做实时落库，这里兜底 broker 不可用或消息丢失时滞留在 Redis 的增量。
 * 取增量与删键不在一个事务里，宁可少计也不重复累加。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ViewCountSyncTask {

    private static final int BATCH_SIZE = 200;

    private final StringRedisTemplate stringRedisTemplate;
    private final BookMapper bookMapper;

    @Scheduled(fixedDelayString = "${book.view.sync-interval-ms:300000}",
            initialDelayString = "${book.view.sync-initial-delay-ms:60000}")
    public void sync() {
        List<String> keys = new ArrayList<>();
        try (Cursor<String> cursor = stringRedisTemplate.scan(
                ScanOptions.scanOptions().match(RedisKeys.BOOK_VIEW + "*").count(BATCH_SIZE).build())) {
            while (cursor.hasNext() && keys.size() < BATCH_SIZE) {
                keys.add(cursor.next());
            }
        } catch (RuntimeException e) {
            log.warn("浏览量回写扫描失败，等待下轮: {}", e.getMessage());
            return;
        }
        for (String key : keys) {
            flush(key);
        }
    }

    private void flush(String key) {
        String delta = stringRedisTemplate.opsForValue().getAndDelete(key);
        if (delta == null) {
            return;
        }
        long increment;
        try {
            increment = Long.parseLong(delta);
        } catch (NumberFormatException e) {
            stringRedisTemplate.delete(key);
            return;
        }
        if (increment <= 0) {
            return;
        }
        Long bookId = parseBookId(key);
        if (bookId == null) {
            return;
        }
        bookMapper.incrViewCount(bookId, increment);
    }

    private Long parseBookId(String key) {
        try {
            return Long.valueOf(key.substring(RedisKeys.BOOK_VIEW.length()));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
