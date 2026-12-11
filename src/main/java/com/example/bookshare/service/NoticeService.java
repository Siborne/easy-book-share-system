package com.example.bookshare.service;

import com.example.bookshare.model.entity.Notice;

import java.util.List;

/**
 * 公告业务契约。
 */
public interface NoticeService {

    /**
     * 查询前台展示的最新公告，置顶优先。
     *
     * @param limit 最大条数
     * @return 公告列表
     */
    List<Notice> latest(int limit);
}
