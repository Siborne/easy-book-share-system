package com.example.bookshare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.bookshare.model.dto.BookQueryDTO;
import com.example.bookshare.model.entity.Book;
import com.example.bookshare.model.vo.BookDetailVO;
import com.example.bookshare.model.vo.BookListVO;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Param;

public interface BookMapper extends BaseMapper<Book> {

    IPage<BookListVO> selectBookPage(IPage<BookListVO> page, @Param("q") BookQueryDTO q);

    BookDetailVO selectDetailById(@Param("id") Long id);
}
