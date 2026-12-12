package com.example.bookshare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.bookshare.model.entity.SysMenu;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface SysMenuMapper extends BaseMapper<SysMenu> {

    /** 当前用户可见的导航（目录 + 菜单），按钮不参与导航 */
    @Select("SELECT DISTINCT m.* FROM sys_menu m "
            + "JOIN sys_role_menu rm ON rm.menu_id = m.id "
            + "JOIN sys_user_role ur ON ur.role_id = rm.role_id "
            + "WHERE ur.user_id = #{userId} AND m.status = 1 AND m.type IN (0, 1) "
            + "ORDER BY m.sort, m.id")
    List<SysMenu> selectNavByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM sys_menu WHERE status = 1 AND type IN (0, 1) ORDER BY sort, id")
    List<SysMenu> selectAllNav();

    /** 权限标识集合，供 hasAuthority 使用 */
    @Select("SELECT DISTINCT m.perms FROM sys_menu m "
            + "JOIN sys_role_menu rm ON rm.menu_id = m.id "
            + "JOIN sys_user_role ur ON ur.role_id = rm.role_id "
            + "WHERE ur.user_id = #{userId} AND m.status = 1 "
            + "AND m.perms IS NOT NULL AND m.perms <> ''")
    List<String> selectPermsByUserId(@Param("userId") Long userId);

    /** 全量权限标识，供超级管理员兜底使用。 */
    @Select("SELECT DISTINCT perms FROM sys_menu "
            + "WHERE status = 1 AND perms IS NOT NULL AND perms <> '' ORDER BY perms")
    List<String> selectAllPerms();
}
