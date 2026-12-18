package com.example.reizutaimurain.repository;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** likes テーブルの読み書き。SQL は src/main/resources/mapper/LikeMapper.xml に書く */
@Mapper
public interface LikeMapper {

    /** 投稿があるか */
    boolean existsPost(long postId);

    /** いいねする。すでにいいね済みなら何もしない（ユニーク制約にぶつかっても、エラーにしない） */
    void insert(@Param("postId") long postId, @Param("userId") long userId);

    /** いいねを取り消す。いいねしていなければ何もしない */
    void delete(@Param("postId") long postId, @Param("userId") long userId);

    long countByPost(long postId);

    boolean exists(@Param("postId") long postId, @Param("userId") long userId);
}
