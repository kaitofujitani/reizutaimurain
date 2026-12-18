package com.example.reizutaimurain.entity;

import java.time.OffsetDateTime;

/**
 * 画面に出すユーザー1人（users に、件数とログイン中のユーザーから見た状態を足したもの）。
 * プロフィール（A15）とフォロー・フォロワーの一覧（A21・A22）の SQL の結果を MyBatis が詰める
 */
public class UserView {

    private Long id;
    private String username;
    private String displayName;
    private String avatarUrl;
    private String bio;
    /** ログイン中のユーザーがこの人をフォローしているか */
    private boolean followedByMe;
    /** ログイン中のユーザー自身か */
    private boolean me;
    /** フォロー数・フォロワー数（プロフィールだけ） */
    private long followingCount;
    private long followerCount;
    /** 一覧の並び順と続きの読み込みに使う、フォローした日時と follows の id（一覧だけ） */
    private OffsetDateTime followedAt;
    private Long followId;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
    }

    public boolean isFollowedByMe() {
        return followedByMe;
    }

    public void setFollowedByMe(boolean followedByMe) {
        this.followedByMe = followedByMe;
    }

    public boolean isMe() {
        return me;
    }

    public void setMe(boolean me) {
        this.me = me;
    }

    public long getFollowingCount() {
        return followingCount;
    }

    public void setFollowingCount(long followingCount) {
        this.followingCount = followingCount;
    }

    public long getFollowerCount() {
        return followerCount;
    }

    public void setFollowerCount(long followerCount) {
        this.followerCount = followerCount;
    }

    public OffsetDateTime getFollowedAt() {
        return followedAt;
    }

    public void setFollowedAt(OffsetDateTime followedAt) {
        this.followedAt = followedAt;
    }

    public Long getFollowId() {
        return followId;
    }

    public void setFollowId(Long followId) {
        this.followId = followId;
    }
}
