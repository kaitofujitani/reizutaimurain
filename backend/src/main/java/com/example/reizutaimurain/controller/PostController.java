package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.dto.PostResponse;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.PostService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** A5 タイムラインを取得する・A6 投稿する（docs/api.md）。ログインしていなければ SecurityConfig が 401 を返す */
@RestController
@RequestMapping("/api/posts")
public class PostController {

    private final PostService postService;

    public PostController(PostService postService) {
        this.postService = postService;
    }

    /** A5：?tab=all（省略時）か following。続きは ?cursor= に前回の nextCursor を付ける */
    @GetMapping
    public PageResponse<PostResponse> timeline(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam(defaultValue = "all") String tab,
            @RequestParam(required = false) String cursor) {
        return postService.timeline(loginUser.getId(), tab, cursor);
    }

    /**
     * A6：multipart/form-data の body（本文）で投稿する。
     * 画像（images）は画像の投稿（F4）を作るときに受け取るようにする
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PostResponse create(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam(name = "body", required = false) String body) {
        return postService.create(loginUser.getId(), body);
    }
}
