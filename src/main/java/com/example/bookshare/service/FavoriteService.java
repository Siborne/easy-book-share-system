package com.example.bookshare.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.vo.FavoriteBookVO;

/**
 * 收藏业务契约：幂等切换、状态查询与我的收藏分页。
 */
public interface FavoriteService {

    /**
     * 切换收藏状态，已收藏则取消，未收藏则新增。
     *
     * @param bookId 图书主键
     * @param userId 当前用户主键
     * @return true 表示操作后为已收藏
     */
    boolean toggle(Long bookId, Long userId);

    /**
     * 判断当前用户是否已收藏该图书。
     *
     * @param bookId 图书主键
     * @param userId 当前用户主键，未登录传 null
     * @return 是否已收藏
     */
    boolean isFavorited(Long bookId, Long userId);

    /**
     * 分页查询本人收藏。
     *
     * @param userId 当前用户主键
     * @param page   页码，从 1 开始
     * @param size   每页条数
     * @return 分页结果
     */
    IPage<FavoriteBookVO> page(Long userId, int page, int size);
}
