package com.example.reizutaimurain.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.example.reizutaimurain.config.SecurityConfig;
import com.example.reizutaimurain.security.AuthCookies;
import com.example.reizutaimurain.security.JwtTokenProvider;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.security.LoginUserDetailsService;
import com.example.reizutaimurain.service.AuthService;
import com.example.reizutaimurain.service.CommentService;
import com.example.reizutaimurain.service.FollowService;
import com.example.reizutaimurain.service.LikeService;
import com.example.reizutaimurain.service.PostService;
import com.example.reizutaimurain.service.TokenService;
import com.example.reizutaimurain.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Controller の単体テストの土台。Controller・エラーの返し方・ログインの設定だけを動かし、Service は全部モックにする（DB も Docker も使わない）。
 * 確かめるのは、URL・受け取る値・状態コード・返す JSON。全部つないだ動きは *ApiTest で確かめる。
 * モックの組み合わせを1つにそろえ、Spring の起動を1回で済ませる
 */
@WebMvcTest
@Import({SecurityConfig.class, AuthCookies.class})
abstract class ControllerUnitTest {

    static final long ME = 1L;

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    PostService postService;
    @MockitoBean
    CommentService commentService;
    @MockitoBean
    LikeService likeService;
    @MockitoBean
    FollowService followService;
    @MockitoBean
    UserService userService;
    @MockitoBean
    AuthService authService;
    @MockitoBean
    TokenService tokenService;
    @MockitoBean
    JwtTokenProvider jwtTokenProvider;
    @MockitoBean
    LoginUserDetailsService loginUserDetailsService;

    /** ユーザー ME でログインしていることにする */
    static RequestPostProcessor me() {
        return user(new LoginUser(ME, null));
    }
}
