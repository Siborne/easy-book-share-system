package com.example.bookshare.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.dto.PasswordDTO;
import com.example.bookshare.model.dto.ProfileDTO;
import com.example.bookshare.model.dto.UserQueryDTO;
import com.example.bookshare.model.dto.UserSaveDTO;
import com.example.bookshare.model.entity.SysUser;
import com.example.bookshare.model.vo.UserListVO;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.util.List;

/**
 * 用户业务契约。
 *
 * <p>继承 Spring Security 的 {@link UserDetailsService}，把"登录时装配用户、角色、权限" 视为业务逻辑，
 * 由 service 层实现，安全包只保留主体对象与工具。
 */
public interface SysUserService extends UserDetailsService {

    /**
     * 后台分页查询用户，支持用户名/昵称/邮箱关键词与状态筛选。
     *
     * @param query 查询条件
     * @return 分页结果，不含密码
     */
    IPage<UserListVO> page(UserQueryDTO query);

    /**
     * 查询用户已绑定的角色主键。
     *
     * @param userId 用户主键
     * @return 角色主键列表
     */
    List<Long> roleIdsOf(Long userId);

    /**
     * 新增或更新用户。编辑时密码留空表示不修改。
     *
     * @param dto 用户表单
     */
    void save(UserSaveDTO dto);

    /**
     * 启用或禁用用户。
     *
     * @param userId 用户主键
     * @param status 1 启用、0 禁用
     */
    void changeStatus(Long userId, Integer status);

    /**
     * 逻辑删除用户，管理员账号不可删除。
     *
     * @param userId 用户主键
     */
    void delete(Long userId);

    /**
     * 按主键获取用户，不存在时抛业务异常。
     *
     * @param userId 用户主键
     * @return 用户实体
     */
    SysUser requireUser(Long userId);

    /**
     * 更新当前用户的昵称、邮箱与手机号。
     *
     * @param userId 用户主键
     * @param dto    个人资料表单
     */
    void updateProfile(Long userId, ProfileDTO dto);

    /**
     * 修改密码，原密码不正确时拒绝。
     *
     * @param userId 用户主键
     * @param dto    改密表单
     */
    void changePassword(Long userId, PasswordDTO dto);
}
