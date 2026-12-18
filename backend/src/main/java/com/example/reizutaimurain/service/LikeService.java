package com.example.reizutaimurain.service;

import com.example.reizutaimurain.dto.LikeResponse;
import com.example.reizutaimurain.repository.LikeMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * いいね（F6）。何度呼んでも結果が同じになるようにする（docs/api.md「A13・A14」）。
 * すでにいいね済みでもう一度いいねしても、いいねしていないのに取り消しても、エラーにせず今の状態を返す
 */
@Service
public class LikeService {

    private final LikeMapper likeMapper;

    public LikeService(LikeMapper likeMapper) {
        this.likeMapper = likeMapper;
    }

    /** いいねする（A13）。投稿がなければ 404 */
    @Transactional
    public LikeResponse like(long userId, long postId) {
        requirePost(postId);
        try {
            likeMapper.insert(postId, userId);
        } catch (DataIntegrityViolationException e) {
            // 確かめたあと、いいねするまでのあいだに投稿が削除された（外部キーの違反）
            throw new NotFoundException(PostService.DELETED_MESSAGE);
        }
        return state(userId, postId);
    }

    /** いいねを取り消す（A14）。投稿がなければ 404 */
    @Transactional
    public LikeResponse unlike(long userId, long postId) {
        requirePost(postId);
        likeMapper.delete(postId, userId);
        return state(userId, postId);
    }

    private void requirePost(long postId) {
        if (!likeMapper.existsPost(postId)) {
            throw new NotFoundException(PostService.DELETED_MESSAGE);
        }
    }

    private LikeResponse state(long userId, long postId) {
        return new LikeResponse(likeMapper.countByPost(postId), likeMapper.exists(postId, userId));
    }
}
