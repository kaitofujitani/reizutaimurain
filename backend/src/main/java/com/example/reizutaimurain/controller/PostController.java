package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.dto.PostResponse;
import com.example.reizutaimurain.dto.UpdatePostRequest;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.InvalidInputException;
import com.example.reizutaimurain.service.PostService;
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

    /** A6：multipart/form-data の body（本文）と images（画像。0〜4個、選んだ順）で投稿する */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PostResponse create(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam(name = "body", required = false) String body,
            @RequestParam(name = "images", required = false) List<MultipartFile> images) {
        return postService.create(loginUser.getId(), body, images == null ? List.of() : images);
    }

    /** A7：投稿を1件返す。なければ 404「この投稿は削除されました」 */
    @GetMapping("/{id}")
    public PostResponse get(@AuthenticationPrincipal LoginUser loginUser, @PathVariable long id) {
        return postService.get(loginUser.getId(), id);
    }

    /** A8：本文を編集する。画像は変えられないので、images を送ってきたら 400 */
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
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LoginUser loginUser, @PathVariable long id) {
        postService.delete(loginUser.getId(), id);
    }
}
