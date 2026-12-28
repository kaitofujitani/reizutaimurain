package com.example.reizutaimurain.repository;

import com.example.reizutaimurain.TestcontainersConfiguration;
import java.time.OffsetDateTime;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Mapper（MyBatis の SQL）のテストの土台。Mapper と DB だけを動かす。
 * つなぐのは Testcontainers が作る使い捨ての PostgreSQL 18 で、テーブルは Flyway が作る（開発用・本番の DB には触れない）。
 * テストは1つずつトランザクションで包まれ、終わると取り消されるので、データは次のテストに残らない。
 * 準備のデータは、テストする SQL を使わずに JdbcTemplate で入れる
 */
@MybatisTest
@Import(TestcontainersConfiguration.class)
abstract class MapperTest {

    static final OffsetDateTime T1 = OffsetDateTime.parse("2026-12-01T00:00:00Z");
    static final OffsetDateTime T2 = OffsetDateTime.parse("2026-12-02T00:00:00Z");
    static final OffsetDateTime T3 = OffsetDateTime.parse("2026-12-03T00:00:00Z");

    @Autowired
    JdbcTemplate jdbc;

    long user(String username) {
        return id("INSERT INTO users (username, display_name, email, password_hash) VALUES (?, ?, ?, 'hash') RETURNING id",
                username, "表示名 " + username, username + "@example.com");
    }

    long post(long userId, OffsetDateTime createdAt) {
        return id("INSERT INTO posts (user_id, body, created_at) VALUES (?, '本文', ?) RETURNING id", userId, createdAt);
    }

    long comment(long postId, long userId, OffsetDateTime createdAt) {
        return id("INSERT INTO comments (post_id, user_id, body, created_at) VALUES (?, ?, 'コメント', ?) RETURNING id",
                postId, userId, createdAt);
    }

    void like(long postId, long userId) {
        jdbc.update("INSERT INTO likes (post_id, user_id) VALUES (?, ?)", postId, userId);
    }

    long follow(long followerId, long followeeId, OffsetDateTime createdAt) {
        return id("INSERT INTO follows (follower_id, followee_id, created_at) VALUES (?, ?, ?) RETURNING id",
                followerId, followeeId, createdAt);
    }

    int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private long id(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
