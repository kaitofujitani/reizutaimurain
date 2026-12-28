package com.example.reizutaimurain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.dto.PostResponse;
import com.example.reizutaimurain.entity.Post;
import com.example.reizutaimurain.entity.PostView;
import com.example.reizutaimurain.repository.PostImageMapper;
import com.example.reizutaimurain.repository.PostMapper;
import com.example.reizutaimurain.storage.ImageStorage;
import java.time.OffsetDateTime;
import java.util.Collections;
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
import org.springframework.web.multipart.MultipartFile;

/**
 * 投稿の決まりごと（docs/features/f3-post.md）の単体テスト。
 * DB と S3 はモック（偽物）にし、PostService の判断だけを確かめる。SQL・トランザクションは PostApiTest で確かめる
 */
@ExtendWith(MockitoExtension.class)
class PostServiceTest {

    private static final long ME = 1L;
    private static final long OTHER = 2L;
    private static final long POST_ID = 10L;

    @Mock
    private PostMapper postMapper;
    @Mock
    private PostImageMapper postImageMapper;
    @Mock
    private ImageStorage imageStorage;
    @Mock
    private ImageCleanup imageCleanup;

    /** 上の4つのモックを渡して作った、テストする本物 */
    @InjectMocks
    private PostService postService;

    private static Post post(long userId, String body) {
        Post post = new Post();
        post.setId(POST_ID);
        post.setUserId(userId);
        post.setBody(body);
        return post;
    }

    private static PostView view(long id) {
        PostView view = new PostView();
        view.setId(id);
        view.setCreatedAt(OffsetDateTime.parse("2026-12-28T00:00:00Z"));
        return view;
    }

    @Nested
    class 投稿する {

        /** DB の代わりに、保存した投稿に id を付け、読み直せるようにする */
        private void savable() {
            doAnswer(invocation -> {
                invocation.<Post>getArgument(0).setId(POST_ID);
                return null;
            }).when(postMapper).insert(any());
            when(postMapper.findView(POST_ID, ME)).thenReturn(Optional.of(view(POST_ID)));
        }

        @Test
        void ログイン中のユーザーの投稿として_改行をLFにそろえて保存する() {
            savable();

            PostResponse response = postService.create(ME, "1行目\r\n2行目", List.of());

            ArgumentCaptor<Post> saved = ArgumentCaptor.forClass(Post.class);
            verify(postMapper).insert(saved.capture());
            assertThat(saved.getValue().getUserId()).isEqualTo(ME);
            assertThat(saved.getValue().getBody()).isEqualTo("1行目\n2行目");
            assertThat(response.id()).isEqualTo(POST_ID);
            verify(imageStorage, never()).put(any(), any(), any());
        }

        @ParameterizedTest
        @ValueSource(ints = {1, 280})
        void 本文は1文字から280文字まで保存できる(int length) {
            savable();

            postService.create(ME, "あ".repeat(length), List.of());

            verify(postMapper).insert(any());
        }

        @Test
        void 本文が281文字なら断り_保存しない() {
            assertInvalidBody("あ".repeat(281));
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", " \n\u3000"})
        void 本文がない_空白と改行だけなら断り_保存しない(String body) {
            assertInvalidBody(body);
        }

        private void assertInvalidBody(String body) {
            assertThatThrownBy(() -> postService.create(ME, body, List.of()))
                    .isInstanceOf(InvalidInputException.class)
                    .hasMessage("1〜280文字で入力してください");
            verifyNoInteractions(postMapper);
        }

        @Test
        void 画像が5枚なら断り_投稿も画像も保存しない() {
            MultipartFile image = new MockMultipartFile("images", new byte[] {1});

            assertThatThrownBy(() -> postService.create(ME, "本文", Collections.nCopies(5, image)))
                    .isInstanceOf(InvalidInputException.class)
                    .hasMessage("画像は4枚までです");
            verifyNoInteractions(postMapper, imageStorage);
        }
    }

