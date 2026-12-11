package com.example.bookshare.service.impl;

import com.example.bookshare.common.RedisKeys;
import com.example.bookshare.mq.MessageProducer;
import com.example.bookshare.service.BookViewService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * 浏览量实现：INCR 在 Redis 累加，MQ 消费端原子落库（T-807）。
 * Redis 不可用时只记录日志，详情页照常返回（NFR-R3）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookViewServiceImpl implements BookViewService {

    private final StringRedisTemplate stringRedisTemplate;
    private final MessageProducer messageProducer;

    @Override
    public void record(Long bookId) {
        if (bookId == null) {
            return;
        }
        try {
            stringRedisTemplate.opsForValue().increment(RedisKeys.bookView(bookId));
            bumpHotRank(bookId, 1);
            messageProducer.sendView(bookId);
        } catch (RuntimeException e) {
            log.warn("浏览量计数失败，已降级: bookId={}", bookId, e);
        }
    }

    @Override
    public void bumpHotRank(Long bookId, int delta) {
        if (bookId == null || delta == 0) {
            return;
        }
        try {
            stringRedisTemplate.opsForZSet()
                    .incrementScore(RedisKeys.BOOK_HOT_RANK, bookId.toString(), delta);
        } catch (RuntimeException e) {
            log.warn("热门榜更新失败，已降级: bookId={}", bookId, e);
        }
    }
}
