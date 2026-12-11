package com.example.bookshare.service;

import com.example.bookshare.model.vo.MenuVO;
import com.example.bookshare.security.LoginUser;

import java.util.List;

/**
 * 菜单业务契约：按角色装配导航树。
 */
public interface MenuService {

    /**
     * 构建当前用户的导航菜单树。
     *
     * @param user 登录主体
     * @return 一级菜单列表，子菜单挂在 children 上
     */
    List<MenuVO> buildNav(LoginUser user);
}
