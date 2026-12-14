package com.example.reizutaimurain.repository;

import com.example.reizutaimurain.entity.User;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;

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

    /** 1件追加する。採番した id を user に入れる */
    void insert(User user);
}
