package com.example.reizutaimurain.repository;

import com.example.reizutaimurain.entity.Post;
import com.example.reizutaimurain.entity.PostView;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** posts テーブルの読み書き。SQL は src/main/resources/mapper/PostMapper.xml に書く */
@Mapper
public interface PostMapper {

    /** 1件追加する。採番した id を post に入れる */
    void insert(Post post);

    /** 1件を、ログイン中のユーザーから見た形で読む */
    Optional<PostView> findView(@Param("id") long id, @Param("currentUserId") long currentUserId);

    /** 1件を読む（編集・削除の前に、だれの投稿かを確かめる）。行を消されないよう、トランザクションの終わりまで押さえる */
    Optional<Post> findByIdForUpdate(long id);

    /** 本文を書き換え、編集日時（edited_at）と更新日時を今にする */
    void updateBody(@Param("id") long id, @Param("body") String body);

    /** 1件削除する。画像（post_images）・コメント・いいねは外部キーの ON DELETE CASCADE で一緒に消える */
    void delete(long id);

    /**
     * タイムライン（A5）。新しい順に limit 件まで読む。
     *
     * @param following       true なら自分とフォローしている人の投稿だけ（「フォロー中」タブ）
     * @param cursorCreatedAt 続きを読むとき、前回の最後の投稿の日時。最初は null
     * @param cursorId        続きを読むとき、前回の最後の投稿の id。最初は null
     */
    List<PostView> findTimeline(
            @Param("currentUserId") long currentUserId,
            @Param("following") boolean following,
            @Param("cursorCreatedAt") OffsetDateTime cursorCreatedAt,
            @Param("cursorId") Long cursorId,
            @Param("limit") int limit);

    /** ユーザーの投稿の一覧（A16）。新しい順に limit 件まで読む。続きの読み込みは findTimeline と同じ */
    List<PostView> findByAuthor(
            @Param("authorId") long authorId,
            @Param("currentUserId") long currentUserId,
            @Param("cursorCreatedAt") OffsetDateTime cursorCreatedAt,
            @Param("cursorId") Long cursorId,
            @Param("limit") int limit);
}
