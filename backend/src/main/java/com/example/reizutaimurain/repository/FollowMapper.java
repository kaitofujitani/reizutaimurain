package com.example.reizutaimurain.repository;

import com.example.reizutaimurain.entity.UserView;
import java.time.OffsetDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** follows テーブルの読み書き。SQL は src/main/resources/mapper/FollowMapper.xml に書く */
@Mapper
public interface FollowMapper {

    /** フォローする。すでにフォロー中なら何もしない（ユニーク制約にぶつかっても、エラーにしない） */
    void insert(@Param("followerId") long followerId, @Param("followeeId") long followeeId);

    /** フォローを解除する。フォローしていなければ何もしない */
    void delete(@Param("followerId") long followerId, @Param("followeeId") long followeeId);

    boolean exists(@Param("followerId") long followerId, @Param("followeeId") long followeeId);

    long countFollowers(long userId);

    /**
     * 一覧（A21・A22）。新しくフォローした順に limit 件まで読む。
     *
     * @param followers       true ならフォロワー（userId をフォローしている人）、false ならフォロー中（userId がフォローしている人）
     * @param cursorCreatedAt 続きを読むとき、前回の最後のフォローの日時。最初は null
     * @param cursorId        続きを読むとき、前回の最後のフォローの id。最初は null
     */
    List<UserView> findList(
            @Param("userId") long userId,
            @Param("followers") boolean followers,
            @Param("currentUserId") long currentUserId,
            @Param("cursorCreatedAt") OffsetDateTime cursorCreatedAt,
            @Param("cursorId") Long cursorId,
            @Param("limit") int limit);
}
