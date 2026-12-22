package com.example.reizutaimurain.entity;

/** post_images テーブルの1行のうち、画面に出すのに使う列（docs/database.md「post_images」） */
public class PostImage {

    private Long postId;
    /** S3 のオブジェクトキー（例：posts/123/1.jpg）。表示用の URL は署名付き URL を作って返す */
    private String imageUrl;
    /** 表示の順（1〜4） */
    private int position;

    public Long getPostId() {
        return postId;
    }

    public void setPostId(Long postId) {
        this.postId = postId;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }
}
