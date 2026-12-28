package com.example.reizutaimurain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.reizutaimurain.dto.LikeResponse;
import com.example.reizutaimurain.repository.LikeMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

/** いいねの決まりごと（docs/features/f6-like.md）の単体テスト。2回いいねしても1件なのは SQL の役目なので LikeMapperTest で確かめる */
@ExtendWith(MockitoExtension.class)
class LikeServiceTest {

    private static final long ME = 1L;
    private static final long POST_ID = 10L;

    @Mock
    private LikeMapper likeMapper;
    @InjectMocks
    private LikeService likeService;

    @Test
    void いいねして_変えたあとの数と状態を返す() {
        when(likeMapper.existsPost(POST_ID)).thenReturn(true);
        when(likeMapper.countByPost(POST_ID)).thenReturn(3L);
        when(likeMapper.exists(POST_ID, ME)).thenReturn(true);

        assertThat(likeService.like(ME, POST_ID)).isEqualTo(new LikeResponse(3, true));

        verify(likeMapper).insert(POST_ID, ME);
    }

    @Test
    void 取り消して_変えたあとの数と状態を返す() {
        when(likeMapper.existsPost(POST_ID)).thenReturn(true);
        when(likeMapper.countByPost(POST_ID)).thenReturn(2L);
        when(likeMapper.exists(POST_ID, ME)).thenReturn(false);

        assertThat(likeService.unlike(ME, POST_ID)).isEqualTo(new LikeResponse(2, false));

        verify(likeMapper).delete(POST_ID, ME);
    }

    @Test
    void 投稿がなければ断り_何も書き込まない() {
        when(likeMapper.existsPost(POST_ID)).thenReturn(false);

        assertThatThrownBy(() -> likeService.like(ME, POST_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("この投稿は削除されました");
        assertThatThrownBy(() -> likeService.unlike(ME, POST_ID)).isInstanceOf(NotFoundException.class);

        verify(likeMapper, never()).insert(anyLong(), anyLong());
        verify(likeMapper, never()).delete(anyLong(), anyLong());
    }

    @Test
    void 確かめたあといいねするまでに投稿が消えても_投稿が削除されたと伝える() {
        when(likeMapper.existsPost(POST_ID)).thenReturn(true);
        doThrow(new DataIntegrityViolationException("外部キーの違反")).when(likeMapper).insert(POST_ID, ME);

        assertThatThrownBy(() -> likeService.like(ME, POST_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("この投稿は削除されました");
    }
}
