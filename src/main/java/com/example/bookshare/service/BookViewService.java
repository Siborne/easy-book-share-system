package com.example.bookshare.service;

/**
 * 浏览量统计契约：Redis 计数 + MQ 异步落库。
 */
public interface BookViewService {

    /**
     * 记录一次详情页浏览。Redis 自增后投递消息，落库失败不影响页面。
     *
     * @param bookId 图书主键
     */
    void record(Long bookId);

    /**
     * 维护热门榜权重：浏览 +1、收藏 +3。
     *
     * @param bookId 图书主键
     * @param delta  权重增量
     */
    void bumpHotRank(Long bookId, int delta);
}
