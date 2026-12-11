package com.example.bookshare.service;

import com.example.bookshare.model.vo.HomeIndexVO;

import java.util.function.Supplier;

/**
 * 首页聚合缓存契约，TTL 5 分钟（T-1004）。
 */
public interface HomeCacheService {

    /**
     * 读取首页聚合缓存，未命中时回源。
     *
     * @param loader 回源方法
     * @return 首页数据
     */
    HomeIndexVO get(Supplier<HomeIndexVO> loader);

    /**
     * 清除首页聚合缓存。
     */
    void evict();
}
