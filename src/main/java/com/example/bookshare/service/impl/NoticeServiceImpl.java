package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bookshare.mapper.NoticeMapper;
import com.example.bookshare.model.entity.Notice;
import com.example.bookshare.service.NoticeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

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
}
