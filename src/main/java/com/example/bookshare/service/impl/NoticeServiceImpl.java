package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bookshare.common.BizException;
import com.example.bookshare.mapper.NoticeMapper;
import com.example.bookshare.model.dto.NoticeQueryDTO;
import com.example.bookshare.model.dto.NoticeSaveDTO;
import com.example.bookshare.model.entity.Notice;
import com.example.bookshare.service.NoticeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class NoticeServiceImpl implements NoticeService {

    private final NoticeMapper noticeMapper;

    @Override
    public List<Notice> latest(int limit) {
        int size = limit <= 0 ? 5 : Math.min(limit, 50);
        return noticeMapper.selectPage(new Page<>(1, size),
                new LambdaQueryWrapper<Notice>()
                        .eq(Notice::getStatus, 1)
                        .orderByDesc(Notice::getTopFlag)
                        .orderByDesc(Notice::getCreateTime)).getRecords();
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
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        if (noticeMapper.deleteById(id) == 0) {
            throw new BizException("公告不存在");
        }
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
    }
}