    @Nested
    class 編集する {

        @Test
        void 自分の投稿の本文を書き換える() {
            when(postMapper.findByIdForUpdate(POST_ID)).thenReturn(Optional.of(post(ME, "前")));
            when(postMapper.findView(POST_ID, ME)).thenReturn(Optional.of(view(POST_ID)));

            postService.update(ME, POST_ID, "後");

            verify(postMapper).updateBody(POST_ID, "後");
        }

        @Test
        void 本文が今と同じなら書き換えない() {
            when(postMapper.findByIdForUpdate(POST_ID)).thenReturn(Optional.of(post(ME, "同じ")));
            when(postMapper.findView(POST_ID, ME)).thenReturn(Optional.of(view(POST_ID)));

            postService.update(ME, POST_ID, "同じ");

            verify(postMapper, never()).updateBody(anyLong(), anyString());
        }

        @Test
        void 他人の投稿なら断り_書き換えない() {
            when(postMapper.findByIdForUpdate(POST_ID)).thenReturn(Optional.of(post(OTHER, "前")));

            assertThatThrownBy(() -> postService.update(ME, POST_ID, "後")).isInstanceOf(ForbiddenException.class);

            verify(postMapper, never()).updateBody(anyLong(), anyString());
        }
    }

    @Nested
    class 削除する {

        @Test
        void 自分の投稿を消し_画像の後片付けも頼む() {
            List<String> keys = List.of("posts/10/1.png");
            when(postMapper.findByIdForUpdate(POST_ID)).thenReturn(Optional.of(post(ME, "本文")));
            when(postImageMapper.findKeys(POST_ID)).thenReturn(keys);

            postService.delete(ME, POST_ID);

            verify(postMapper).delete(POST_ID);
            verify(imageCleanup).deleteAfterCommit(keys);
        }

        @Test
        void 他人の投稿なら断り_投稿も画像も消さない() {
            when(postMapper.findByIdForUpdate(POST_ID)).thenReturn(Optional.of(post(OTHER, "本文")));

            assertThatThrownBy(() -> postService.delete(ME, POST_ID)).isInstanceOf(ForbiddenException.class);

            verify(postMapper, never()).delete(anyLong());
            verifyNoInteractions(imageCleanup);
        }

        @Test
        void 投稿がなければ_削除されましたと伝える() {
            when(postMapper.findByIdForUpdate(POST_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> postService.delete(ME, POST_ID))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessage("この投稿は削除されました");

            verify(postMapper, never()).delete(anyLong());
        }
    }

    @Nested
    class タイムラインを読む {

        /** DB から count 件が新しい順に返ってきたことにする（id は count〜1） */
        private void found(int count) {
            List<PostView> rows = LongStream.range(0, count).mapToObj(i -> view(count - i)).toList();
            // 続きがあるかを知るため、20件より1件多く読む
            when(postMapper.findTimeline(ME, false, null, null, 21)).thenReturn(rows);
        }

        @Test
        void ちょうど20件なら続きはない() {
            found(20);

            PageResponse<PostResponse> page = postService.timeline(ME, "all", null);

            assertThat(page.items()).hasSize(20);
            assertThat(page.nextCursor()).isNull();
        }

        @Test
        void 二十一件あれば20件だけ返し_20件目を続きの基準にする() {
            found(21);

            PageResponse<PostResponse> page = postService.timeline(ME, "all", null);

            assertThat(page.items()).hasSize(20);
            // id は 21〜1 なので、20件目は 2
            assertThat(page.items().getLast().id()).isEqualTo(2);
            assertThat(Cursor.decodeOrNull(page.nextCursor()).id()).isEqualTo(2);
        }

        @Test
        void 知らないタブなら断り_DBを読まない() {
            assertThatThrownBy(() -> postService.timeline(ME, "unknown", null))
                    .isInstanceOf(InvalidInputException.class);
            verifyNoInteractions(postMapper);
        }
    }
}
