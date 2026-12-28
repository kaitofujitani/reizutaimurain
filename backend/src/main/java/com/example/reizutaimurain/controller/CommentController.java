package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.config.OpenApiConfig;
import com.example.reizutaimurain.dto.CommentRequest;
import com.example.reizutaimurain.dto.CommentResponse;
import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.CommentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = OpenApiConfig.TAG_COMMENT)
@RestController
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    /** A10：古い順に20件。続きは ?cursor= に前回の nextCursor を付ける */
    @Operation(summary = "A10 コメントの一覧を取得する", description = "古い順に20件。続きは cursor に前回の nextCursor を付ける")
    @ApiResponse(responseCode = "200", description = "コメントの一覧")
    @ApiResponse(responseCode = "404", description = "投稿がない")
    @GetMapping("/api/posts/{id}/comments")
    public PageResponse<CommentResponse> list(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable long id,
            @Parameter(description = "続きを読むときに、前回の nextCursor を付ける") @RequestParam(required = false) String cursor) {
        return commentService.list(loginUser.getId(), id, cursor);
    }

    /** A11：本文（1〜280文字）でコメントする */
    @Operation(summary = "A11 コメントする", description = "本文は1〜280文字")
    @ApiResponse(responseCode = "201", description = "作ったコメント")
    @ApiResponse(responseCode = "400", description = "本文のルール違反")
    @ApiResponse(responseCode = "404", description = "投稿がない")
    @PostMapping("/api/posts/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse create(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable long id,
            @RequestBody CommentRequest request) {
        return commentService.create(loginUser.getId(), id, request.body());
    }

    /** A12：自分のコメントだけ削除できる */
    @Operation(summary = "A12 コメントを削除する", description = "自分のコメントだけ削除できる（投稿者でも他人のコメントは消せない）")
    @ApiResponse(responseCode = "204", description = "削除した")
    @ApiResponse(responseCode = "403", description = "自分のコメントではない、または CSRF 対策のトークンがない")
    @ApiResponse(responseCode = "404", description = "コメントがない")
    @DeleteMapping("/api/comments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LoginUser loginUser, @PathVariable long id) {
        commentService.delete(loginUser.getId(), id);
    }
}
