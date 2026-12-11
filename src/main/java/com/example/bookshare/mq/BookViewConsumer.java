package com.example.bookshare.mq;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.bookshare.common.RedisKeys;
import com.example.bookshare.config.RabbitConfig;
import com.example.bookshare.mapper.BookMapper;
import com.example.bookshare.model.entity.Book;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 浏览量消费：把 Redis 增量落库，不写 message_log（Q-09）。
 */
@Component
@RequiredArgsConstructor
public class BookViewConsumer {

    private final BookMapper bookMapper;
    private final StringRedisTemplate stringRedisTemplate;

    @RabbitListener(queues = RabbitConfig.VIEW_QUEUE)
    public void onView(MessageEnvelope envelope) {
        Long bookId = envelope.getBizId();
        if (bookId == null) {
            return;
        }
        String key = RedisKeys.bookView(bookId);
        String delta = stringRedisTemplate.opsForValue().getAndDelete(key);
        if (delta == null) {
            return;
        }
        long increment;
        try {
            increment = Long.parseLong(delta);
        } catch (NumberFormatException e) {
            return;
        }
        bookMapper.update(null, new LambdaUpdateWrapper<Book>()
                .eq(Book::getId, bookId)
                .setSql("view_count = view_count + " + increment));
    }
}
