package com.example.reizutaimurain.service;

import com.example.reizutaimurain.dto.MeResponse;
import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.dto.PostResponse;
import com.example.reizutaimurain.dto.SearchPageResponse;
import com.example.reizutaimurain.dto.UpdateProfileRequest;
import com.example.reizutaimurain.dto.UserProfileResponse;
import com.example.reizutaimurain.dto.UserSummaryResponse;
import com.example.reizutaimurain.entity.User;
import com.example.reizutaimurain.entity.UserView;
import com.example.reizutaimurain.repository.FollowMapper;
import com.example.reizutaimurain.repository.UserMapper;
import com.example.reizutaimurain.storage.ImageStorage;
import com.example.reizutaimurain.validation.TextLength;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** プロフィールの表示（F7-1）・編集（F7-2。表示名・自己紹介・アイコン）、フォロー中・フォロワーの一覧（F8-4）と、ユーザー検索（F9）。ユーザー名は大文字と小文字を区別しない */
@Service
public class UserService {

    /** ユーザーがいないとき（docs/api.md「A15」） */
    static final String NOT_FOUND_MESSAGE = "このユーザーは見つかりませんでした";

    /** 検索のキーワードの上限（ユーザー名の最大の長さ） */
    static final int MAX_SEARCH_LENGTH = 15;

    /** キーワードが空・長すぎるとき */
    static final String SEARCH_LENGTH_MESSAGE = "@ を除いて1〜15文字で入力してください";

    private final UserMapper userMapper;
    private final FollowMapper followMapper;
    private final PostService postService;
    private final ImageStorage imageStorage;
    private final ImageCleanup imageCleanup;

    public UserService(UserMapper userMapper, FollowMapper followMapper, PostService postService,
            ImageStorage imageStorage, ImageCleanup imageCleanup) {
        this.userMapper = userMapper;
        this.followMapper = followMapper;
        this.postService = postService;
        this.imageStorage = imageStorage;
        this.imageCleanup = imageCleanup;
    }

    /** プロフィール（A15）。いなければ 404 */
    public UserProfileResponse profile(long userId, String username) {
        long id = findId(username);
        UserView user = userMapper.findProfile(id, userId).orElseThrow();
        return UserProfileResponse.from(user, imageStorage.urlOrNull(user.getAvatarUrl()));
    }

    /** 一覧用のユーザーの形にする。アイコンは署名付き URL にする */
    private UserSummaryResponse summary(UserView user) {
        return UserSummaryResponse.from(user, imageStorage.urlOrNull(user.getAvatarUrl()));
    }

    private MeResponse me(User user) {
        return MeResponse.from(user, imageStorage.urlOrNull(user.getAvatarUrl()));
    }

    /** ユーザーの投稿の一覧（A16）。新しい順に20件 */
    public PageResponse<PostResponse> posts(long userId, String username, String cursor) {
        return postService.byAuthor(userId, findId(username), cursor);
    }

    /** フォロー中（followers = false）・フォロワー（true）の一覧（A21・A22）。新しくフォローした順に20件 */
    public PageResponse<UserSummaryResponse> follows(long userId, String username, boolean followers, String cursor) {
        long id = findId(username);
        Cursor after = Cursor.decodeOrNull(cursor);
        List<UserView> rows = followMapper.findList(
                id, followers, userId,
                after == null ? null : after.createdAt(),
                after == null ? null : after.id(),
                PostService.PAGE_SIZE + 1);
        boolean hasMore = rows.size() > PostService.PAGE_SIZE;
        List<UserView> page = hasMore ? rows.subList(0, PostService.PAGE_SIZE) : rows;
        String nextCursor = hasMore ? new Cursor(page.getLast().getFollowedAt(), page.getLast().getFollowId()).encode() : null;
        return new PageResponse<>(page.stream().map(this::summary).toList(), nextCursor);
    }

