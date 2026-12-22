package com.example.reizutaimurain.repository;

import com.example.reizutaimurain.entity.User;
import com.example.reizutaimurain.entity.UserView;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** users テーブルの読み書き。SQL は src/main/resources/mapper/UserMapper.xml に書く */
@Mapper
public interface UserMapper {

    Optional<User> findById(long id);

    /** 1件を読み、アイコンを変え終わるまで行を押さえる（同時に変えたときに古い画像を消し損ねないため） */
    Optional<User> findByIdForUpdate(long id);

    /** メールアドレスで探す（大文字と小文字を区別しない） */
    Optional<User> findByEmail(String email);

    /** ユーザー名が使われているか（大文字と小文字を区別しない） */
    boolean existsByUsername(String username);

    /** メールアドレスが使われているか（大文字と小文字を区別しない） */
    boolean existsByEmail(String email);

    /** ユーザー名でユーザーの id を探す（大文字と小文字を区別しない） */
    Optional<Long> findIdByUsername(String username);

    /** プロフィール（A15）。フォロー数・フォロワー数と、ログイン中のユーザーから見た状態も読む */
    Optional<UserView> findProfile(@Param("id") long id, @Param("currentUserId") long currentUserId);

    /**
     * ユーザー名にキーワードを含むユーザー（A23）。keyword は並び順（完全一致を先頭）に、
     * escapedKeyword（% _ \ をエスケープしたもの）は部分一致に使う
     */
    List<UserView> search(
            @Param("keyword") String keyword,
            @Param("escapedKeyword") String escapedKeyword,
            @Param("currentUserId") long currentUserId,
            @Param("limit") int limit,
            @Param("offset") long offset);

    /** 表示名・自己紹介を書き換える（A17） */
    void updateProfile(@Param("id") long id, @Param("displayName") String displayName, @Param("bio") String bio);

    /** アイコン（S3 のオブジェクトキー）を書き換える（A18） */
    void updateAvatar(@Param("id") long id, @Param("avatarUrl") String avatarUrl);

    /** 1件追加する。採番した id を user に入れる */
    void insert(User user);
}
