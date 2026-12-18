// いいねのボタン（docs/features/f6-like.md「3. 処理の流れ」「4. 決まりごと」）。
// 押すとサーバーの返事を待たずに表示を変え（♡ ⇄ ♥、数を ±1）、失敗したら元に戻して「通信に失敗しました」と出す。
// いいね前は ♡、いいね済みは塗りつぶした ♥。色だけでなく形でも区別し、読み上げ用の名前は「いいね」「いいねを取り消す」
import { Box, Button, Snackbar } from "@mui/material";
import { useRef, useState } from "react";
import { useNavigate } from "react-router";
import { ApiError } from "../api/client";
import { likesApi, type LikeState } from "../api/likes";
import type { Post } from "../types";
import { VisuallyHidden } from "./VisuallyHidden";

export function LikeButton({ post }: { post: Post }) {
  const navigate = useNavigate();
  // 押したあとの状態。押す前は投稿の値をそのまま出す
  const [state, setState] = useState<LikeState | null>(null);
  const [failed, setFailed] = useState(false);
  // 送っているあいだに押されても、もう一度は送らない（表示とサーバーがずれないようにする）
  const sending = useRef(false);

  const { likeCount, likedByMe } = state ?? post;

  const toggle = async () => {
    if (sending.current) return;
    sending.current = true;
    const before = { likeCount, likedByMe };
    setState({ likeCount: likeCount + (likedByMe ? -1 : 1), likedByMe: !likedByMe });
    try {
      setState(await (likedByMe ? likesApi.unlike(post.id) : likesApi.like(post.id)));
    } catch (e) {
      setState(before);
      if (e instanceof ApiError && e.status === 401) navigate("/login", { replace: true });
      else setFailed(true);
    } finally {
      sending.current = false;
    }
  };

  return (
    <Box component="span" sx={{ display: "inline-flex", alignItems: "center" }}>
      <Button
        size="small"
        onClick={toggle}
        sx={{ minWidth: 0, px: 1, ml: -1, color: likedByMe ? "error.main" : "text.secondary" }}
      >
        <span aria-hidden>
          {likedByMe ? "♥" : "♡"} {likeCount}
        </span>
        <VisuallyHidden>{likedByMe ? "いいねを取り消す" : "いいね"}</VisuallyHidden>
      </Button>
      {/* 数は読み上げ用に文字でも置く（ボタンの名前には入れない） */}
      <VisuallyHidden>
        いいね {likeCount}件{likedByMe && "（いいね済み）"}
      </VisuallyHidden>
      <Snackbar
        open={failed}
        autoHideDuration={4000}
        onClose={() => setFailed(false)}
        message="通信に失敗しました"
      />
    </Box>
  );
}
