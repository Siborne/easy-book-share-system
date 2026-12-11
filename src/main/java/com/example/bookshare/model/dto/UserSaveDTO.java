package com.example.bookshare.model.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * 后台用户新增/编辑表单。编辑时密码留空表示不修改。
 */
@Data
public class UserSaveDTO {

    private Long id;

    @NotBlank(message = "用户名不能为空")
    @Size(max = 50, message = "用户名不能超过 50 字")
    private String username;

    @Size(max = 50, message = "密码不能超过 50 字")
    private String password;

    @Size(max = 50, message = "昵称不能超过 50 字")
    private String nickname;

    @Size(max = 100, message = "邮箱不能超过 100 字")
    private String email;

    private Integer status = 1;

    private List<Long> roleIds;
}