    /**
     * ユーザー検索（A23）。前後の空白と先頭の @ を除いたキーワードがユーザー名に含まれる人を、20件ずつ返す。
     * キーワードが空・15文字を超える、page が1未満なら 400（docs/features/f9-user-search.md「4. 検索のルール」）
     */
    public SearchPageResponse search(long userId, String q, int page) {
        String keyword = q == null ? "" : TextLength.strip(q);
        if (keyword.startsWith("@")) {
            keyword = keyword.substring(1);
        }
        int length = TextLength.graphemes(keyword);
        if (length < 1 || length > MAX_SEARCH_LENGTH) {
            throw new InvalidInputException(SEARCH_LENGTH_MESSAGE);
        }
        if (page < 1) {
            throw new InvalidInputException("送られた内容が正しくありません");
        }
        List<UserView> rows = userMapper.search(
                keyword, escapeLike(keyword), userId, PostService.PAGE_SIZE + 1, (long) (page - 1) * PostService.PAGE_SIZE);
        boolean hasMore = rows.size() > PostService.PAGE_SIZE;
        List<UserView> items = hasMore ? rows.subList(0, PostService.PAGE_SIZE) : rows;
        return new SearchPageResponse(items.stream().map(this::summary).toList(), hasMore ? page + 1 : null);
    }

    /** LIKE の特別な文字（% _ と、エスケープに使う \）を、ただの文字として探すようにする */
    static String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /**
     * 自分の表示名・自己紹介を変える（A17）。送られなかった項目（null）は変えない。
     * 前後の空白を除いて保存し、自己紹介が空なら null（書いていない）にする。変えたあとのユーザーを返す
     */
    @Transactional
    public MeResponse updateProfile(long userId, UpdateProfileRequest request) {
        User user = userMapper.findById(userId).orElseThrow(() -> new NotFoundException(NOT_FOUND_MESSAGE));
        if (request.displayName() != null) {
            user.setDisplayName(TextLength.strip(request.displayName()));
        }
        if (request.bio() != null) {
            String bio = TextLength.strip(TextLength.normalizeNewlines(request.bio()));
            user.setBio(bio.isEmpty() ? null : bio);
        }
        userMapper.updateProfile(userId, user.getDisplayName(), user.getBio());
        return me(user);
    }

    /**
     * 自分のアイコンを変える（A18）。画像のルールは投稿の画像と同じ（UploadedImage。形式違いは 400、5MB 超は 413）。
     * 新しい画像を S3 に保存してから users を書き換え、コミットできたら古い画像を S3 から消す。
     * 途中で失敗したら、新しい画像を消す（docs/api.md「A18」）。変えたあとのユーザーを返す
     */
    @Transactional
    public MeResponse updateAvatar(long userId, MultipartFile file) {
        if (file == null) {
            throw new InvalidInputException(UploadedImage.MESSAGE);
        }
        UploadedImage image = UploadedImage.from(file);
        User user = userMapper.findByIdForUpdate(userId).orElseThrow(() -> new NotFoundException(NOT_FOUND_MESSAGE));
        String oldKey = user.getAvatarUrl();

        // 同じキーを使い回すと、ブラウザが古い画像を表示し続けることがあるので、毎回新しい名前にする
        String key = "avatars/%d/%s.%s".formatted(userId, UUID.randomUUID(), image.type().extension());
        List<String> saved = new ArrayList<>();
        imageCleanup.deleteIfRolledBack(saved);
        saved.add(key);
        imageStorage.put(key, image.bytes(), image.type().contentType());
        userMapper.updateAvatar(userId, key);
        if (oldKey != null) {
            imageCleanup.deleteAfterCommit(List.of(oldKey));
        }

        user.setAvatarUrl(key);
        return me(user);
    }

    /** ユーザー名からユーザーの id を探す。いなければ 404 */
    long findId(String username) {
        return userMapper.findIdByUsername(username).orElseThrow(() -> new NotFoundException(NOT_FOUND_MESSAGE));
    }
}
