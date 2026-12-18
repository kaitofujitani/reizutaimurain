package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.dto.CommentRequest;
import com.example.reizutaimurain.dto.CommentResponse;
import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.CommentService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** A10 コメントの一覧・A11 コメントする・A12 コメントを削除する（docs/api.md） */
@RestController
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    /** A10：古い順に20件。続きは ?cursor= に前回の nextCursor を付ける */
    @GetMapping("/api/posts/{id}/comments")
    public PageResponse<CommentResponse> list(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable long id,
            @RequestParam(required = false) String cursor) {
        return commentService.list(loginUser.getId(), id, cursor);
    }

    /** A11：本文（1〜280文字）でコメントする */
    @PostMapping("/api/posts/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse create(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable long id,
            @RequestBody CommentRequest request) {
        return commentService.create(loginUser.getId(), id, request.body());
    }

    /** A12：自分のコメントだけ削除できる */
    @DeleteMapping("/api/comments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LoginUser loginUser, @PathVariable long id) {
        commentService.delete(loginUser.getId(), id);
    }
}
