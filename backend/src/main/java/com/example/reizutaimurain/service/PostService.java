package com.example.reizutaimurain.service;

import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.dto.PostResponse;
import com.example.reizutaimurain.entity.Post;
import com.example.reizutaimurain.entity.PostView;
import com.example.reizutaimurain.repository.PostMapper;
import com.example.reizutaimurain.validation.TextLength;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 投稿（F3）とタイムライン（F2） */
@Service
public class PostService {

    /** 本文の上限（docs/features/f3-post.md「4. 入力のルール」） */
    static final int MAX_BODY_LENGTH = 280;
    static final String BODY_MESSAGE = "1〜280文字で入力してください";
    static final String BAD_REQUEST_MESSAGE = "送られた内容が正しくありません";
    /** 一覧の1回の件数（docs/api.md「2.3 続きの読み込み」） */
    static final int PAGE_SIZE = 20;

    private final PostMapper postMapper;

    public PostService(PostMapper postMapper) {
        this.postMapper = postMapper;
    }

    /**
     * 投稿する（A6）。本文は入力どおりに保存する（改行だけは \n にそろえる）。
     * 空白と改行だけの本文は空として扱い、文字数は見た目の1文字を1文字として数える
     */
    @Transactional
    public PostResponse create(long userId, String body) {
        if (body == null) {
            throw new InvalidInputException(BODY_MESSAGE);
        }
        String text = TextLength.normalizeNewlines(body);
        if (TextLength.isBlank(text) || TextLength.graphemes(text) > MAX_BODY_LENGTH) {
            throw new InvalidInputException(BODY_MESSAGE);
        }
        Post post = new Post();
        post.setUserId(userId);
        post.setBody(text);
        postMapper.insert(post);
        return PostResponse.from(postMapper.findView(post.getId(), userId).orElseThrow());
    }

    /**
     * タイムライン（A5）を新しい順に20件読む。
     *
     * @param tab    "all"（すべて）か "following"（自分とフォローしている人）。ほかは 400
     * @param cursor 続きを読むときに、前回の nextCursor。最初は null
     */
    public PageResponse<PostResponse> timeline(long userId, String tab, String cursor) {
        boolean following = switch (tab) {
            case "all" -> false;
            case "following" -> true;
            default -> throw new InvalidInputException(BAD_REQUEST_MESSAGE);
        };
        Cursor after = cursor == null || cursor.isEmpty() ? null : Cursor.decode(cursor);

        // 1件多く読み、21件目があれば続きがあると分かる
        List<PostView> rows = postMapper.findTimeline(
                userId, following,
                after == null ? null : after.createdAt(),
                after == null ? null : after.id(),
                PAGE_SIZE + 1);
        boolean hasMore = rows.size() > PAGE_SIZE;
        List<PostView> page = hasMore ? rows.subList(0, PAGE_SIZE) : rows;

        String nextCursor = hasMore ? Cursor.of(page.getLast()).encode() : null;
        return new PageResponse<>(page.stream().map(PostResponse::from).toList(), nextCursor);
    }

    /**
     * 続きの読み込みの基準（最後の1件の日時と id）。画面には中身を使わせないので、まとめて Base64 にする
     * （docs/api.md「2.3 続きの読み込み」）
     */
    record Cursor(OffsetDateTime createdAt, long id) {

        static Cursor of(PostView post) {
            return new Cursor(post.getCreatedAt(), post.getId());
        }

        String encode() {
            String raw = createdAt.toInstant() + "|" + id;
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        }

        /** 形が正しくなければ 400 */
        static Cursor decode(String value) {
            try {
                String raw = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
                String[] parts = raw.split("\\|", 2);
                Instant createdAt = Instant.parse(parts[0]);
                return new Cursor(OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC), Long.parseLong(parts[1]));
            } catch (RuntimeException e) {
                throw new InvalidInputException(BAD_REQUEST_MESSAGE);
            }
        }
    }
}
