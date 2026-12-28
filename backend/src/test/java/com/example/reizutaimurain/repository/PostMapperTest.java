package com.example.reizutaimurain.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.example.reizutaimurain.entity.Post;
import com.example.reizutaimurain.entity.PostImage;
import com.example.reizutaimurain.entity.PostView;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** posts・post_images の SQL のテスト */
class PostMapperTest extends MapperTest {

    @Autowired
    private PostMapper postMapper;
    @Autowired
    private PostImageMapper postImageMapper;

    private long me;
    private long sato;

    @BeforeEach
    void setUp() {
        me = user("me");
        sato = user("sato");
    }

    @Test
    void 保存すると_採番したidが入り_同じ内容を読める() {
        Post post = new Post();
        post.setUserId(me);
        post.setBody("絵文字👍と\n改行");

        postMapper.insert(post);

        assertThat(post.getId()).isNotNull();
        assertThat(postMapper.findByIdForUpdate(post.getId())).hasValueSatisfying(saved -> {
            assertThat(saved.getUserId()).isEqualTo(me);
            assertThat(saved.getBody()).isEqualTo("絵文字👍と\n改行");
            assertThat(saved.getCreatedAt()).isNotNull();
            assertThat(saved.getEditedAt()).isNull();
        });
    }

    @Test
    void 投稿者_件数_見ている人から見た状態を付けて読む() {
        long postId = post(sato, T1);
        comment(postId, me, T2);
        comment(postId, sato, T3);
        like(postId, me);

        PostView mine = postMapper.findView(postId, me).orElseThrow();
        assertThat(mine.getAuthorUsername()).isEqualTo("sato");
        assertThat(mine.getAuthorDisplayName()).isEqualTo("表示名 sato");
        assertThat(mine.getCommentCount()).isEqualTo(2);
        assertThat(mine.getLikeCount()).isEqualTo(1);
        assertThat(mine.isLikedByMe()).isTrue();
        assertThat(mine.isMine()).isFalse();

        PostView satos = postMapper.findView(postId, sato).orElseThrow();
        assertThat(satos.isLikedByMe()).isFalse();
        assertThat(satos.isMine()).isTrue();
    }

    @Test
    void なければ空() {
        assertThat(postMapper.findView(-1, me)).isEmpty();
        assertThat(postMapper.findByIdForUpdate(-1)).isEmpty();
    }

    @Test
    void 本文を書き換えると_編集日時が付き_ほかの投稿は変わらない() {
        long target = post(me, T1);
        long other = post(me, T1);

        postMapper.updateBody(target, "新しい本文");

        Post updated = postMapper.findByIdForUpdate(target).orElseThrow();
        assertThat(updated.getBody()).isEqualTo("新しい本文");
        assertThat(updated.getEditedAt()).isNotNull();
        assertThat(updated.getCreatedAt().toInstant()).isEqualTo(T1.toInstant());
        assertThat(postMapper.findByIdForUpdate(other).orElseThrow().getBody()).isEqualTo("本文");
    }

    @Test
    void 投稿を消すと_コメント_いいね_画像も一緒に消える() {
        long postId = post(me, T1);
        comment(postId, sato, T2);
        like(postId, sato);
        postImageMapper.insertAll(postId, List.of("posts/1/1.png"));

        postMapper.delete(postId);

        assertThat(count("posts")).isZero();
        assertThat(count("comments")).isZero();
        assertThat(count("likes")).isZero();
        assertThat(count("post_images")).isZero();
    }

    @Test
    void すべてのタブは新しい順で_同じ日時ならidの大きい順() {
        long old = post(me, T1);
        long same1 = post(sato, T2);
        long same2 = post(me, T2);

        assertThat(ids(postMapper.findTimeline(me, false, null, null, 10))).containsExactly(same2, same1, old);
    }

    @Test
    void フォロー中のタブは_自分とフォローしている人の投稿だけ() {
        long stranger = user("stranger");
        follow(me, sato, T1);
        // 自分をフォローしているだけの人の投稿は出さない
        follow(stranger, me, T1);
        long mine = post(me, T1);
        long satos = post(sato, T2);
        post(stranger, T3);

        assertThat(ids(postMapper.findTimeline(me, true, null, null, 10))).containsExactly(satos, mine);
    }

    @Test
    void 続きは_前回の最後の投稿より古いものだけを_件数の上限まで読む() {
        long oldest = post(me, T1);
        long same1 = post(me, T2);
        long same2 = post(me, T2);
        post(me, T3);

        // 同じ日時の投稿の途中から続けても、抜けたり重なったりしない
        assertThat(ids(postMapper.findTimeline(me, false, T2, same2, 10))).containsExactly(same1, oldest);
        assertThat(ids(postMapper.findTimeline(me, true, T2, same2, 10))).containsExactly(same1, oldest);
        assertThat(ids(postMapper.findByAuthor(me, me, T2, same2, 1))).containsExactly(same1);
    }

    @Test
    void ユーザーの投稿の一覧には_ほかの人の投稿を出さない() {
        long satos = post(sato, T1);
        post(me, T2);

        assertThat(ids(postMapper.findByAuthor(sato, me, null, null, 10))).containsExactly(satos);
    }

    @Test
    void 画像は渡した順に1から番号を付け_投稿ごとに順番どおり読む() {
        long first = post(me, T1);
        long second = post(me, T2);
        long noImage = post(me, T3);
        postImageMapper.insertAll(first, List.of("a", "b"));
        postImageMapper.insertAll(second, List.of("c"));

        assertThat(postImageMapper.findByPostIds(List.of(second, first, noImage)))
                .extracting(PostImage::getPostId, PostImage::getImageUrl, PostImage::getPosition)
                .containsExactly(
                        tuple(first, "a", 1),
                        tuple(first, "b", 2),
                        tuple(second, "c", 1));
        assertThat(postImageMapper.findKeys(first)).containsExactly("a", "b");
        assertThat(postImageMapper.findKeys(noImage)).isEmpty();
    }

    private static List<Long> ids(List<PostView> posts) {
        return posts.stream().map(PostView::getId).toList();
    }
}
