package com.example.bookshare.service.impl;

import com.example.bookshare.common.RedisKeys;
import com.example.bookshare.model.vo.HomeIndexVO;
import com.example.bookshare.service.HomeCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 首页聚合缓存：公告 + 热门 + 最新共用 5 分钟 TTL（T-1004）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HomeCacheServiceImpl implements HomeCacheService {

    private static final Duration HOME_TTL = Duration.ofMinutes(5);

    private final RedisTemplate<String, Object> redisTemplate;

    @Override
    public HomeIndexVO get(Supplier<HomeIndexVO> loader) {
        try {
            Object cached = redisTemplate.opsForValue().get(RedisKeys.HOME_INDEX);
            if (cached instanceof HomeIndexVO) {
                return (HomeIndexVO) cached;
            }
        } catch (RuntimeException e) {
            log.warn("首页缓存读取失败，降级查库: {}", e.getMessage());
        }
        HomeIndexVO value = loader.get();
        try {
            redisTemplate.opsForValue().set(RedisKeys.HOME_INDEX, value, HOME_TTL);
        } catch (RuntimeException e) {
            log.warn("首页缓存写入失败，忽略: {}", e.getMessage());
        }
        return value;
    }

    @Override
    public void evict() {
        try {
            redisTemplate.delete(RedisKeys.HOME_INDEX);
        } catch (RuntimeException e) {
            log.warn("首页缓存清理失败，等待 TTL 过期: {}", e.getMessage());
        }
    }
}
