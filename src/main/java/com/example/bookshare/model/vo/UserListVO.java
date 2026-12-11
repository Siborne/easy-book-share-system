package com.example.bookshare.model.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 后台用户列表视图，角色以逗号拼接文本展示，密码不出现。
 */
@Data
public class UserListVO {

    private Long id;
    private String username;
    private String nickname;
    private String email;
    private Integer status;
    private LocalDateTime createTime;
    private String roleNames;
    private List<Long> roleIds;
    /** 主角色：用于编辑弹窗的单选下拉，按 SUPER_ADMIN > ADMIN > USER 取最高权限。 */
    private Long primaryRoleId;
}
