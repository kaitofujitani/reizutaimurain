package com.example.reizutaimurain.service;

import com.example.reizutaimurain.dto.LoginRequest;
import com.example.reizutaimurain.dto.MeResponse;
import com.example.reizutaimurain.dto.SignupRequest;
import com.example.reizutaimurain.entity.User;
import com.example.reizutaimurain.repository.UserMapper;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.storage.ImageStorage;
import com.example.reizutaimurain.validation.TextLength;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** ユーザー登録とログインの確認（F1） */
@Service
public class AuthService {

    static final String DUPLICATE_MESSAGE = "すでに使われています";

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final ImageStorage imageStorage;

    public AuthService(UserMapper userMapper, PasswordEncoder passwordEncoder, AuthenticationManager authenticationManager,
            ImageStorage imageStorage) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.imageStorage = imageStorage;
    }

    /**
     * ユーザーを登録し、ログインした状態にするための Authentication を返す（A1）。
     * ユーザー名・メールアドレスが使われていれば DuplicateUserException
     */
    @Transactional
    public Authentication signup(SignupRequest request) {
        Map<String, String> duplicates = new LinkedHashMap<>();
        if (userMapper.existsByUsername(request.username())) {
            duplicates.put("username", DUPLICATE_MESSAGE);
        }
        if (userMapper.existsByEmail(request.email())) {
            duplicates.put("email", DUPLICATE_MESSAGE);
        }
        if (!duplicates.isEmpty()) {
            throw new DuplicateUserException(duplicates);
        }

        User user = new User();
        user.setUsername(request.username());
        user.setDisplayName(TextLength.strip(request.displayName()));
        user.setEmail(request.email());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            // 上の確認のあと、ほぼ同時に同じ名前で登録された。ユニークインデックスの名前でどちらかを見分ける
            String message = String.valueOf(e.getMostSpecificCause().getMessage());
            String field = message.contains("users_email_lower_key") ? "email" : "username";
            throw new DuplicateUserException(Map.of(field, DUPLICATE_MESSAGE));
        }

        return UsernamePasswordAuthenticationToken.authenticated(new LoginUser(user.getId(), null), null, List.of());
    }

    /**
     * メールアドレスとパスワードを確かめる（A2）。違えば BadCredentialsException。
     * どちらが違うかは区別しない
     */
    public Authentication login(LoginRequest request) {
        String email = Optional.ofNullable(request.email()).orElse("");
        String password = Optional.ofNullable(request.password()).orElse("");
        // BCrypt は 72 バイトまでしか扱えない。登録できない長さなので、照らし合わせずに失敗とする
        if (email.isEmpty() || password.isEmpty() || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadCredentialsException("bad credentials");
        }
        return authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(email, password));
    }

    /** ログイン中のユーザーを返す形で読む（A1・A2・A4）。アイコンは署名付き URL にする。消されていれば空 */
    public Optional<MeResponse> findMe(long id) {
        return userMapper.findById(id).map(user -> MeResponse.from(user, imageStorage.urlOrNull(user.getAvatarUrl())));
    }
}
