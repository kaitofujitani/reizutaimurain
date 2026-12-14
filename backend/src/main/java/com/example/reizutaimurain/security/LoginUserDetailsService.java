package com.example.reizutaimurain.security;

import com.example.reizutaimurain.repository.UserMapper;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** ログインのときに、メールアドレスでユーザーを探す */
@Service
public class LoginUserDetailsService implements UserDetailsService {

    private final UserMapper userMapper;

    public LoginUserDetailsService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public LoginUser loadUserByUsername(String email) {
        return userMapper.findByEmail(email)
                .map(user -> new LoginUser(user.getId(), user.getPasswordHash()))
                .orElseThrow(() -> new UsernameNotFoundException("not found"));
    }
}
