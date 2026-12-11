package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.bookshare.model.entity.SysUser;
import com.example.bookshare.mapper.SysMenuMapper;
import com.example.bookshare.mapper.SysUserMapper;
import com.example.bookshare.security.LoginUser;
import com.example.bookshare.service.SysUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 登录时装配用户、角色、权限。
 * 禁用用户抛 DisabledException，提示"账号已被禁用"（BR-12）。
 */
@Service
@RequiredArgsConstructor
public class SysUserServiceImpl implements SysUserService {

    private final SysUserMapper userMapper;
    private final SysMenuMapper menuMapper;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        SysUser user = userMapper.selectOne(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (user == null) {
            throw new UsernameNotFoundException("用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new DisabledException("账号已被禁用");
        }
        List<String> roles = userMapper.selectRoleCodes(user.getId());
        List<String> perms = menuMapper.selectPermsByUserId(user.getId());
        return new LoginUser(user.getId(), user.getUsername(), user.getPassword(),
                user.getNickname(), user.getAvatarPath(), user.getStatus(), roles, perms);
    }
}
