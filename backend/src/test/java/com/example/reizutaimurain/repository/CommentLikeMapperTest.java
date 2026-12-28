package com.example.reizutaimurain.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.reizutaimurain.entity.CommentView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/** comments・likes の SQL のテスト */
class CommentLikeMapperTest extends MapperTest {

    @Autowired
    private CommentMapper commentMapper;
    @Autowired
    private LikeMapper likeMapper;

    private long me;
    private long sato;
    private long postId;

    @BeforeEach
    void setUp() {
        me = user("me");
        sato = user("sato");
        postId = post(sato, T1);
    }

    @Test
    void コメントを保存して読める() {
        long id = commentMapper.insert(postId, me, "コメントです");

        CommentView view = commentMapper.findView(id, me).orElseThrow();
        assertThat(view.getPostId()).isEqualTo(postId);
        assertThat(view.getBody()).isEqualTo("コメントです");
        assertThat(view.getAuthorUsername()).isEqualTo("me");
        assertThat(view.isMine()).isTrue();
        assertThat(commentMapper.findView(id, sato).orElseThrow().isMine()).isFalse();
        assertThat(commentMapper.findUserIdForUpdate(id)).contains(me);
    }

    @Test
    void コメントは古い順で_続きは前回の最後より新しいものだけ() {
        long newest = comment(postId, me, T3);
        long same1 = comment(postId, me, T2);
        long same2 = comment(postId, sato, T2);
        comment(post(me, T1), me, T1); // ほかの投稿のコメント

        assertThat(commentMapper.findByPost(postId, me, null, null, 10))
                .extracting(CommentView::getId).containsExactly(same1, same2, newest);
        assertThat(commentMapper.findByPost(postId, me, T2, same1, 10))
                .extracting(CommentView::getId).containsExactly(same2, newest);
        assertThat(commentMapper.findByPost(postId, me, null, null, 1))
                .extracting(CommentView::getId).containsExactly(same1);
    }

    @Test
    void 指定したコメントだけを消す() {
        long target = comment(postId, me, T1);
        long other = comment(postId, me, T2);

        commentMapper.delete(target);

        assertThat(commentMapper.findUserIdForUpdate(target)).isEmpty();
        assertThat(commentMapper.findUserIdForUpdate(other)).isPresent();
    }

    @Test
    void 投稿があるかを確かめる() {
        assertThat(commentMapper.existsPost(postId)).isTrue();
        assertThat(commentMapper.existsPost(-1)).isFalse();
        assertThat(likeMapper.existsPost(postId)).isTrue();
        assertThat(likeMapper.existsPost(-1)).isFalse();
    }

    @Test
    void ない投稿へのコメントは_DBが断る() {
        // Service は、この例外を「この投稿は削除されました」に変える
        assertThatThrownBy(() -> commentMapper.insert(-1, me, "コメント"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void ない投稿へのいいねは_DBが断る() {
        assertThatThrownBy(() -> likeMapper.insert(-1, me)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 同じ人が2回いいねしても1件だけで_エラーにならない() {
        likeMapper.insert(postId, me);
        likeMapper.insert(postId, me);
        likeMapper.insert(postId, sato);

        assertThat(likeMapper.countByPost(postId)).isEqualTo(2);
        assertThat(likeMapper.exists(postId, me)).isTrue();
    }

    @Test
    void 取り消すと自分のいいねだけが消え_していなくてもエラーにならない() {
        like(postId, me);
        like(postId, sato);

        likeMapper.delete(postId, me);
        likeMapper.delete(postId, me);

        assertThat(likeMapper.exists(postId, me)).isFalse();
        assertThat(likeMapper.exists(postId, sato)).isTrue();
        assertThat(likeMapper.countByPost(postId)).isEqualTo(1);
    }
}
