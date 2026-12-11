package com.example.bookshare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.entity.BookReview;
import com.example.bookshare.model.vo.BookReviewVO;
import org.apache.ibatis.annotations.Param;

public interface BookReviewMapper extends BaseMapper<BookReview> {

    IPage<BookReviewVO> selectReviewPage(IPage<BookReviewVO> page,
                                         @Param("bookId") Long bookId,
                                         @Param("status") Integer status);

    IPage<BookReviewVO> selectAdminReviewPage(IPage<BookReviewVO> page,
                                              @Param("keyword") String keyword);

    Double selectAverage(@Param("bookId") Long bookId);
}
