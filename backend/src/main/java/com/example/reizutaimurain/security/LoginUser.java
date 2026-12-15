package com.example.reizutaimurain.security;

import java.util.Collection;
import java.util.List;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * ログイン中のユーザー。アクセストークン（JWT）の中身から、リクエストごとに作る。
 * 表示名などは変わることがあるので持たず、必要なときに id で users から読む。
 */
public class LoginUser implements UserDetails, CredentialsContainer {

    private final long id;
    private String passwordHash;

    public LoginUser(long id, String passwordHash) {
        this.id = id;
        this.passwordHash = passwordHash;
    }

    public long getId() {
        return id;
    }

    /**
     * Spring Security が使う「名前」。メールアドレスではなく id を返す（JWT の sub と同じ）
     */
    @Override
    public String getUsername() {
        return String.valueOf(id);
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    /** ログインの確認が終わったら呼ばれる。パスワードのハッシュを持ち続けない */
    @Override
    public void eraseCredentials() {
        passwordHash = null;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of();
    }
}
