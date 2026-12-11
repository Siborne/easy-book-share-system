package com.example.bookshare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.entity.BookMessage;
import com.example.bookshare.model.vo.BookMessageVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BookMessageMapper extends BaseMapper<BookMessage> {

    List<BookMessageVO> selectMessageList(@Param("bookId") Long bookId);

    IPage<BookMessageVO> selectAdminMessagePage(IPage<BookMessageVO> page,
                                                @Param("keyword") String keyword);
}
