package com.example.reizutaimurain.dto;

import com.example.reizutaimurain.entity.PostView;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 投稿（docs/api.md「2.4 よく返すデータの形」の Post）。
 * インプレッション数・リツイートの数は持っていないので返さない
 */
public record PostResponse(
        long id,
        Author author,
        String body,
        List<Image> images,
        long commentCount,
        long likeCount,
        boolean likedByMe,
        boolean mine,
        Instant createdAt,
        Instant editedAt) {

    /** 投稿者 */
    public record Author(String username, String displayName, String avatarUrl) {
    }

    /** 画像（署名付き URL と表示順） */
    public record Image(String url, int position) {
    }

    /** images は署名付き URL にした画像（表示の順）。画像がなければ空 */
    public static PostResponse from(PostView post, List<Image> images) {
        // avatarUrl：アイコンの変更（F7-2）を作るときに、S3 の署名付き URL を返すようにする。それまでは null
        return new PostResponse(
                post.getId(),
                new Author(post.getAuthorUsername(), post.getAuthorDisplayName(), null),
                post.getBody(),
                images,
                post.getCommentCount(),
                post.getLikeCount(),
                post.isLikedByMe(),
                post.isMine(),
                toInstant(post.getCreatedAt()),
                toInstant(post.getEditedAt()));
    }

    /** 日時は UTC の ISO 8601（"2026-12-14T01:00:00Z"）で返す（docs/api.md「2. 共通のルール」） */
    private static Instant toInstant(OffsetDateTime dateTime) {
        return dateTime == null ? null : dateTime.toInstant();
    }
}
