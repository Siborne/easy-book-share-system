package com.example.bookshare.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.bookshare.common.RedisKeys;
import com.example.bookshare.mapper.BookMapper;
import com.example.bookshare.model.entity.Book;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 热门榜定期校正：以库里的浏览量 + 收藏权重重建 ZSet，修复 Redis 丢数据造成的偏差（T-1005）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HotRankSyncTask {

    private static final int TOP_SIZE = 200;
    private static final String TEMP_KEY = RedisKeys.BOOK_HOT_RANK + ":rebuild";

    private final BookMapper bookMapper;
    private final StringRedisTemplate stringRedisTemplate;

    @Scheduled(fixedDelayString = "${book.hot.sync-interval-ms:1800000}",
            initialDelayString = "${book.hot.sync-initial-delay-ms:120000}")
    public void rebuild() {
        try {
            List<Book> books = bookMapper.selectList(new LambdaQueryWrapper<Book>()
                    .eq(Book::getStatus, 1)
                    .orderByDesc(Book::getViewCount)
                    .last("LIMIT " + TOP_SIZE));
            if (books == null || books.isEmpty()) {
                return;
            }
            stringRedisTemplate.delete(TEMP_KEY);
            for (Book book : books) {
                long score = (book.getViewCount() == null ? 0L : book.getViewCount())
                        + 3L * (book.getFavoriteCount() == null ? 0L : book.getFavoriteCount());
                stringRedisTemplate.opsForZSet().add(TEMP_KEY, book.getId().toString(), score);
            }
            stringRedisTemplate.rename(TEMP_KEY, RedisKeys.BOOK_HOT_RANK);
        } catch (RuntimeException e) {
            log.warn("热门榜校正失败，保留现有 ZSet: {}", e.getMessage());
        }
    }
}
