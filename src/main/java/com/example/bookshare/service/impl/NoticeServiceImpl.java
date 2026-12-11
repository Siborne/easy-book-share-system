package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bookshare.common.BizException;
import com.example.bookshare.common.RedisKeys;
import com.example.bookshare.mapper.NoticeMapper;
import com.example.bookshare.model.dto.NoticeQueryDTO;
import com.example.bookshare.model.dto.NoticeSaveDTO;
import com.example.bookshare.model.entity.Notice;
import com.example.bookshare.service.HomeCacheService;
import com.example.bookshare.service.NoticeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class NoticeServiceImpl implements NoticeService {

    /** 前台公告列表缓存 TTL 5 分钟（T-1004）。 */
    private static final Duration NOTICE_TTL = Duration.ofMinutes(5);

    private final NoticeMapper noticeMapper;
    private final RedisTemplate<String, Object> redisTemplate;
    private final HomeCacheService homeCacheService;

    @Override
    @SuppressWarnings("unchecked")
    public List<Notice> latest(int limit) {
        int size = limit <= 0 ? 5 : Math.min(limit, 50);
        String key = RedisKeys.noticeFront(size);
        try {
            Object cached = redisTemplate.opsForValue().get(key);
            if (cached instanceof List) {
                return (List<Notice>) cached;
            }
        } catch (RuntimeException e) {
            log.warn("公告缓存读取失败，降级查库: {}", e.getMessage());
        }
        List<Notice> list = noticeMapper.selectPage(new Page<>(1, size),
                new LambdaQueryWrapper<Notice>()
                        .eq(Notice::getStatus, 1)
                        .orderByDesc(Notice::getTopFlag)
                        .orderByDesc(Notice::getCreateTime)).getRecords();
        try {
            redisTemplate.opsForValue().set(key, list, NOTICE_TTL);
        } catch (RuntimeException e) {
            log.warn("公告缓存写入失败，忽略: {}", e.getMessage());
        }
        return list;
    }

    @Override
    public IPage<Notice> page(NoticeQueryDTO query) {
        LambdaQueryWrapper<Notice> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.like(Notice::getTitle, query.getKeyword());
        }
        if (query.getStatus() != null) {
            wrapper.eq(Notice::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(Notice::getTopFlag)
                .orderByDesc(Notice::getCreateTime);
        return noticeMapper.selectPage(
                new Page<>(query.safePage(), query.safeSize()), wrapper);
    }

    @Override
    public Notice detail(Long id) {
        if (id == null) {
            throw new BizException("公告不存在");
        }
        Notice notice = noticeMapper.selectById(id);
        if (notice == null || !Integer.valueOf(1).equals(notice.getStatus())) {
            throw new BizException("公告不存在或已下线");
        }
        return notice;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(NoticeSaveDTO dto, Long adminId) {
        if (!StringUtils.hasText(dto.getTitle())) {
            throw new BizException("公告标题不能为空");
        }
        Notice notice = new Notice();
        notice.setTitle(dto.getTitle().trim());
        notice.setContent(dto.getContent());
        notice.setTopFlag(dto.getTopFlag() == null ? 0 : dto.getTopFlag());
        notice.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        if (dto.getId() == null) {
            notice.setAdminId(adminId);
            noticeMapper.insert(notice);
        } else {
            notice.setId(dto.getId());
            noticeMapper.updateById(notice);
        }
        evictFrontCache();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        if (noticeMapper.deleteById(id) == 0) {
            throw new BizException("公告不存在");
        }
        evictFrontCache();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("状态参数不合法");
        }
        Notice notice = new Notice();
        notice.setId(id);
        notice.setStatus(status);
        if (noticeMapper.updateById(notice) == 0) {
            throw new BizException("公告不存在");
        }
        evictFrontCache();
    }

    private void evictFrontCache() {
        homeCacheService.evict();
        try {
            List<String> keys = new ArrayList<>();
            ScanOptions options = ScanOptions.scanOptions()
                    .match(RedisKeys.NOTICE_FRONT + "*")
                    .count(100)
                    .build();
            try (Cursor<String> cursor = redisTemplate.scan(options)) {
                while (cursor.hasNext()) {
                    keys.add(cursor.next());
                }
            }
            if (!keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        } catch (RuntimeException e) {
            log.warn("公告缓存清理失败，等待 TTL 过期: {}", e.getMessage());
        }
    }
}
