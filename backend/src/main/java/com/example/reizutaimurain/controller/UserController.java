package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.config.OpenApiConfig;
import com.example.reizutaimurain.dto.FollowResponse;
import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.dto.PostResponse;
import com.example.reizutaimurain.dto.UserProfileResponse;
import com.example.reizutaimurain.dto.UserSummaryResponse;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.FollowService;
import com.example.reizutaimurain.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = OpenApiConfig.TAG_USER)
@RestController
@RequestMapping("/api/users/{username}")
public class UserController {

    private final UserService userService;
    private final FollowService followService;

    public UserController(UserService userService, FollowService followService) {
        this.userService = userService;
        this.followService = followService;
    }

    @Operation(summary = "A15 プロフィールを取得する", description = "username は大文字と小文字を区別しない")
    @ApiResponse(responseCode = "200", description = "プロフィール")
    @ApiResponse(responseCode = "404", description = "ユーザーがいない（「このユーザーは見つかりませんでした」）")
    @GetMapping
    public UserProfileResponse profile(@AuthenticationPrincipal LoginUser loginUser, @PathVariable String username) {
        return userService.profile(loginUser.getId(), username);
    }

    @Operation(summary = "A16 ユーザーの投稿の一覧を取得する", description = "新しい順に20件")
    @ApiResponse(responseCode = "200", description = "投稿の一覧")
    @ApiResponse(responseCode = "404", description = "ユーザーがいない")
    @GetMapping("/posts")
    public PageResponse<PostResponse> posts(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String username,
            @Parameter(description = "続きを読むときに、前回の nextCursor を付ける") @RequestParam(required = false) String cursor) {
        return userService.posts(loginUser.getId(), username, cursor);
    }

    @Operation(summary = "A19 フォローする", description = "何度呼んでも結果は同じ")
    @ApiResponse(responseCode = "200", description = "変えたあとの状態と相手のフォロワー数")
    @ApiResponse(responseCode = "400", description = "自分自身を指定した")
    @ApiResponse(responseCode = "404", description = "ユーザーがいない")
    @PutMapping("/follow")
    public FollowResponse follow(@AuthenticationPrincipal LoginUser loginUser, @PathVariable String username) {
        return followService.follow(loginUser.getId(), username);
    }

    @Operation(summary = "A20 フォローを解除する", description = "何度呼んでも結果は同じ")
    @ApiResponse(responseCode = "200", description = "変えたあとの状態と相手のフォロワー数")
    @ApiResponse(responseCode = "400", description = "自分自身を指定した")
    @ApiResponse(responseCode = "404", description = "ユーザーがいない")
    @DeleteMapping("/follow")
    public FollowResponse unfollow(@AuthenticationPrincipal LoginUser loginUser, @PathVariable String username) {
        return followService.unfollow(loginUser.getId(), username);
    }

    @Operation(summary = "A21 フォロー中の一覧を取得する", description = "新しくフォローした順に20件")
    @ApiResponse(responseCode = "200", description = "ユーザーの一覧")
    @ApiResponse(responseCode = "404", description = "ユーザーがいない")
    @GetMapping("/following")
    public PageResponse<UserSummaryResponse> following(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String username,
            @Parameter(description = "続きを読むときに、前回の nextCursor を付ける") @RequestParam(required = false) String cursor) {
        return userService.follows(loginUser.getId(), username, false, cursor);
    }

    @Operation(summary = "A22 フォロワーの一覧を取得する", description = "新しくフォローされた順に20件")
    @ApiResponse(responseCode = "200", description = "ユーザーの一覧")
    @ApiResponse(responseCode = "404", description = "ユーザーがいない")
    @GetMapping("/followers")
    public PageResponse<UserSummaryResponse> followers(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String username,
            @Parameter(description = "続きを読むときに、前回の nextCursor を付ける") @RequestParam(required = false) String cursor) {
        return userService.follows(loginUser.getId(), username, true, cursor);
    }
}
