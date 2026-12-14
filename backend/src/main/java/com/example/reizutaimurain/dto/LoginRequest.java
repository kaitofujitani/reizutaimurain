package com.example.reizutaimurain.dto;

/**
 * A2 ログインで受け取る内容。足りない・形が違うときも、どこが違うかは教えず
 * 「メールアドレスまたはパスワードが違います」とだけ返す（docs/features/f1-auth.md「5. 決まりごと」）
 */
public record LoginRequest(String email, String password) {
}
