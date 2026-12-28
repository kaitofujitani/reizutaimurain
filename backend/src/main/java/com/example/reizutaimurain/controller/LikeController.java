package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.config.OpenApiConfig;
import com.example.reizutaimurain.dto.LikeResponse;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.LikeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A13 いいねする・A14 いいねを取り消す（docs/api.md）。どちらも変えたあとのいいね数と状態を返す */
@Tag(name = OpenApiConfig.TAG_LIKE)
@RestController
@RequestMapping("/api/posts/{id}/like")
public class LikeController {

    private final LikeService likeService;

    public LikeController(LikeService likeService) {
        this.likeService = likeService;
    }

    @Operation(summary = "A13 いいねする", description = "何度呼んでも結果は同じ（いいね済みでもエラーにしない）")
    @ApiResponse(responseCode = "200", description = "変えたあとのいいね数と状態")
    @ApiResponse(responseCode = "404", description = "投稿がない")
    @PutMapping
    public LikeResponse like(@AuthenticationPrincipal LoginUser loginUser, @PathVariable long id) {
        return likeService.like(loginUser.getId(), id);
    }

    @Operation(summary = "A14 いいねを取り消す", description = "何度呼んでも結果は同じ（いいねしていなくてもエラーにしない）")
    @ApiResponse(responseCode = "200", description = "変えたあとのいいね数と状態")
    @ApiResponse(responseCode = "404", description = "投稿がない")
    @DeleteMapping
    public LikeResponse unlike(@AuthenticationPrincipal LoginUser loginUser, @PathVariable long id) {
        return likeService.unlike(loginUser.getId(), id);
    }
}
