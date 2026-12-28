package com.example.reizutaimurain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.reizutaimurain.dto.FollowResponse;
import com.example.reizutaimurain.repository.FollowMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** フォローの決まりごと（docs/features/f8-follow.md）の単体テスト */
@ExtendWith(MockitoExtension.class)
class FollowServiceTest {

    private static final long ME = 1L;
    private static final long OTHER = 2L;

    @Mock
    private FollowMapper followMapper;
    @Mock
    private UserService userService;
    @InjectMocks
    private FollowService followService;

    @Test
    void フォローして_変えたあとの状態と相手のフォロワー数を返す() {
        when(userService.findId("sato")).thenReturn(OTHER);
        when(followMapper.exists(ME, OTHER)).thenReturn(true);
        when(followMapper.countFollowers(OTHER)).thenReturn(5L);

        assertThat(followService.follow(ME, "sato")).isEqualTo(new FollowResponse(true, 5));

        // 「自分が相手を」の向きで書き込む
        verify(followMapper).insert(ME, OTHER);
    }

    @Test
    void 解除して_変えたあとの状態と相手のフォロワー数を返す() {
        when(userService.findId("sato")).thenReturn(OTHER);
        when(followMapper.exists(ME, OTHER)).thenReturn(false);
        when(followMapper.countFollowers(OTHER)).thenReturn(4L);

        assertThat(followService.unfollow(ME, "sato")).isEqualTo(new FollowResponse(false, 4));

        verify(followMapper).delete(ME, OTHER);
    }

    @Test
    void 自分自身はフォローも解除もできない() {
        when(userService.findId("me")).thenReturn(ME);

        assertThatThrownBy(() -> followService.follow(ME, "me"))
                .isInstanceOf(InvalidInputException.class)
                .hasMessage("自分自身はフォローできません");
        assertThatThrownBy(() -> followService.unfollow(ME, "me")).isInstanceOf(InvalidInputException.class);

        verifyNoInteractions(followMapper);
    }
}
