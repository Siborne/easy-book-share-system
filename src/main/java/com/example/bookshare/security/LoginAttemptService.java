package com.example.bookshare.security;

import com.example.bookshare.common.RedisKeys;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 登录失败计数与锁定（T-407 / FR-AUTH-06）。
 *
 * <p>连续 5 次失败后锁定 15 分钟：第 6 次起即使密码正确也拒绝。
 * 计数键与锁定键分开，锁定键存在期间计数不再累加，避免解锁后立刻再次锁定。
 */
@Component
@RequiredArgsConstructor
public class LoginAttemptService {

    public static final int MAX_FAILURES = 5;
    private static final Duration LOCK_TTL = Duration.ofMinutes(15);

    private final StringRedisTemplate stringRedisTemplate;

    public boolean isLocked(String username) {
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(RedisKeys.loginLock(username)));
    }

    /**
     * 记录一次失败，返回记录后的累计次数。
     */
    public long recordFailure(String username) {
        String key = RedisKeys.loginFail(username);
        Long count = stringRedisTemplate.opsForValue().increment(key);
        stringRedisTemplate.expire(key, LOCK_TTL);
        long failures = count == null ? 1L : count;
        if (failures >= MAX_FAILURES) {
            stringRedisTemplate.opsForValue().set(RedisKeys.loginLock(username), "1", LOCK_TTL);
        }
        return failures;
    }

    public void clear(String username) {
        stringRedisTemplate.delete(RedisKeys.loginFail(username));
        stringRedisTemplate.delete(RedisKeys.loginLock(username));
    }

    public long remainingLockMinutes(String username) {
        Long seconds = stringRedisTemplate.getExpire(RedisKeys.loginLock(username));
        if (seconds == null || seconds <= 0) {
            return 0L;
        }
        return (seconds + 59) / 60;
    }
}
