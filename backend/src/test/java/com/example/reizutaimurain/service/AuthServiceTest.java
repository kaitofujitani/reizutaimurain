package com.example.reizutaimurain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.reizutaimurain.dto.LoginRequest;
import com.example.reizutaimurain.dto.SignupRequest;
import com.example.reizutaimurain.entity.User;
import com.example.reizutaimurain.repository.UserMapper;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.storage.ImageStorage;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

/** ユーザー登録とログイン（docs/features/f1-auth.md）の単体テスト */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final SignupRequest SIGNUP = new SignupRequest("yamada", " 山田\u00A0", "yamada@example.com", "password123");

    @Mock
    private UserMapper userMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private ImageStorage imageStorage;
    @InjectMocks
    private AuthService authService;

    @Test
    void 登録するとき_パスワードはハッシュにして保存する() {
        when(passwordEncoder.encode("password123")).thenReturn("hashed");
        doAnswer(invocation -> {
            invocation.<User>getArgument(0).setId(1L);
            return null;
        }).when(userMapper).insert(any());

        Authentication authentication = authService.signup(SIGNUP);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insert(saved.capture());
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("hashed");
        assertThat(saved.getValue().getDisplayName()).isEqualTo("山田");
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(((LoginUser) authentication.getPrincipal()).getId()).isEqualTo(1L);
    }

    @Test
    void ユーザー名とメールアドレスの両方が使われていれば_両方の理由を伝えて登録しない() {
        when(userMapper.existsByUsername("yamada")).thenReturn(true);
        when(userMapper.existsByEmail("yamada@example.com")).thenReturn(true);

        DuplicateUserException e = catchThrowableOfType(DuplicateUserException.class, () -> authService.signup(SIGNUP));

        assertThat(e.getFields()).containsOnlyKeys("username", "email").containsValue("すでに使われています");
        verify(userMapper, never()).insert(any());
    }

    @ParameterizedTest
    @CsvSource({"users_username_lower_key, username", "users_email_lower_key, email"})
    void ほぼ同時に登録されてDBが断ったときも_どちらの欄かを伝える(String index, String field) {
        doThrow(new DuplicateKeyException("重複", new RuntimeException("violates unique constraint \"" + index + "\"")))
                .when(userMapper).insert(any());

        DuplicateUserException e = catchThrowableOfType(DuplicateUserException.class, () -> authService.signup(SIGNUP));

        assertThat(e.getFields()).containsOnlyKeys(field);
    }

    /** 空・足りない・BCrypt で扱えない73バイト以上 */
    static Stream<LoginRequest> impossibleLogins() {
        return Stream.of(
                new LoginRequest(null, "password123"),
                new LoginRequest("yamada@example.com", null),
                new LoginRequest("", ""),
                new LoginRequest("yamada@example.com", "a".repeat(73)),
                new LoginRequest("yamada@example.com", "あ".repeat(25)));
    }

    @ParameterizedTest
    @MethodSource("impossibleLogins")
    void 登録できない形のログインは_照らし合わせずに断る(LoginRequest request) {
        assertThatThrownBy(() -> authService.login(request)).isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(authenticationManager);
    }
}
