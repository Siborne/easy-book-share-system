package com.example.bookshare.service.impl;

import com.example.bookshare.common.BizException;
import com.example.bookshare.common.RedisKeys;
import com.example.bookshare.model.vo.BookDetailVO;
import com.example.bookshare.service.BookCacheService;
import com.example.bookshare.service.BookListCacheService;
import com.example.bookshare.service.HomeCacheService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;

/**
 * 详情缓存实现：空值标记 60 秒防穿透，Redis 异常一律降级查库（T-1001、T-1002）。
 */
@Slf4j
@Service
public class BookCacheServiceImpl implements BookCacheService {

    private static final String NULL_MARK = "__NULL__";
    private static final Duration DETAIL_TTL = Duration.ofMinutes(10);
    private static final Duration NULL_TTL = Duration.ofSeconds(60);
    private static final Duration DOUBLE_DELETE_DELAY = Duration.ofSeconds(10);

    private final RedisTemplate<String, Object> redisTemplate;
    private final BookListCacheService bookListCacheService;
    private final HomeCacheService homeCacheService;
    private final TaskScheduler cacheEvictScheduler;

    public BookCacheServiceImpl(RedisTemplate<String, Object> redisTemplate,
                                BookListCacheService bookListCacheService,
                                HomeCacheService homeCacheService,
                                @Qualifier("cacheEvictScheduler") TaskScheduler cacheEvictScheduler) {
        this.redisTemplate = redisTemplate;
        this.bookListCacheService = bookListCacheService;
        this.homeCacheService = homeCacheService;
        this.cacheEvictScheduler = cacheEvictScheduler;
    }

    @Override
    public BookDetailVO getDetail(Long bookId, Supplier<BookDetailVO> loader) {
        String key = RedisKeys.bookDetail(bookId);
        Object cached = read(key);
        if (NULL_MARK.equals(cached)) {
            throw new BizException("图书不存在");
        }
        if (cached instanceof BookDetailVO) {
            return (BookDetailVO) cached;
        }
        BookDetailVO vo = loader.get();
        if (vo == null) {
            write(key, NULL_MARK, NULL_TTL);
            throw new BizException("图书不存在");
        }
        write(key, vo, DETAIL_TTL);
        return vo;
    }

    @Override
    public void evictBook(Long bookId) {
        if (bookId == null) {
            return;
        }
        String key = RedisKeys.bookDetail(bookId);
        delete(key);
        try {
            cacheEvictScheduler.schedule(() -> delete(key), Instant.now().plus(DOUBLE_DELETE_DELAY));
        } catch (RuntimeException e) {
            log.warn("延迟双删调度失败，仅保留首次删除: bookId={}", bookId, e);
        }
        bookListCacheService.bumpVersion();
        homeCacheService.evict();
    }

    @Override
    public void evictHome() {
        homeCacheService.evict();
    }

    private Object read(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (RuntimeException e) {
            log.warn("详情缓存读取失败，降级查库: key={}", key, e);
            return null;
        }
    }

    private void write(String key, Object value, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(key, value, ttl);
        } catch (RuntimeException e) {
            log.warn("详情缓存写入失败，忽略: key={}", key, e);
        }
    }

    private void delete(String key) {
        try {
            redisTemplate.delete(key);
        } catch (RuntimeException e) {
            log.warn("详情缓存删除失败，等待 TTL 过期: key={}", key, e);
        }
    }
}
