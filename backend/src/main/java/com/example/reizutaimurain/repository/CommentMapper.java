package com.example.reizutaimurain.repository;

import com.example.reizutaimurain.entity.CommentView;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** comments テーブルの読み書き。SQL は src/main/resources/mapper/CommentMapper.xml に書く */
@Mapper
public interface CommentMapper {

    /** 投稿があるか */
    boolean existsPost(long postId);

    /** 1件追加して、採番した id を返す */
    long insert(@Param("postId") long postId, @Param("userId") long userId, @Param("body") String body);

    /** 1件を、ログイン中のユーザーから見た形で読む */
    Optional<CommentView> findView(@Param("id") long id, @Param("currentUserId") long currentUserId);

    /**
     * 投稿のコメントを古い順に limit 件まで読む（A10）。
     *
     * @param cursorCreatedAt 続きを読むとき、前回の最後のコメントの日時。最初は null
     * @param cursorId        続きを読むとき、前回の最後のコメントの id。最初は null
     */
    List<CommentView> findByPost(
            @Param("postId") long postId,
            @Param("currentUserId") long currentUserId,
            @Param("cursorCreatedAt") OffsetDateTime cursorCreatedAt,
            @Param("cursorId") Long cursorId,
            @Param("limit") int limit);

    /** コメントした人の id。削除の前に確かめる。行を消されないよう、トランザクションの終わりまで押さえる */
    Optional<Long> findUserIdForUpdate(long id);

    void delete(long id);
}
