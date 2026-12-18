package com.example.reizutaimurain.service;

/** 権限がない（403）。他人の投稿・コメントを変えようとしたとき（docs/api.md「2. 共通のルール」） */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException() {
        super("権限がありません");
    }
}
