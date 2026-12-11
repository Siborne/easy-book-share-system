package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.bookshare.common.BizException;
import com.example.bookshare.mapper.SysMenuMapper;
import com.example.bookshare.mapper.SysRoleMenuMapper;
import com.example.bookshare.model.entity.SysMenu;
import com.example.bookshare.model.entity.SysRoleMenu;
import com.example.bookshare.model.vo.MenuTreeVO;
import com.example.bookshare.service.SysMenuService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SysMenuServiceImpl implements SysMenuService {

    private final SysMenuMapper menuMapper;
    private final SysRoleMenuMapper roleMenuMapper;

    @Override
    public List<MenuTreeVO> tree() {
        List<SysMenu> all = menuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                .orderByAsc(SysMenu::getSort)
                .orderByAsc(SysMenu::getId));
        Map<Long, MenuTreeVO> nodes = new LinkedHashMap<>();
        for (SysMenu menu : all) {
            nodes.put(menu.getId(), toVO(menu));
        }
        List<MenuTreeVO> roots = new ArrayList<>();
        for (MenuTreeVO node : nodes.values()) {
            MenuTreeVO parent = nodes.get(node.getParentId());
            if (parent != null && !parent.getId().equals(node.getId())) {
                parent.getChildren().add(node);
            } else {
                roots.add(node);
            }
        }
        return roots;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(SysMenu menu) {
        if (!StringUtils.hasText(menu.getMenuName())) {
            throw new BizException("菜单名称不能为空");
        }
        if (menu.getType() == null || menu.getType() < 0 || menu.getType() > 2) {
            throw new BizException("菜单类型不合法");
        }
        if (menu.getParentId() == null) {
            menu.setParentId(0L);
        }
        if (menu.getSort() == null) {
            menu.setSort(0);
        }
        if (menu.getStatus() == null) {
            menu.setStatus(1);
        }
        if (menu.getId() == null) {
            menuMapper.insert(menu);
        } else {
            if (menu.getId().equals(menu.getParentId())) {
                throw new BizException("菜单不能以自己为父节点");
            }
            menuMapper.updateById(menu);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long menuId) {
        Long children = menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>()
                .eq(SysMenu::getParentId, menuId));
        if (children != null && children > 0) {
            throw new BizException("该菜单下还有子菜单，无法删除");
        }
        Long used = roleMenuMapper.selectCount(new LambdaQueryWrapper<SysRoleMenu>()
                .eq(SysRoleMenu::getMenuId, menuId));
        if (used != null && used > 0) {
            throw new BizException("该菜单仍被角色引用，无法删除");
        }
        menuMapper.deleteById(menuId);
    }

    @Override
    public SysMenu requireMenu(Long menuId) {
        if (menuId == null) {
            throw new BizException("菜单不存在");
        }
        SysMenu menu = menuMapper.selectById(menuId);
        if (menu == null) {
            throw new BizException("菜单不存在");
        }
        return menu;
    }

    private MenuTreeVO toVO(SysMenu menu) {
        MenuTreeVO vo = new MenuTreeVO();
        vo.setId(menu.getId());
        vo.setParentId(menu.getParentId());
        vo.setMenuName(menu.getMenuName());
        vo.setPath(menu.getPath());
        vo.setPerms(menu.getPerms());
        vo.setType(menu.getType());
        vo.setIcon(menu.getIcon());
        vo.setSort(menu.getSort());
        vo.setStatus(menu.getStatus());
        return vo;
    }
}
