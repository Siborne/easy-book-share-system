package com.example.bookshare.model.vo;

import com.example.bookshare.model.entity.Notice;
import lombok.Data;

import java.util.List;

/**
 * 首页聚合数据：最新上架、热门榜与公告一次缓存（T-1004）。
 */
@Data
public class HomeIndexVO {

    private List<BookListVO> latestBooks;
    private List<BookListVO> hotBooks;
    private List<Notice> notices;
}
