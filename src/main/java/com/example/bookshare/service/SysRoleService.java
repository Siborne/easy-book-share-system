package com.example.bookshare.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.entity.SysRole;

import java.util.List;

/**
 * 角色业务契约：列表、增删改与菜单绑定。
 */
public interface SysRoleService {

    /**
     * 查询启用角色，供用户分配下拉使用。
     *
     * @return 角色列表
     */
    List<SysRole> listEnabled();

    /**
     * 分页查询角色。
     *
     * @param keyword 角色名或编码关键词
     * @param page    页码
     * @param size    每页条数
     * @return 分页结果
     */
    IPage<SysRole> page(String keyword, int page, int size);

    /**
     * 新增或更新角色。
     *
     * @param role 角色实体
     */
    void save(SysRole role);

    /**
     * 删除角色，仍有用户引用时拒绝。
     *
     * @param roleId 角色主键
     */
    void delete(Long roleId);

    /**
     * 查询角色已绑定的菜单主键。
     *
     * @param roleId 角色主键
     * @return 菜单主键列表
     */
    List<Long> menuIdsOf(Long roleId);

    /**
     * 覆盖式保存角色的菜单绑定。
     *
     * @param roleId  角色主键
     * @param menuIds 菜单主键列表
     */
    void bindMenus(Long roleId, List<Long> menuIds);
}
