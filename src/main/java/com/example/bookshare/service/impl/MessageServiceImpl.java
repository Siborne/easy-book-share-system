package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bookshare.common.RedisKeys;
import com.example.bookshare.mapper.MessageLogMapper;
import com.example.bookshare.model.entity.MessageLog;
import com.example.bookshare.service.MessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

/**
 * 站内信实现。幂等靠 uk_message_id 兜底，Redis 只做未读数缓存与消费去重。
 */
@Service
@RequiredArgsConstructor
public class MessageServiceImpl implements MessageService {

    private static final Duration UNREAD_TTL = Duration.ofHours(24);

    private final MessageLogMapper messageLogMapper;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean send(String messageId, Long userId, String type, Long bizId,
                        String title, String content) {
        if (messageId == null || userId == null) {
            return false;
        }
        Long exists = messageLogMapper.selectCount(new LambdaQueryWrapper<MessageLog>()
                .eq(MessageLog::getMessageId, messageId));
        if (exists != null && exists > 0) {
            return false;
        }
        MessageLog log = new MessageLog();
        log.setMessageId(messageId);
        log.setUserId(userId);
        log.setType(type);
        log.setBizId(bizId);
        log.setTitle(title);
        log.setContent(content);
        log.setReadFlag(0);
        try {
            messageLogMapper.insert(log);
        } catch (DuplicateKeyException e) {
            return false;
        }
        incrementUnread(userId);
        return true;
    }

    @Override
    public IPage<MessageLog> page(Long userId, int page, int size, boolean unread) {
        LambdaQueryWrapper<MessageLog> wrapper = new LambdaQueryWrapper<MessageLog>()
                .eq(MessageLog::getUserId, userId)
                .eq(unread, MessageLog::getReadFlag, 0)
                .orderByDesc(MessageLog::getCreateTime)
                .orderByDesc(MessageLog::getId);
        return messageLogMapper.selectPage(new Page<>(Math.max(page, 1), Math.min(size, 100)), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean markRead(Long messageId, Long userId) {
        int rows = messageLogMapper.update(null, new LambdaUpdateWrapper<MessageLog>()
                .eq(MessageLog::getId, messageId)
                .eq(MessageLog::getUserId, userId)
                .eq(MessageLog::getReadFlag, 0)
                .set(MessageLog::getReadFlag, 1));
        if (rows > 0) {
            decrementUnread(userId);
        }
        return rows > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int markAllRead(Long userId) {
        int rows = messageLogMapper.update(null, new LambdaUpdateWrapper<MessageLog>()
                .eq(MessageLog::getUserId, userId)
                .eq(MessageLog::getReadFlag, 0)
                .set(MessageLog::getReadFlag, 1));
        decrementUnread(userId, rows);
        return rows;
    }

    @Override
    public long unreadCount(Long userId) {
        String key = RedisKeys.userUnread(userId);
        try {
            String cached = stringRedisTemplate.opsForValue().get(key);
            if (cached != null) {
                try {
                    return Long.parseLong(cached);
                } catch (NumberFormatException ignored) {
                    stringRedisTemplate.delete(key);
                }
            }
        } catch (RuntimeException e) {
            return countFromDb(userId);
        }
        long value = countFromDb(userId);
        try {
            stringRedisTemplate.opsForValue().set(key, Long.toString(value), UNREAD_TTL);
        } catch (RuntimeException e) {
            // 缓存不可用时仍返回库里的真实值
        }
        return value;
    }

    private long countFromDb(Long userId) {
        Long count = messageLogMapper.selectCount(new LambdaQueryWrapper<MessageLog>()
                .eq(MessageLog::getUserId, userId)
                .eq(MessageLog::getReadFlag, 0));
        return count == null ? 0L : count;
    }

    /**
     * 新消息 +1。缓存不存在时不创建，避免把局部增量误当成全量未读数。
     */
    private void incrementUnread(Long userId) {
        try {
            String key = RedisKeys.userUnread(userId);
            if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(key))) {
                stringRedisTemplate.opsForValue().increment(key);
            }
        } catch (RuntimeException e) {
            // 缓存失败由下次读取重建
        }
    }

    private void decrementUnread(Long userId) {
        decrementUnread(userId, 1);
    }

    private void decrementUnread(Long userId, int delta) {
        if (delta <= 0) {
            return;
        }
        try {
            String key = RedisKeys.userUnread(userId);
            String cached = stringRedisTemplate.opsForValue().get(key);
            if (cached == null) {
                return;
            }
            long remaining = Math.max(0L, Long.parseLong(cached) - delta);
            stringRedisTemplate.opsForValue().set(key, Long.toString(remaining), UNREAD_TTL);
        } catch (RuntimeException e) {
            // 解析失败或缓存不可用时删键，下次读取从库重建
            try {
                stringRedisTemplate.delete(RedisKeys.userUnread(userId));
            } catch (RuntimeException ignored) {
                // 忽略：库仍是唯一事实来源
            }
        }
    }
}
