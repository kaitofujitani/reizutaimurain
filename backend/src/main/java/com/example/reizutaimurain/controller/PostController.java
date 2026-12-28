package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.config.OpenApiConfig;
import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.dto.PostResponse;
import com.example.reizutaimurain.dto.UpdatePostRequest;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.InvalidInputException;
import com.example.reizutaimurain.service.PostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** A5 タイムライン・A6 投稿・A7 投稿の取得・A8 編集・A9 削除（docs/api.md）。ログインしていなければ SecurityConfig が 401 を返す */
@Tag(name = OpenApiConfig.TAG_POST)
@RestController
@RequestMapping("/api/posts")
public class PostController {

    private final PostService postService;

    public PostController(PostService postService) {
        this.postService = postService;
    }

    /** A5：?tab=all（省略時）か following。続きは ?cursor= に前回の nextCursor を付ける */
    @Operation(summary = "A5 タイムラインを取得する", description = "新しい順に20件。続きは cursor に前回の nextCursor を付ける")
    @ApiResponse(responseCode = "200", description = "投稿の一覧")
    @ApiResponse(responseCode = "400", description = "tab が all・following 以外、または cursor が正しくない")
    @GetMapping
    public PageResponse<PostResponse> timeline(
            @AuthenticationPrincipal LoginUser loginUser,
            @Parameter(description = "all（すべて）か following（自分とフォローしている人）") @RequestParam(defaultValue = "all") String tab,
            @Parameter(description = "続きを読むときに、前回の nextCursor を付ける") @RequestParam(required = false) String cursor) {
        return postService.timeline(loginUser.getId(), tab, cursor);
    }

    /** A6：multipart/form-data の body（本文）と images（画像。0〜4個、選んだ順）で投稿する */
    @Operation(summary = "A6 投稿する", description = "multipart/form-data の body（本文。1〜280文字）と images（画像。0〜4個、選んだ順）で投稿する")
    @ApiResponse(responseCode = "201", description = "作った投稿")
    @ApiResponse(responseCode = "400", description = "本文が空・280文字超、画像が5個以上・形式が違う")
    @ApiResponse(responseCode = "413", description = "画像が5MBを超えている")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PostResponse create(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam(name = "body", required = false) String body,
            @RequestParam(name = "images", required = false) List<MultipartFile> images) {
        return postService.create(loginUser.getId(), body, images == null ? List.of() : images);
    }

    /** A7：投稿を1件返す。なければ 404「この投稿は削除されました」 */
    @Operation(summary = "A7 投稿を1件取得する")
    @ApiResponse(responseCode = "200", description = "投稿")
    @ApiResponse(responseCode = "404", description = "投稿がない（「この投稿は削除されました」）")
    @GetMapping("/{id}")
    public PostResponse get(@AuthenticationPrincipal LoginUser loginUser, @PathVariable long id) {
        return postService.get(loginUser.getId(), id);
    }

    /** A8：本文を編集する。画像は変えられないので、images を送ってきたら 400 */
    @Operation(summary = "A8 投稿の本文を編集する", description = "変えられるのは本文だけ。本文が今と同じなら何も変えない")
    @ApiResponse(responseCode = "200", description = "変えたあとの投稿")
    @ApiResponse(responseCode = "400", description = "本文のルール違反、または images を送った")
    @ApiResponse(responseCode = "403", description = "自分の投稿ではない、または CSRF 対策のトークンがない")
    @ApiResponse(responseCode = "404", description = "投稿がない")
    @PatchMapping("/{id}")
    public PostResponse update(
            @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable long id,
            @RequestBody UpdatePostRequest request) {
        if (request.images() != null) {
            throw new InvalidInputException("編集できるのは本文だけです");
        }
        return postService.update(loginUser.getId(), id, request.body());
    }

    /** A9：投稿を削除する。コメント・いいねも一緒に消える */
    @Operation(summary = "A9 投稿を削除する", description = "画像・コメント・いいねも一緒に消える")
    @ApiResponse(responseCode = "204", description = "削除した")
    @ApiResponse(responseCode = "403", description = "自分の投稿ではない、または CSRF 対策のトークンがない")
    @ApiResponse(responseCode = "404", description = "投稿がない")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LoginUser loginUser, @PathVariable long id) {
        postService.delete(loginUser.getId(), id);
    }
}
