package com.example.bookshare.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("borrow_record")
public class BorrowRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long bookId;
    private Long ownerId;
    private Long borrowerId;
    private Integer mode;
    private Integer status;
    private String applyRemark;
    private String auditRemark;
    private LocalDateTime applyTime;
    private LocalDateTime approveTime;
    private LocalDateTime dueTime;
    private LocalDateTime returnApplyTime;
    private LocalDateTime returnTime;
    private Integer overdueFlag;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Integer deleted;
}
