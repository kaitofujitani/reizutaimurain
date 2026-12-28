package com.example.reizutaimurain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.reizutaimurain.dto.MeResponse;
import com.example.reizutaimurain.dto.SearchPageResponse;
import com.example.reizutaimurain.dto.UpdateProfileRequest;
import com.example.reizutaimurain.entity.User;
import com.example.reizutaimurain.entity.UserView;
import com.example.reizutaimurain.repository.FollowMapper;
import com.example.reizutaimurain.repository.UserMapper;
import com.example.reizutaimurain.storage.ImageStorage;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

/** プロフィール（docs/features/f7-profile.md）・一覧・ユーザー検索（f9-user-search.md）の単体テスト */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final long ME = 1L;
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    @Mock
    private UserMapper userMapper;
    @Mock
    private FollowMapper followMapper;
    @Mock
    private PostService postService;
    @Mock
    private ImageStorage imageStorage;
    @Mock
    private ImageCleanup imageCleanup;
    @InjectMocks
    private UserService userService;

    private static User me() {
        User user = new User();
        user.setId(ME);
        user.setUsername("yamada");
        user.setDisplayName("山田");
        user.setBio("前の自己紹介");
        return user;
    }

    private static List<UserView> users(int count) {
        return LongStream.rangeClosed(1, count).mapToObj(id -> {
            UserView view = new UserView();
            view.setId(id);
            view.setUsername("user" + id);
            view.setFollowId(id);
            view.setFollowedAt(OffsetDateTime.parse("2026-12-28T00:00:00Z"));
            return view;
        }).toList();
    }

    @Test
    void ユーザーがいなければ_見つからないと伝える() {
        when(userMapper.findIdByUsername("nobody")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.profile(ME, "nobody"))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("このユーザーは見つかりませんでした");
    }

    @Test
    void フォローの一覧は_21件目があれば20件目を続きの基準にする() {
        when(userMapper.findIdByUsername("sato")).thenReturn(Optional.of(2L));
        when(followMapper.findList(2L, true, ME, null, null, 21)).thenReturn(users(21));

        var page = userService.follows(ME, "sato", true, null);

        assertThat(page.items()).hasSize(20);
        assertThat(Cursor.decodeOrNull(page.nextCursor()).id()).isEqualTo(20);
    }

    @Nested
    class 検索する {

        @ParameterizedTest
        @ValueSource(strings = {"yama", "@yama", "  @yama  ", "\u00A0@yama\u00A0"})
        void 前後の空白と先頭のアットマークを除いて探す(String q) {
            when(userMapper.search("yama", "yama", ME, 21, 0)).thenReturn(users(1));

            SearchPageResponse page = userService.search(ME, q, 1);

            assertThat(page.items()).hasSize(1);
            assertThat(page.nextPage()).isNull();
        }

        @Test
        void 二ページ目は20件とばして読み_21件目があれば次のページ番号を返す() {
            when(userMapper.search("user", "user", ME, 21, 20)).thenReturn(users(21));

            SearchPageResponse page = userService.search(ME, "user", 2);

            assertThat(page.items()).hasSize(20);
            assertThat(page.nextPage()).isEqualTo(3);
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "  ", "@", "1234567890123456"})
        void キーワードが空か16文字以上なら断り_DBを読まない(String q) {
            assertThatThrownBy(() -> userService.search(ME, q, 1))
                    .isInstanceOf(InvalidInputException.class)
                    .hasMessage("@ を除いて1〜15文字で入力してください");
            verifyNoInteractions(userMapper);
        }

        @ParameterizedTest
        @ValueSource(strings = {"1", "123456789012345"})
        void キーワードは1文字から15文字まで探せる(String q) {
            userService.search(ME, q, 1);

            verify(userMapper).search(q, q, ME, 21, 0);
        }

        @Test
        void ページ番号が1未満なら断る() {
            assertThatThrownBy(() -> userService.search(ME, "yama", 0)).isInstanceOf(InvalidInputException.class);
        }

        @Test
        void LIKEの特別な文字はエスケープする() {
            assertThat(UserService.escapeLike("a_b%c\\d")).isEqualTo("a\\_b\\%c\\\\d");
        }
    }

    @Test
    void 変えるあいだにユーザーが消えていたら_見つからないと伝えて何も保存しない() {
        when(userMapper.findById(ME)).thenReturn(Optional.empty());
        when(userMapper.findByIdForUpdate(ME)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.updateProfile(ME, new UpdateProfileRequest("名前", null)))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> userService.updateAvatar(ME, new MockMultipartFile("image", PNG)))
                .isInstanceOf(NotFoundException.class);

        verify(userMapper, never()).updateProfile(anyLong(), any(), any());
        verifyNoInteractions(imageStorage);
    }

    @Nested
    class プロフィールを変える {

        @Test
        void 前後の空白を除いて保存する() {
            when(userMapper.findById(ME)).thenReturn(Optional.of(me()));

            MeResponse response = userService.updateProfile(ME, new UpdateProfileRequest(" \u00A0新しい名前 ", " 1行目\r\n2行目\u00A0"));

            verify(userMapper).updateProfile(ME, "新しい名前", "1行目\n2行目");
            assertThat(response.displayName()).isEqualTo("新しい名前");
        }

        @Test
        void 送らなかった項目は変えない() {
            when(userMapper.findById(ME)).thenReturn(Optional.of(me()));

            userService.updateProfile(ME, new UpdateProfileRequest("新しい名前", null));

            verify(userMapper).updateProfile(ME, "新しい名前", "前の自己紹介");
        }

        @Test
        void 自己紹介を空にしたら_書いていない状態に戻す() {
            when(userMapper.findById(ME)).thenReturn(Optional.of(me()));

            userService.updateProfile(ME, new UpdateProfileRequest(null, " \n "));

            verify(userMapper).updateProfile(ME, "山田", null);
        }
    }

    @Nested
    class アイコンを変える {

        @Test
        void 新しい画像を保存してから書き換え_古い画像はコミットのあとに消す() {
            User user = me();
            user.setAvatarUrl("avatars/1/old.png");
            when(userMapper.findByIdForUpdate(ME)).thenReturn(Optional.of(user));

            userService.updateAvatar(ME, new MockMultipartFile("image", PNG));

            ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
            verify(imageStorage).put(key.capture(), eq(PNG), eq("image/png"));
            assertThat(key.getValue()).startsWith("avatars/1/").endsWith(".png").isNotEqualTo("avatars/1/old.png");
            verify(userMapper).updateAvatar(ME, key.getValue());
            verify(imageCleanup).deleteAfterCommit(List.of("avatars/1/old.png"));
        }

        @Test
        void はじめてのアイコンなら_消す画像はない() {
            when(userMapper.findByIdForUpdate(ME)).thenReturn(Optional.of(me()));

            userService.updateAvatar(ME, new MockMultipartFile("image", PNG));

            verify(imageCleanup, never()).deleteAfterCommit(any());
        }

        @Test
        void 画像がない_画像でないファイルは断り_何も変えない() {
            assertThatThrownBy(() -> userService.updateAvatar(ME, null)).isInstanceOf(InvalidInputException.class);
            assertThatThrownBy(() -> userService.updateAvatar(ME, new MockMultipartFile("image", "text".getBytes())))
                    .isInstanceOf(InvalidInputException.class);

            verify(userMapper, never()).updateAvatar(anyLong(), any());
            verifyNoInteractions(imageStorage);
        }
    }
}
