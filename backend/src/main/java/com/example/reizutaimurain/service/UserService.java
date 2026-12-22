package com.example.reizutaimurain.service;

import com.example.reizutaimurain.dto.MeResponse;
import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.dto.PostResponse;
import com.example.reizutaimurain.dto.UpdateProfileRequest;
import com.example.reizutaimurain.dto.UserProfileResponse;
import com.example.reizutaimurain.dto.UserSummaryResponse;
import com.example.reizutaimurain.entity.User;
import com.example.reizutaimurain.entity.UserView;
import com.example.reizutaimurain.repository.FollowMapper;
import com.example.reizutaimurain.repository.UserMapper;
import com.example.reizutaimurain.validation.TextLength;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** プロフィールの表示（F7-1）・編集（F7-2）と、フォロー中・フォロワーの一覧（F8-4）。ユーザー名は大文字と小文字を区別しない */
@Service
public class UserService {

    /** ユーザーがいないとき（docs/api.md「A15」） */
    static final String NOT_FOUND_MESSAGE = "このユーザーは見つかりませんでした";

    private final UserMapper userMapper;
    private final FollowMapper followMapper;
    private final PostService postService;

    public UserService(UserMapper userMapper, FollowMapper followMapper, PostService postService) {
        this.userMapper = userMapper;
        this.followMapper = followMapper;
        this.postService = postService;
    }

    /** プロフィール（A15）。いなければ 404 */
    public UserProfileResponse profile(long userId, String username) {
        long id = findId(username);
        return UserProfileResponse.from(userMapper.findProfile(id, userId).orElseThrow());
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
        return new PageResponse<>(page.stream().map(UserSummaryResponse::from).toList(), nextCursor);
    }

    /**
     * 自分の表示名・自己紹介を変える（A17）。送られなかった項目（null）は変えない。
     * 前後の空白を除いて保存し、自己紹介が空なら null（書いていない）にする。変えたあとのユーザーを返す
     */
    @Transactional
    public MeResponse updateProfile(long userId, UpdateProfileRequest request) {
        User user = userMapper.findById(userId).orElseThrow(() -> new NotFoundException(NOT_FOUND_MESSAGE));
        if (request.displayName() != null) {
            user.setDisplayName(request.displayName().strip());
        }
        if (request.bio() != null) {
            String bio = TextLength.normalizeNewlines(request.bio()).strip();
            user.setBio(TextLength.isBlank(bio) ? null : bio);
        }
        userMapper.updateProfile(userId, user.getDisplayName(), user.getBio());
        return MeResponse.from(user);
    }

    /** ユーザー名からユーザーの id を探す。いなければ 404 */
    long findId(String username) {
        return userMapper.findIdByUsername(username).orElseThrow(() -> new NotFoundException(NOT_FOUND_MESSAGE));
    }
}
