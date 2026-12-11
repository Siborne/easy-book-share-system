package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bookshare.common.BizException;
import com.example.bookshare.mapper.BookMapper;
import com.example.bookshare.mapper.FavoriteMapper;
import com.example.bookshare.model.entity.Book;
import com.example.bookshare.model.entity.Favorite;
import com.example.bookshare.model.vo.FavoriteBookVO;
import com.example.bookshare.service.FavoriteService;
import com.example.bookshare.service.BookViewService;
import com.example.bookshare.service.BookCacheService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FavoriteServiceImpl implements FavoriteService {

    private final FavoriteMapper favoriteMapper;
    private final BookMapper bookMapper;
    private final BookViewService bookViewService;
    private final BookCacheService bookCacheService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean toggle(Long bookId, Long userId) {
        Book book = bookMapper.selectById(bookId);
        if (book == null) {
            throw new BizException("图书不存在");
        }
        Favorite existing = favoriteMapper.selectOne(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getBookId, bookId));
        if (existing != null) {
            favoriteMapper.deleteById(existing.getId());
            bookMapper.update(null, new LambdaUpdateWrapper<Book>()
                    .eq(Book::getId, bookId)
                    .setSql("favorite_count = GREATEST(favorite_count - 1, 0)"));
            bookViewService.bumpHotRank(bookId, -3);
            bookCacheService.evictBook(bookId);
            return false;
        }
        Favorite favorite = new Favorite();
        favorite.setUserId(userId);
        favorite.setBookId(bookId);
        try {
            favoriteMapper.insert(favorite);
        } catch (DuplicateKeyException e) {
            // 并发下唯一索引兜底：已收藏视为成功，不再重复加计数
            return true;
        }
        bookMapper.update(null, new LambdaUpdateWrapper<Book>()
                .eq(Book::getId, bookId)
                .setSql("favorite_count = favorite_count + 1"));
        bookViewService.bumpHotRank(bookId, 3);
        bookCacheService.evictBook(bookId);
        return true;
    }

    @Override
    public boolean isFavorited(Long bookId, Long userId) {
        if (bookId == null || userId == null) {
            return false;
        }
        Long count = favoriteMapper.selectCount(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getBookId, bookId));
        return count != null && count > 0;
    }

    @Override
    public IPage<FavoriteBookVO> page(Long userId, int page, int size) {
        Page<FavoriteBookVO> pager = new Page<>(page < 1 ? 1 : page, Math.min(size, 100));
        return favoriteMapper.selectFavoritePage(pager, userId);
    }
}
