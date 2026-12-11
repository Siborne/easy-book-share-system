package com.example.bookshare.model.vo;

import lombok.Data;

import java.util.List;

/**
 * 列表缓存载体：分页记录与总数一起存，避免缓存里塞 MyBatis-Plus 的 IPage 实现。
 */
@Data
public class BookPageCacheVO {

    private List<BookListVO> records;
    private long total;
    private long current;
    private long size;
}
