package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bookshare.common.BizException;
import com.example.bookshare.model.dto.PasswordDTO;
import com.example.bookshare.model.dto.ProfileDTO;
import com.example.bookshare.model.dto.UserQueryDTO;
import com.example.bookshare.model.dto.UserSaveDTO;
import com.example.bookshare.model.entity.SysRole;
import com.example.bookshare.model.entity.SysUser;
import com.example.bookshare.model.entity.SysUserRole;
import com.example.bookshare.model.vo.UserListVO;
import com.example.bookshare.mapper.SysMenuMapper;
import com.example.bookshare.mapper.SysRoleMapper;
import com.example.bookshare.mapper.SysUserMapper;
import com.example.bookshare.mapper.SysUserRoleMapper;
import com.example.bookshare.security.LoginUser;
import com.example.bookshare.security.SecurityUtils;
import com.example.bookshare.service.SysUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 登录时装配用户、角色、权限。
 * 禁用用户抛 DisabledException，提示"账号已被禁用"（BR-12）。
 */
@Service
@RequiredArgsConstructor
public class SysUserServiceImpl implements SysUserService {

    private final SysUserMapper userMapper;
    private final SysMenuMapper menuMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final PasswordEncoder passwordEncoder;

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
        // 超级管理员是内置最高权限：即使角色菜单被误删，也补齐按钮级权限，避免收藏/书评等入口 403。
        if (roles.contains("ROLE_SUPER_ADMIN")) {
            perms = menuMapper.selectAllPerms();
        }
        return new LoginUser(user.getId(), user.getUsername(), user.getPassword(),
                user.getNickname(), user.getAvatarPath(), user.getStatus(), roles, perms);
    }

    @Override
    public IPage<UserListVO> page(UserQueryDTO query) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.and(w -> w.like(SysUser::getUsername, query.getKeyword())
                    .or().like(SysUser::getNickname, query.getKeyword())
                    .or().like(SysUser::getEmail, query.getKeyword()));
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysUser::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(SysUser::getCreateTime).orderByDesc(SysUser::getId);
        IPage<SysUser> users = userMapper.selectPage(
                new Page<>(query.safePage(), query.safeSize()), wrapper);

        Page<UserListVO> result = new Page<>(users.getCurrent(), users.getSize(), users.getTotal());
        List<SysUser> records = users.getRecords();
        if (records == null || records.isEmpty()) {
            result.setRecords(Collections.emptyList());
            return result;
        }
        Set<Long> userIds = records.stream().map(SysUser::getId).collect(Collectors.toSet());
        List<SysUserRole> links = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                .in(SysUserRole::getUserId, userIds));
        Map<Long, SysRole> roles = roleMapper.selectList(null).stream()
                .collect(Collectors.toMap(SysRole::getId, r -> r, (a, b) -> a));
        Map<Long, List<Long>> roleIdsByUser = links.stream().collect(Collectors.groupingBy(
                SysUserRole::getUserId, Collectors.mapping(SysUserRole::getRoleId, Collectors.toList())));

        List<UserListVO> vos = records.stream().map(user -> {
            UserListVO vo = new UserListVO();
            vo.setId(user.getId());
            vo.setUsername(user.getUsername());
            vo.setNickname(user.getNickname());
            vo.setEmail(user.getEmail());
            vo.setStatus(user.getStatus());
            vo.setCreateTime(user.getCreateTime());
            List<Long> roleIds = roleIdsByUser.getOrDefault(user.getId(), Collections.emptyList());
            vo.setRoleIds(roleIds);
            vo.setRoleNames(roleIds.stream()
                    .map(roles::get)
                    .filter(Objects::nonNull)
                    .map(SysRole::getRoleName)
                    .collect(Collectors.joining("、")));
            vo.setPrimaryRoleId(roleIds.stream()
                    .map(roles::get)
                    .filter(Objects::nonNull)
                    .min(Comparator.comparingInt(r -> rolePriority(r.getRoleCode())))
                    .map(SysRole::getId)
                    .orElse(null));
            return vo;
        }).collect(Collectors.toList());
        result.setRecords(vos);
        return result;
    }

    @Override
    public List<Long> roleIdsOf(Long userId) {
        return userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getUserId, userId))
                .stream().map(SysUserRole::getRoleId).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(UserSaveDTO dto) {
        if (!StringUtils.hasText(dto.getUsername())) {
            throw new BizException("用户名不能为空");
        }
        String username = dto.getUsername().trim();
        Long dup = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username)
                .ne(dto.getId() != null, SysUser::getId, dto.getId()));
        if (dup != null && dup > 0) {
            throw new BizException("用户名已存在");
        }
        SysUser user;
        if (dto.getId() == null) {
            if (!StringUtils.hasText(dto.getPassword())) {
                throw new BizException("新增用户必须设置密码");
            }
            user = new SysUser();
            user.setUsername(username);
            user.setPassword(passwordEncoder.encode(dto.getPassword()));
            user.setNickname(dto.getNickname());
            user.setEmail(dto.getEmail());
            user.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
            userMapper.insert(user);
        } else {
            user = requireUser(dto.getId());
            user.setUsername(username);
            user.setNickname(dto.getNickname());
            user.setEmail(dto.getEmail());
            if (dto.getStatus() != null) {
                user.setStatus(dto.getStatus());
            }
            if (StringUtils.hasText(dto.getPassword())) {
                user.setPassword(passwordEncoder.encode(dto.getPassword()));
            }
            userMapper.updateById(user);
            userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>()
                    .eq(SysUserRole::getUserId, user.getId()));
        }
        List<Long> roleIds = dto.getRoleIds();
        if (roleIds != null && !roleIds.isEmpty()) {
            List<SysRole> picked = roleMapper.selectBatchIds(roleIds);
            boolean grantsSuper = picked.stream()
                    .anyMatch(r -> "ROLE_SUPER_ADMIN".equals(r.getRoleCode()));
            if (grantsSuper && !SecurityUtils.hasRole("ROLE_SUPER_ADMIN")) {
                throw new BizException("只有超级管理员可以授予超级管理员角色");
            }
            if (dto.getId() != null && Objects.equals(dto.getId(), 1L) && !grantsSuper) {
                throw new BizException("内置超级管理员账号的角色不可修改");
            }
            for (Long roleId : dto.getRoleIds()) {
                SysUserRole link = new SysUserRole();
                link.setUserId(user.getId());
                link.setRoleId(roleId);
                userRoleMapper.insert(link);
            }
        } else if (dto.getId() == null) {
            // 新增用户未显式分配角色时默认普通用户（docs/01 FR-AUTH-01）
            SysRole defaultRole = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                    .eq(SysRole::getRoleCode, "ROLE_USER").last("LIMIT 1"));
            if (defaultRole != null) {
                SysUserRole link = new SysUserRole();
                link.setUserId(user.getId());
                link.setRoleId(defaultRole.getId());
                userRoleMapper.insert(link);
            }
        }
    }

    private int rolePriority(String roleCode) {
        if ("ROLE_SUPER_ADMIN".equals(roleCode)) {
            return 0;
        }
        if ("ROLE_ADMIN".equals(roleCode)) {
            return 1;
        }
        return 2;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long userId, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("状态参数不合法");
        }
        int rows = userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .set(SysUser::getStatus, status));
        if (rows == 0) {
            throw new BizException("用户不存在");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long userId) {
        SysUser user = requireUser(userId);
        List<String> roleCodes = userMapper.selectRoleCodes(userId);
        boolean isAdmin = roleCodes.contains("ROLE_ADMIN") || roleCodes.contains("ROLE_SUPER_ADMIN");
        if (isAdmin) {
            throw new BizException("管理员账号不可删除");
        }
        userMapper.deleteById(user.getId());
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>()
                .eq(SysUserRole::getUserId, userId));
    }

    @Override
    public SysUser requireUser(Long userId) {
        if (userId == null) {
            throw new BizException("用户不存在");
        }
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        return user;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProfile(Long userId, ProfileDTO dto) {
        SysUser user = requireUser(userId);
        user.setNickname(dto.getNickname() == null ? null : dto.getNickname().trim());
        user.setEmail(StringUtils.hasText(dto.getEmail()) ? dto.getEmail().trim() : null);
        user.setPhone(StringUtils.hasText(dto.getPhone()) ? dto.getPhone().trim() : null);
        userMapper.updateById(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(Long userId, PasswordDTO dto) {
        SysUser user = requireUser(userId);
        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPassword())) {
            throw new BizException("原密码不正确");
        }
        if (!dto.getNewPassword().equals(dto.getConfirmPassword())) {
            throw new BizException("两次输入的新密码不一致");
        }
        if (dto.getNewPassword().equals(dto.getOldPassword())) {
            throw new BizException("新密码不能与原密码相同");
        }
        user.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        userMapper.updateById(user);
    }
}
