package com.example.bookshare.service;

import com.example.bookshare.model.entity.SysMenu;
import com.example.bookshare.model.vo.MenuTreeVO;

import java.util.List;

/**
 * 菜单业务契约：树形维护与角色绑定视图。
 */
public interface SysMenuService {

    /**
     * 查询全部菜单（含按钮），按父子关系组树。
     *
     * @return 菜单树
     */
    List<MenuTreeVO> tree();

    /**
     * 新增或更新菜单。
     *
     * @param menu 菜单实体
     */
    void save(SysMenu menu);

    /**
     * 删除菜单，存在子菜单或角色引用时拒绝。
     *
     * @param menuId 菜单主键
     */
    void delete(Long menuId);

    /**
     * 按主键获取菜单，不存在时抛业务异常。
     *
     * @param menuId 菜单主键
     * @return 菜单实体
     */
    SysMenu requireMenu(Long menuId);
}
