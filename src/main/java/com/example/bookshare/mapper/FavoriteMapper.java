package com.example.bookshare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.entity.Favorite;
import com.example.bookshare.model.vo.FavoriteBookVO;
import org.apache.ibatis.annotations.Param;

public interface FavoriteMapper extends BaseMapper<Favorite> {

    IPage<FavoriteBookVO> selectFavoritePage(IPage<FavoriteBookVO> page, @Param("userId") Long userId);
}
