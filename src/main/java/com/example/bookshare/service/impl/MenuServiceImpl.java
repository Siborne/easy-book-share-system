package com.example.bookshare.service.impl;

import com.example.bookshare.model.entity.SysMenu;
import com.example.bookshare.mapper.SysMenuMapper;
import com.example.bookshare.security.LoginUser;
import com.example.bookshare.model.vo.MenuVO;
import com.example.bookshare.service.MenuService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 动态菜单装配。只取 type IN (0,1)，按钮（type=2）不进入导航（docs/04 D-07）。
 */
@Service
@RequiredArgsConstructor
public class MenuServiceImpl implements MenuService {

    private final SysMenuMapper menuMapper;

    /**
     * 一律按 sys_user_role → sys_role_menu → sys_menu 查询，管理员也不做例外。
     * 这样"给角色增删菜单 → 重新登录 → 菜单随之变化"才成立（AC-03）。
     */
    public List<MenuVO> buildNav(LoginUser user) {
        List<SysMenu> menus = menuMapper.selectNavByUserId(user.getId());
        return toTree(menus);
    }

    private List<MenuVO> toTree(List<SysMenu> menus) {
        Map<Long, MenuVO> map = new LinkedHashMap<>();
        for (SysMenu m : menus) {
            map.put(m.getId(), convert(m));
        }
        List<MenuVO> roots = new ArrayList<>();
        for (MenuVO vo : map.values()) {
            Long parentId = vo.getParentId();
            if (parentId != null && parentId != 0 && map.containsKey(parentId)) {
                map.get(parentId).getChildren().add(vo);
            } else {
                roots.add(vo);
            }
        }
        Comparator<MenuVO> bySort = Comparator.comparing(
                MenuVO::getSort, Comparator.nullsLast(Integer::compareTo));
        roots.sort(bySort);
        map.values().forEach(v -> v.getChildren().sort(bySort));
        return roots;
    }

    private MenuVO convert(SysMenu m) {
        MenuVO vo = new MenuVO();
        vo.setId(m.getId());
        vo.setParentId(m.getParentId());
        vo.setMenuName(m.getMenuName());
        vo.setPath(m.getPath());
        vo.setPerms(m.getPerms());
        vo.setType(m.getType());
        vo.setIcon(m.getIcon());
        vo.setSort(m.getSort());
        return vo;
    }
}
