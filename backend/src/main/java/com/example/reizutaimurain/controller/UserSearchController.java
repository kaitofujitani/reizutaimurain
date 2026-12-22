package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.dto.SearchPageResponse;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** A23 ユーザーを検索する（docs/api.md）。キーワードが空・長すぎるときは 400 */
@RestController
@RequestMapping("/api/users")
public class UserSearchController {

    private final UserService userService;

    public UserSearchController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public SearchPageResponse search(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page) {
        return userService.search(loginUser.getId(), q, page);
    }
}
