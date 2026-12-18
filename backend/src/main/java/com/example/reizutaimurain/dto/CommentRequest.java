package com.example.reizutaimurain.dto;

/** A11 コメントするときに送る内容。本文のルールは投稿と同じ（CommentService で確かめる） */
public record CommentRequest(String body) {
}
