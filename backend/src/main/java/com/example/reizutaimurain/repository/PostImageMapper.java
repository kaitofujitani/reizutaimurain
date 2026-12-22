package com.example.reizutaimurain.repository;

import com.example.reizutaimurain.entity.PostImage;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** post_images テーブルの読み書き。SQL は src/main/resources/mapper/PostImageMapper.xml に書く */
@Mapper
public interface PostImageMapper {

    /** 投稿の画像のオブジェクトキーを、並べた順（keys の1つ目が position 1）でまとめて追加する */
    void insertAll(@Param("postId") long postId, @Param("keys") List<String> keys);

    /** 複数の投稿の画像を1回で読む（一覧で N+1 にしないため）。投稿ごとに position の順 */
    List<PostImage> findByPostIds(@Param("postIds") List<Long> postIds);

    /** 投稿の画像のオブジェクトキー（投稿を消すときに S3 からも消すため） */
    List<String> findKeys(long postId);
}
