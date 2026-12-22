package com.example.reizutaimurain.service;

import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.dto.PostResponse;
import com.example.reizutaimurain.entity.Post;
import com.example.reizutaimurain.entity.PostImage;
import com.example.reizutaimurain.entity.PostView;
import com.example.reizutaimurain.repository.PostImageMapper;
import com.example.reizutaimurain.repository.PostMapper;
import com.example.reizutaimurain.storage.ImageStorage;
import com.example.reizutaimurain.validation.TextLength;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/** 投稿（F3：作成・詳細・編集・削除。F4：画像）とタイムライン（F2） */
@Service
public class PostService {

    private static final Logger log = LoggerFactory.getLogger(PostService.class);

    /** 本文の上限（docs/features/f3-post.md「4. 入力のルール」） */
    static final int MAX_BODY_LENGTH = 280;
    static final String BODY_MESSAGE = "1〜280文字で入力してください";
    static final String BAD_REQUEST_MESSAGE = "送られた内容が正しくありません";
    /** 投稿がないとき（A7〜A9）。画面はこの文をそのまま出す（docs/api.md「A7」） */
    static final String DELETED_MESSAGE = "この投稿は削除されました";
    /** 一覧の1回の件数（docs/api.md「2.3 続きの読み込み」） */
    static final int PAGE_SIZE = 20;
    /** 1つの投稿に付けられる画像の枚数（docs/features/f4-image.md「4. 入力のルール」） */
    static final int MAX_IMAGES = 4;
    static final String TOO_MANY_IMAGES_MESSAGE = "画像は4枚までです";

    private final PostMapper postMapper;
    private final PostImageMapper postImageMapper;
    private final ImageStorage imageStorage;

    public PostService(PostMapper postMapper, PostImageMapper postImageMapper, ImageStorage imageStorage) {
        this.postMapper = postMapper;
        this.postImageMapper = postImageMapper;
        this.imageStorage = imageStorage;
    }

    /**
     * 投稿する（A6）。本文のルールは validBody、画像のルールは UploadedImage。
     * 画像は全部を確かめてから保存する。posts → S3 → post_images の順に保存し、
     * 途中で失敗したらデータベースを取り消して、S3 に保存した画像も消す（docs/features/f4-image.md「3. 処理の流れ」）
     */
    @Transactional
    public PostResponse create(long userId, String body, List<MultipartFile> files) {
        String text = validBody(body);
        if (files.size() > MAX_IMAGES) {
            throw new InvalidInputException(TOO_MANY_IMAGES_MESSAGE);
        }
        List<UploadedImage> images = files.stream().map(UploadedImage::from).toList();

        Post post = new Post();
        post.setUserId(userId);
        post.setBody(text);
        postMapper.insert(post);

        if (!images.isEmpty()) {
            List<String> keys = new ArrayList<>();
            deleteImagesUnlessCommitted(keys);
            for (int i = 0; i < images.size(); i++) {
                UploadedImage image = images.get(i);
                String key = "posts/%d/%d.%s".formatted(post.getId(), i + 1, image.type().extension());
                // 保存の途中で失敗したときも消せるよう、保存する前に覚えておく
                keys.add(key);
                imageStorage.put(key, image.bytes(), image.type().contentType());
            }
            postImageMapper.insertAll(post.getId(), keys);
        }
        return view(post.getId(), userId);
    }

