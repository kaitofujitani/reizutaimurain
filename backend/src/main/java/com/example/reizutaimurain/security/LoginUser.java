package com.example.reizutaimurain.security;

import java.util.Collection;
import java.util.List;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * ログイン中のユーザー。ログイン状態としてセッション（spring_session テーブル）に保存される。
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
     * Spring Security とセッションが使う「名前」。spring_session.principal_name（100文字まで）に入るので、
     * 長くなりうるメールアドレスではなく id を返す
     */
    @Override
    public String getUsername() {
        return String.valueOf(id);
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    /** ログインの確認が終わったら呼ばれる。パスワードのハッシュをセッションに残さない */
    @Override
    public void eraseCredentials() {
        passwordHash = null;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of();
    }
}
