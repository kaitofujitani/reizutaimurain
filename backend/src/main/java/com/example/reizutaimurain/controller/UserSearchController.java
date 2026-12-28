package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.config.OpenApiConfig;
import com.example.reizutaimurain.dto.SearchPageResponse;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** A23 ユーザーを検索する（docs/api.md）。キーワードが空・長すぎるときは 400 */
@Tag(name = OpenApiConfig.TAG_USER)
@RestController
@RequestMapping("/api/users")
public class UserSearchController {

    private final UserService userService;

    public UserSearchController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "A23 ユーザーを検索する",
            description = "ユーザー名の部分一致（大文字と小文字は区別しない・先頭の @ は取り除く）。完全一致の人が先頭、残りはユーザー名の順に20件")
    @ApiResponse(responseCode = "200", description = "ユーザーの一覧と次のページ番号")
    @ApiResponse(responseCode = "400", description = "q が空、または @ を除いて15文字を超えている")
    @GetMapping
    public SearchPageResponse search(
            @AuthenticationPrincipal LoginUser loginUser,
            @Parameter(description = "探すユーザー名（一部でよい）") @RequestParam(required = false) String q,
            @Parameter(description = "ページ番号（1から）。続きは前回の nextPage を付ける") @RequestParam(defaultValue = "1") int page) {
        return userService.search(loginUser.getId(), q, page);
    }
}
