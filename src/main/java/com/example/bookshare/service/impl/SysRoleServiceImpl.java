package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bookshare.common.BizException;
import com.example.bookshare.mapper.SysRoleMapper;
import com.example.bookshare.mapper.SysRoleMenuMapper;
import com.example.bookshare.mapper.SysUserRoleMapper;
import com.example.bookshare.model.entity.SysRole;
import com.example.bookshare.model.entity.SysRoleMenu;
import com.example.bookshare.model.entity.SysUserRole;
import com.example.bookshare.service.SysRoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SysRoleServiceImpl implements SysRoleService {

    private final SysRoleMapper roleMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysUserRoleMapper userRoleMapper;

    @Override
    public List<SysRole> listEnabled() {
        return roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getStatus, 1)
                .orderByAsc(SysRole::getId));
    }

    @Override
    public IPage<SysRole> page(String keyword, int page, int size) {
        LambdaQueryWrapper<SysRole> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(SysRole::getRoleName, keyword)
                    .or().like(SysRole::getRoleCode, keyword));
        }
        wrapper.orderByAsc(SysRole::getId);
        return roleMapper.selectPage(
                new Page<>(Math.max(page, 1), size < 1 ? 10 : Math.min(size, 100)), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(SysRole role) {
        if (!StringUtils.hasText(role.getRoleName())) {
            throw new BizException("角色名称不能为空");
        }
        if (!StringUtils.hasText(role.getRoleCode())) {
            throw new BizException("角色编码不能为空");
        }
        String code = role.getRoleCode().trim().toUpperCase();
        if (!code.startsWith("ROLE_")) {
            code = "ROLE_" + code;
        }
        role.setRoleCode(code);
        Long dup = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleCode, code)
                .ne(role.getId() != null, SysRole::getId, role.getId()));
        if (dup != null && dup > 0) {
            throw new BizException("角色编码已存在");
        }
        if (role.getStatus() == null) {
            role.setStatus(1);
        }
        if (role.getId() == null) {
            roleMapper.insert(role);
        } else {
            roleMapper.updateById(role);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long roleId) {
        Long used = userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>()
                .eq(SysUserRole::getRoleId, roleId));
        if (used != null && used > 0) {
            throw new BizException("该角色仍有用户使用，无法删除");
        }
        roleMapper.deleteById(roleId);
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>()
                .eq(SysRoleMenu::getRoleId, roleId));
    }

    @Override
    public List<Long> menuIdsOf(Long roleId) {
        return roleMenuMapper.selectList(new LambdaQueryWrapper<SysRoleMenu>()
                        .eq(SysRoleMenu::getRoleId, roleId))
                .stream().map(SysRoleMenu::getMenuId).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindMenus(Long roleId, List<Long> menuIds) {
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>()
                .eq(SysRoleMenu::getRoleId, roleId));
        if (menuIds == null) {
            return;
        }
        for (Long menuId : menuIds) {
            SysRoleMenu link = new SysRoleMenu();
            link.setRoleId(roleId);
            link.setMenuId(menuId);
            roleMenuMapper.insert(link);
        }
    }
}
