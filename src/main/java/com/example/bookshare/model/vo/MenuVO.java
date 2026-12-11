package com.example.bookshare.model.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 动态菜单节点。children 为二级菜单，按钮（type=2）不进入此结构。
 */
@Data
public class MenuVO {

    private Long id;
    private Long parentId;
    private String menuName;
    private String path;
    private String perms;
    private Integer type;
    private String icon;
    private Integer sort;
    private List<MenuVO> children = new ArrayList<>();
}
