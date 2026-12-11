package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bookshare.common.RedisKeys;
import com.example.bookshare.model.dto.BookQueryDTO;
import com.example.bookshare.model.vo.BookListVO;
import com.example.bookshare.model.vo.BookPageCacheVO;
import com.example.bookshare.service.BookListCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 列表缓存实现：key 带版本号，写操作只递增版本即可整体失效（T-1003）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookListCacheServiceImpl implements BookListCacheService {

    /** 基准 TTL 3 分钟，实际取 3min±60s 抖动，避免同一时刻集体过期。 */
    private static final int BASE_TTL_SECONDS = 180;
    private static final int JITTER_SECONDS = 60;
    private static final Duration REBUILD_LOCK_TTL = Duration.ofSeconds(10);
    private static final int CACHEABLE_MAX_PAGE = 3;

    private final RedisTemplate<String, Object> redisTemplate;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public IPage<BookListVO> get(BookQueryDTO query) {
        if (!cacheable(query)) {
            return null;
        }
        try {
            Object cached = redisTemplate.opsForValue().get(cacheKey(query));
            if (cached instanceof BookPageCacheVO) {
                return toPage((BookPageCacheVO) cached, query);
            }
        } catch (RuntimeException e) {
            log.warn("列表缓存读取失败，降级查库: {}", e.getMessage());
        }
        return null;
    }

    @Override
    public void put(BookQueryDTO query, IPage<BookListVO> page) {
        if (!cacheable(query) || page == null) {
            return;
        }
        String key = cacheKey(query);
        try {
            Boolean locked = stringRedisTemplate.opsForValue()
                    .setIfAbsent(RedisKeys.bookListRebuildLock(key), "1", REBUILD_LOCK_TTL);
            if (!Boolean.TRUE.equals(locked)) {
                return;
            }
            BookPageCacheVO value = new BookPageCacheVO();
            value.setRecords(page.getRecords());
            value.setTotal(page.getTotal());
            value.setCurrent(page.getCurrent());
            value.setSize(page.getSize());
            redisTemplate.opsForValue().set(key, value, ttl());
        } catch (RuntimeException e) {
            log.warn("列表缓存写入失败，忽略: {}", e.getMessage());
        }
    }

    @Override
    public void bumpVersion() {
        try {
            stringRedisTemplate.opsForValue().increment(RedisKeys.BOOK_LIST_VERSION);
        } catch (RuntimeException e) {
            log.warn("列表版本号递增失败，旧缓存依赖 TTL 过期: {}", e.getMessage());
        }
    }

    private IPage<BookListVO> toPage(BookPageCacheVO cached, BookQueryDTO query) {
        Page<BookListVO> page = new Page<>(query.safePage(), query.safeSize(), cached.getTotal());
        page.setRecords(cached.getRecords());
        return page;
    }

    private boolean cacheable(BookQueryDTO query) {
        return query != null
                && query.getOwnerId() == null
                && query.getStatus() != null
                && query.safePage() <= CACHEABLE_MAX_PAGE
                && query.safeSize() <= 50;
    }

    private String cacheKey(BookQueryDTO query) {
        String version = "0";
        try {
            String cachedVersion = stringRedisTemplate.opsForValue().get(RedisKeys.BOOK_LIST_VERSION);
            if (cachedVersion != null) {
                version = cachedVersion;
            }
        } catch (RuntimeException e) {
            log.warn("列表版本号读取失败，按 0 处理: {}", e.getMessage());
        }
        StringBuilder sb = new StringBuilder();
        sb.append("p").append(query.safePage())
                .append("-s").append(query.safeSize())
                .append("-st").append(query.getStatus())
                .append("-so").append(query.safeSort());
        if (query.getCategoryId() != null) {
            sb.append("-c").append(query.getCategoryId());
        }
        if (query.getMode() != null) {
            sb.append("-m").append(query.getMode());
        }
        if (query.getKeyword() != null && !query.getKeyword().trim().isEmpty()) {
            sb.append("-k").append(Integer.toHexString(query.getKeyword().trim().hashCode()));
        }
        return RedisKeys.bookListCache(version, sb.toString());
    }

    private Duration ttl() {
        int seconds = BASE_TTL_SECONDS
                + ThreadLocalRandom.current().nextInt(-JITTER_SECONDS, JITTER_SECONDS + 1);
        return Duration.ofSeconds(Math.max(seconds, 30));
    }
}
