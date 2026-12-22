package com.example.reizutaimurain.dto;

import com.example.reizutaimurain.entity.CommentView;
import java.time.Instant;

/** コメント（docs/api.md「2.4 よく返すデータの形」の Comment） */
public record CommentResponse(
        long id,
        long postId,
        PostResponse.Author author,
        String body,
        boolean mine,
        Instant createdAt) {

    /** avatarUrl は投稿者のアイコンの署名付き URL（未設定なら null） */
    public static CommentResponse from(CommentView comment, String avatarUrl) {
        return new CommentResponse(
                comment.getId(),
                comment.getPostId(),
                new PostResponse.Author(comment.getAuthorUsername(), comment.getAuthorDisplayName(), avatarUrl),
                comment.getBody(),
                comment.isMine(),
                comment.getCreatedAt().toInstant());
    }
}
