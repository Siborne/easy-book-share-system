package com.example.bookshare.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.dto.BookQueryDTO;
import com.example.bookshare.model.vo.BookListVO;

/**
 * 图书列表缓存契约：只缓存公开列表前 3 页，写操作靠版本号整体失效（T-1003）。
 */
public interface BookListCacheService {

    /**
     * 读取列表缓存。
     *
     * @param query 查询条件
     * @return 命中返回分页结果，未命中或不可缓存返回 null
     */
    IPage<BookListVO> get(BookQueryDTO query);

    /**
     * 写入列表缓存，内部按互斥锁决定是否真正落缓存。
     *
     * @param query 查询条件
     * @param page  分页结果
     */
    void put(BookQueryDTO query, IPage<BookListVO> page);

    /**
     * 递增列表版本号，使旧版本缓存整体失效。
     */
    void bumpVersion();
}
