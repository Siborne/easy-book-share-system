package com.example.bookshare.security;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 登录主体。roles 用于 hasRole，perms 用于 hasAuthority，二者都进 authorities。
 */
@Getter
public class LoginUser extends User {

    private static final long serialVersionUID = 1L;

    private final Long id;
    private final String nickname;
    private final String avatarPath;
    private final List<String> roles;
    private final List<String> perms;

    public LoginUser(Long id, String username, String password, String nickname, String avatarPath,
                     Integer status, List<String> roles, List<String> perms) {
        super(username, password, status != null && status == 1, true, true, true,
                buildAuthorities(roles, perms));
        this.id = id;
        this.nickname = nickname;
        this.avatarPath = avatarPath;
        this.roles = roles == null ? new ArrayList<>() : roles;
        this.perms = perms == null ? new ArrayList<>() : perms;
    }

    private static Collection<? extends GrantedAuthority> buildAuthorities(List<String> roles, List<String> perms) {
        List<GrantedAuthority> list = new ArrayList<>();
        if (roles != null) {
            roles.forEach(r -> list.add(new SimpleGrantedAuthority(r)));
        }
        if (perms != null) {
            perms.forEach(p -> list.add(new SimpleGrantedAuthority(p)));
        }
        return list;
    }

    public String getDisplayName() {
        return nickname == null || nickname.isEmpty() ? getUsername() : nickname;
    }
}
