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

    public static CommentResponse from(CommentView comment) {
        // avatarUrl：アイコンの変更（F7）を作るときに、S3 の署名付き URL を返すようにする。それまでは null
        return new CommentResponse(
                comment.getId(),
                comment.getPostId(),
                new PostResponse.Author(comment.getAuthorUsername(), comment.getAuthorDisplayName(), null),
                comment.getBody(),
                comment.isMine(),
                comment.getCreatedAt().toInstant());
    }
}
