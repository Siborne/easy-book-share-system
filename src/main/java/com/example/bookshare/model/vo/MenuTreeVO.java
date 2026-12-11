package com.example.bookshare.model.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 后台菜单树节点，保留菜单原始字段并附带子节点。
 */
@Data
public class MenuTreeVO {

    private Long id;
    private Long parentId;
    private String menuName;
    private String path;
    private String perms;
    private Integer type;
    private String icon;
    private Integer sort;
    private Integer status;
    private List<MenuTreeVO> children = new ArrayList<>();
}
