package com.example.reizutaimurain.service;

import com.example.reizutaimurain.dto.CommentResponse;
import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.entity.CommentView;
import com.example.reizutaimurain.repository.CommentMapper;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** コメント（F5）。本文のルールは投稿と同じ（docs/features/f5-comment.md「4. 入力のルール」） */
@Service
public class CommentService {

    /** コメントがないとき（A12） */
    static final String COMMENT_DELETED_MESSAGE = "このコメントは削除されました";

    private final CommentMapper commentMapper;

    public CommentService(CommentMapper commentMapper) {
        this.commentMapper = commentMapper;
    }

    /** コメントの一覧（A10）を古い順に20件読む。投稿がなければ 404 */
    public PageResponse<CommentResponse> list(long userId, long postId, String cursor) {
        requirePost(postId);
        Cursor after = Cursor.decodeOrNull(cursor);
        // 1件多く読み、21件目があれば続きがあると分かる
        List<CommentView> rows = commentMapper.findByPost(
                postId, userId,
                after == null ? null : after.createdAt(),
                after == null ? null : after.id(),
                PostService.PAGE_SIZE + 1);
        boolean hasMore = rows.size() > PostService.PAGE_SIZE;
        List<CommentView> page = hasMore ? rows.subList(0, PostService.PAGE_SIZE) : rows;
        String nextCursor = hasMore ? new Cursor(page.getLast().getCreatedAt(), page.getLast().getId()).encode() : null;
        return new PageResponse<>(page.stream().map(CommentResponse::from).toList(), nextCursor);
    }

    /** コメントする（A11）。本文のルール違反なら 400、投稿がなければ 404 */
    @Transactional
    public CommentResponse create(long userId, long postId, String body) {
        String text = PostService.validBody(body);
        requirePost(postId);
        long id;
        try {
            id = commentMapper.insert(postId, userId, text);
        } catch (DataIntegrityViolationException e) {
            // 確かめたあと、保存するまでのあいだに投稿が削除された（外部キーの違反）
            throw new NotFoundException(PostService.DELETED_MESSAGE);
        }
        return CommentResponse.from(commentMapper.findView(id, userId).orElseThrow());
    }

    /** コメントを削除する（A12）。自分のコメントでなければ 403（投稿者でも他人のコメントは消せない）、なければ 404 */
    @Transactional
    public void delete(long userId, long commentId) {
        long ownerId = commentMapper.findUserIdForUpdate(commentId)
                .orElseThrow(() -> new NotFoundException(COMMENT_DELETED_MESSAGE));
        if (ownerId != userId) {
            throw new ForbiddenException();
        }
        commentMapper.delete(commentId);
    }

    private void requirePost(long postId) {
        if (!commentMapper.existsPost(postId)) {
            throw new NotFoundException(PostService.DELETED_MESSAGE);
        }
    }
}
