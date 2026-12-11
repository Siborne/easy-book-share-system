package com.example.bookshare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.dto.BorrowQueryDTO;
import com.example.bookshare.model.entity.BorrowRecord;
import com.example.bookshare.model.vo.BorrowListVO;
import org.apache.ibatis.annotations.Param;

public interface BorrowRecordMapper extends BaseMapper<BorrowRecord> {

    IPage<BorrowListVO> selectBorrowPage(IPage<BorrowListVO> page, @Param("q") BorrowQueryDTO q);
}
