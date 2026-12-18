package com.example.reizutaimurain.repository;

import com.example.reizutaimurain.entity.User;
import com.example.reizutaimurain.entity.UserView;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** users テーブルの読み書き。SQL は src/main/resources/mapper/UserMapper.xml に書く */
@Mapper
public interface UserMapper {

    Optional<User> findById(long id);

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

    /** 1件追加する。採番した id を user に入れる */
    void insert(User user);
}
