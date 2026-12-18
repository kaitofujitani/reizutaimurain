package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.dto.FollowResponse;
import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.dto.PostResponse;
import com.example.reizutaimurain.dto.UserProfileResponse;
import com.example.reizutaimurain.dto.UserSummaryResponse;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.FollowService;
import com.example.reizutaimurain.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * A15 プロフィール・A16 ユーザーの投稿・A19 フォロー・A20 解除・A21 フォロー中の一覧・A22 フォロワーの一覧（docs/api.md）。
 * ユーザーがいなければ 404「このユーザーは見つかりませんでした」
 */
@RestController
@RequestMapping("/api/users/{username}")
public class UserController {

    private final UserService userService;
    private final FollowService followService;

    public UserController(UserService userService, FollowService followService) {
        this.userService = userService;
        this.followService = followService;
    }

    @GetMapping
    public UserProfileResponse profile(@AuthenticationPrincipal LoginUser loginUser, @PathVariable String username) {
        return userService.profile(loginUser.getId(), username);
    }

    @GetMapping("/posts")
    public PageResponse<PostResponse> posts(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String username,
            @RequestParam(required = false) String cursor) {
        return userService.posts(loginUser.getId(), username, cursor);
    }

    @PutMapping("/follow")
    public FollowResponse follow(@AuthenticationPrincipal LoginUser loginUser, @PathVariable String username) {
        return followService.follow(loginUser.getId(), username);
    }

    @DeleteMapping("/follow")
    public FollowResponse unfollow(@AuthenticationPrincipal LoginUser loginUser, @PathVariable String username) {
        return followService.unfollow(loginUser.getId(), username);
    }

    @GetMapping("/following")
    public PageResponse<UserSummaryResponse> following(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String username,
            @RequestParam(required = false) String cursor) {
        return userService.follows(loginUser.getId(), username, false, cursor);
    }

    @GetMapping("/followers")
    public PageResponse<UserSummaryResponse> followers(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String username,
            @RequestParam(required = false) String cursor) {
        return userService.follows(loginUser.getId(), username, true, cursor);
    }
}
