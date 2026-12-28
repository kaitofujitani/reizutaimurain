package com.example.reizutaimurain.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.reizutaimurain.entity.User;
import com.example.reizutaimurain.entity.UserView;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

/** users・follows の SQL のテスト */
class UserFollowMapperTest extends MapperTest {

    @Autowired
    private UserMapper userMapper;
    @Autowired
    private FollowMapper followMapper;

    private long me;
    private long sato;

    @BeforeEach
    void setUp() {
        me = user("me");
        sato = user("Sato_1");
    }

    private static User newUser(String username, String email) {
        User user = new User();
        user.setUsername(username);
        user.setDisplayName("新しい人");
        user.setEmail(email);
        user.setPasswordHash("hash");
        return user;
    }

    @Test
    void 登録すると_採番したidが入り_読み直せる() {
        User user = newUser("tanaka", "tanaka@example.com");

        userMapper.insert(user);

        User saved = userMapper.findById(user.getId()).orElseThrow();
        assertThat(saved.getUsername()).isEqualTo("tanaka");
        assertThat(saved.getDisplayName()).isEqualTo("新しい人");
        assertThat(saved.getPasswordHash()).isEqualTo("hash");
        assertThat(saved.getBio()).isNull();
        assertThat(saved.getAvatarUrl()).isNull();
    }

    @Test
    void ユーザー名とメールアドレスは_大文字と小文字を区別せずに探す() {
        assertThat(userMapper.findIdByUsername("sATO_1")).contains(sato);
        assertThat(userMapper.existsByUsername("SATO_1")).isTrue();
        assertThat(userMapper.existsByUsername("sato")).isFalse();
        assertThat(userMapper.existsByEmail("SATO_1@EXAMPLE.COM")).isTrue();
        assertThat(userMapper.findByEmail("sato_1@example.com").orElseThrow().getId()).isEqualTo(sato);
    }

    @Test
    void 大文字と小文字だけが違うユーザー名は_DBが断る() {
        // AuthService は、このインデックスの名前でどちらの欄かを見分ける
        assertThatThrownBy(() -> userMapper.insert(newUser("SATO_1", "other@example.com")))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("users_username_lower_key");
    }

    @Test
    void 大文字と小文字だけが違うメールアドレスは_DBが断る() {
        assertThatThrownBy(() -> userMapper.insert(newUser("other", "SATO_1@example.com")))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("users_email_lower_key");
    }

    @Test
    void プロフィールとアイコンは_本人の分だけを書き換える() {
        userMapper.updateProfile(me, "新しい名前", null);
        userMapper.updateAvatar(me, "avatars/1/a.png");

        User updated = userMapper.findById(me).orElseThrow();
        assertThat(updated.getDisplayName()).isEqualTo("新しい名前");
        assertThat(updated.getBio()).isNull();
        assertThat(updated.getAvatarUrl()).isEqualTo("avatars/1/a.png");
        User other = userMapper.findById(sato).orElseThrow();
        assertThat(other.getDisplayName()).isEqualTo("表示名 Sato_1");
        assertThat(other.getAvatarUrl()).isNull();
    }

    @Test
    void プロフィールの件数は_フォロー数とフォロワー数を取り違えない() {
        long suzuki = user("suzuki");
        follow(me, sato, T1);
        follow(suzuki, sato, T1);
        follow(sato, me, T1);

        UserView profile = userMapper.findProfile(sato, me).orElseThrow();

        assertThat(profile.getFollowingCount()).isEqualTo(1);
        assertThat(profile.getFollowerCount()).isEqualTo(2);
        assertThat(profile.isFollowedByMe()).isTrue();
        assertThat(profile.isMe()).isFalse();
        assertThat(userMapper.findProfile(me, me).orElseThrow().isMe()).isTrue();
    }

    @Test
    void 検索は部分一致で_完全一致の人を先頭に_残りは名前の順() {
        user("bob_x");
        user("abob");
        user("BOB");

        assertThat(search("bob", "bob", 10, 0)).containsExactly("BOB", "abob", "bob_x");
        assertThat(search("bob", "bob", 1, 1)).containsExactly("abob");
    }

    @Test
    void エスケープしたアンダーバーは_ただの文字として探す() {
        user("sato");

        assertThat(search("_", "\\_", 10, 0)).containsExactly("Sato_1");
    }

    @Test
    void 二回フォローしても1件だけで_解除は何度でもできる() {
        followMapper.insert(me, sato);
        followMapper.insert(me, sato);
        assertThat(followMapper.countFollowers(sato)).isEqualTo(1);
        assertThat(followMapper.exists(me, sato)).isTrue();
        // 逆向き（相手が自分を）にはならない
        assertThat(followMapper.exists(sato, me)).isFalse();

        followMapper.delete(me, sato);
        followMapper.delete(me, sato);
        assertThat(followMapper.exists(me, sato)).isFalse();
    }

    @Test
    void 自分自身のフォローは_DBも断る() {
        assertThatThrownBy(() -> followMapper.insert(me, me)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 一覧は新しくフォローした順で_フォロー中とフォロワーを取り違えない() {
        long suzuki = user("suzuki");
        follow(me, sato, T1);
        long latest = follow(me, suzuki, T2);
        follow(sato, me, T3);

        assertThat(names(followMapper.findList(me, false, me, null, null, 10))).containsExactly("suzuki", "Sato_1");
        assertThat(names(followMapper.findList(me, true, me, null, null, 10))).containsExactly("Sato_1");
        // 続きは、前回の最後のフォローより古いものだけ
        assertThat(names(followMapper.findList(me, false, me, T2, latest, 10))).containsExactly("Sato_1");
    }

    private List<String> search(String keyword, String escaped, int limit, long offset) {
        return names(userMapper.search(keyword, escaped, me, limit, offset));
    }

    private static List<String> names(List<UserView> users) {
        return users.stream().map(UserView::getUsername).toList();
    }
}
