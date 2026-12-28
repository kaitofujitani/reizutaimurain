package com.example.reizutaimurain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.reizutaimurain.dto.CommentResponse;
import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.entity.CommentView;
import com.example.reizutaimurain.repository.CommentMapper;
import com.example.reizutaimurain.storage.ImageStorage;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

/** コメントの決まりごと（docs/features/f5-comment.md）の単体テスト。DB はモックにする */
@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    private static final long ME = 1L;
    private static final long OTHER = 2L;
    private static final long POST_ID = 10L;
    private static final long COMMENT_ID = 100L;

    @Mock
    private CommentMapper commentMapper;
    @Mock
    private ImageStorage imageStorage;
    @InjectMocks
    private CommentService commentService;

    private static CommentView view(long id) {
        CommentView view = new CommentView();
        view.setId(id);
        view.setPostId(POST_ID);
        view.setCreatedAt(OffsetDateTime.parse("2026-12-28T00:00:00Z"));
        return view;
    }

    @Test
    void 改行をLFにそろえて保存し_作ったコメントを返す() {
        when(commentMapper.existsPost(POST_ID)).thenReturn(true);
        when(commentMapper.insert(POST_ID, ME, "1行目\n2行目")).thenReturn(COMMENT_ID);
        when(commentMapper.findView(COMMENT_ID, ME)).thenReturn(Optional.of(view(COMMENT_ID)));

        CommentResponse response = commentService.create(ME, POST_ID, "1行目\r\n2行目");

        assertThat(response.id()).isEqualTo(COMMENT_ID);
    }

    @Test
    void 本文が281文字なら断り_DBに触らない() {
        assertThatThrownBy(() -> commentService.create(ME, POST_ID, "あ".repeat(281)))
                .isInstanceOf(InvalidInputException.class)
                .hasMessage("1〜280文字で入力してください");
        verifyNoInteractions(commentMapper);
    }

    @Test
    void 投稿がなければ_投稿が削除されたと伝える() {
        when(commentMapper.existsPost(POST_ID)).thenReturn(false);

        assertThatThrownBy(() -> commentService.create(ME, POST_ID, "本文"))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("この投稿は削除されました");
        assertThatThrownBy(() -> commentService.list(ME, POST_ID, null)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void 確かめたあと保存するまでに投稿が消えても_投稿が削除されたと伝える() {
        // 本物の DB では起こしにくいタイミングも、モックなら再現できる
        when(commentMapper.existsPost(POST_ID)).thenReturn(true);
        when(commentMapper.insert(POST_ID, ME, "本文")).thenThrow(new DataIntegrityViolationException("外部キーの違反"));

        assertThatThrownBy(() -> commentService.create(ME, POST_ID, "本文"))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("この投稿は削除されました");
    }

    @Test
    void 自分のコメントは削除できる() {
        when(commentMapper.findUserIdForUpdate(COMMENT_ID)).thenReturn(Optional.of(ME));

        commentService.delete(ME, COMMENT_ID);

        verify(commentMapper).delete(COMMENT_ID);
    }

    @Test
    void 他人のコメントは断り_消さない() {
        when(commentMapper.findUserIdForUpdate(COMMENT_ID)).thenReturn(Optional.of(OTHER));

        assertThatThrownBy(() -> commentService.delete(ME, COMMENT_ID)).isInstanceOf(ForbiddenException.class);

        verify(commentMapper, never()).delete(anyLong());
    }

    @Test
    void コメントがなければ_コメントが削除されたと伝える() {
        when(commentMapper.findUserIdForUpdate(COMMENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> commentService.delete(ME, COMMENT_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("このコメントは削除されました");
    }

    @Test
    void 二十一件あれば20件だけ返し_20件目を続きの基準にする() {
        when(commentMapper.existsPost(POST_ID)).thenReturn(true);
        when(commentMapper.findByPost(POST_ID, ME, null, null, 21))
                .thenReturn(LongStream.rangeClosed(1, 21).mapToObj(CommentServiceTest::view).toList());

        PageResponse<CommentResponse> page = commentService.list(ME, POST_ID, null);

        assertThat(page.items()).hasSize(20);
        assertThat(Cursor.decodeOrNull(page.nextCursor()).id()).isEqualTo(20);
    }

    @Test
    void 二十件までなら続きはない() {
        when(commentMapper.existsPost(POST_ID)).thenReturn(true);
        when(commentMapper.findByPost(POST_ID, ME, null, null, 21)).thenReturn(List.of(view(1)));

        assertThat(commentService.list(ME, POST_ID, null).nextCursor()).isNull();
    }
}
