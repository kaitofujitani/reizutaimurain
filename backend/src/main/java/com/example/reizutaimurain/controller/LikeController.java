package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.dto.LikeResponse;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.LikeService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A13 いいねする・A14 いいねを取り消す（docs/api.md）。どちらも変えたあとのいいね数と状態を返す */
@RestController
@RequestMapping("/api/posts/{id}/like")
public class LikeController {

    private final LikeService likeService;

    public LikeController(LikeService likeService) {
        this.likeService = likeService;
    }

    @PutMapping
    public LikeResponse like(@AuthenticationPrincipal LoginUser loginUser, @PathVariable long id) {
        return likeService.like(loginUser.getId(), id);
    }

    @DeleteMapping
    public LikeResponse unlike(@AuthenticationPrincipal LoginUser loginUser, @PathVariable long id) {
        return likeService.unlike(loginUser.getId(), id);
    }
}