    /** トランザクションが取り消されたら（例外・コミットの失敗）、S3 に保存した画像を消す */
    private void deleteImagesUnlessCommitted(List<String> keys) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    deleteImagesQuietly(keys);
                }
            }
        });
    }

    /** S3 の画像を消す。失敗してもログに残すだけにする（docs/api.md「A9」） */
    private void deleteImagesQuietly(List<String> keys) {
        try {
            imageStorage.delete(keys);
        } catch (RuntimeException e) {
            log.warn("cannot delete images {}", keys, e);
        }
    }

    /** 投稿を1件読む（A7）。なければ 404「この投稿は削除されました」 */
    public PostResponse get(long userId, long postId) {
        return view(postId, userId);
    }

    /**
     * 本文を編集する（A8）。他人の投稿なら 403、なければ 404、本文のルール違反なら 400。
     * 本文が今と同じなら何も変えない（「編集済み」にしない。docs/features/f3-post.md「3.3」）
     */
    @Transactional
    public PostResponse update(long userId, long postId, String body) {
        Post post = findOwnPost(userId, postId);
        String text = validBody(body);
        if (!text.equals(post.getBody())) {
            postMapper.updateBody(postId, text);
        }
        return view(postId, userId);
    }

    /**
     * 投稿を削除する（A9）。画像・コメント・いいねも一緒に消える。他人の投稿なら 403、なければ 404。
     * S3 の画像は、データベースから消し終わってから消す。失敗しても投稿の削除は取り消さない（画像はだれからも見えなくなるため）
     */
    @Transactional
    public void delete(long userId, long postId) {
        findOwnPost(userId, postId);
        List<String> keys = postImageMapper.findKeys(postId);
        postMapper.delete(postId);
        if (!keys.isEmpty()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteImagesQuietly(keys);
                }
            });
        }
    }

    /** ログイン中のユーザーの投稿を読む。なければ 404、他人の投稿なら 403 */
    private Post findOwnPost(long userId, long postId) {
        Post post = postMapper.findByIdForUpdate(postId).orElseThrow(() -> new NotFoundException(DELETED_MESSAGE));
        if (post.getUserId() != userId) {
            throw new ForbiddenException();
        }
        return post;
    }

    private PostResponse view(long postId, long userId) {
        PostView post = postMapper.findView(postId, userId).orElseThrow(() -> new NotFoundException(DELETED_MESSAGE));
        return responses(List.of(post)).getFirst();
    }

    /**
     * 投稿に画像を付けて返す形にする。画像は全部の投稿の分を1回の SQL で読み（N+1 にしない）、
     * 表示用には署名付き URL を作る（docs/database.md「一覧で1件ごとに SQL を呼ばない」）
     */
    private List<PostResponse> responses(List<PostView> posts) {
        if (posts.isEmpty()) {
            return List.of();
        }
        Map<Long, List<PostResponse.Image>> images = postImageMapper
                .findByPostIds(posts.stream().map(PostView::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(
                        PostImage::getPostId,
                        Collectors.mapping(
                                image -> new PostResponse.Image(imageStorage.url(image.getImageUrl()), image.getPosition()),
                                Collectors.toList())));
        return posts.stream().map(post -> PostResponse.from(post, images.getOrDefault(post.getId(), List.of()))).toList();
    }

    /**
     * 本文を確かめ、保存する形にして返す。入力どおりに保存する（改行だけは \n にそろえる）。
     * 空白と改行だけの本文は空として扱い、文字数は見た目の1文字を1文字として数える。ルール違反なら 400
     */
    static String validBody(String body) {
        if (body == null) {
            throw new InvalidInputException(BODY_MESSAGE);
        }
        String text = TextLength.normalizeNewlines(body);
        if (TextLength.isBlank(text) || TextLength.graphemes(text) > MAX_BODY_LENGTH) {
            throw new InvalidInputException(BODY_MESSAGE);
        }
        return text;
    }

    /**
     * タイムライン（A5）を新しい順に20件読む。
     *
     * @param tab    "all"（すべて）か "following"（自分とフォローしている人）。ほかは 400
     * @param cursor 続きを読むときに、前回の nextCursor。最初は null
     */
    public PageResponse<PostResponse> timeline(long userId, String tab, String cursor) {
        boolean following = switch (tab) {
            case "all" -> false;
            case "following" -> true;
            default -> throw new InvalidInputException(BAD_REQUEST_MESSAGE);
        };
        Cursor after = Cursor.decodeOrNull(cursor);
        return page(postMapper.findTimeline(
                userId, following,
                after == null ? null : after.createdAt(),
                after == null ? null : after.id(),
                PAGE_SIZE + 1));
    }

    /** ユーザーの投稿の一覧（A16）を新しい順に20件読む。ユーザーがいるかは呼ぶ側（UserService）が確かめる */
    public PageResponse<PostResponse> byAuthor(long userId, long authorId, String cursor) {
        Cursor after = Cursor.decodeOrNull(cursor);
        return page(postMapper.findByAuthor(
                authorId, userId,
                after == null ? null : after.createdAt(),
                after == null ? null : after.id(),
                PAGE_SIZE + 1));
    }

    /** 21件まで読んだ結果を20件にし、21件目があれば続きの基準（nextCursor）を付ける */
    private PageResponse<PostResponse> page(List<PostView> rows) {
        boolean hasMore = rows.size() > PAGE_SIZE;
        List<PostView> page = hasMore ? rows.subList(0, PAGE_SIZE) : rows;
        String nextCursor = hasMore ? new Cursor(page.getLast().getCreatedAt(), page.getLast().getId()).encode() : null;
        return new PageResponse<>(responses(page), nextCursor);
    }
}
