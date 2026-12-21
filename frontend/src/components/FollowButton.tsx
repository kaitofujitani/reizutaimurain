// フォローのボタン（docs/features/f8-follow.md「3.1」、docs/screens.md「2.5」）。
// フォローしていないときは「フォロー」、しているときは「フォロー中」。「フォロー中」にマウスを乗せると
// 「フォロー解除」と表示を変える（押し間違いを防ぐ。確認のメッセージは出さない）。キーボードで選んだときも同じ。
// 押すとサーバーの返事を待たずに表示を変え、失敗したら元に戻して「通信に失敗しました」と出す（いいねと同じ）
import { Button, Snackbar } from "@mui/material";
import { useRef, useState } from "react";
import { useNavigate } from "react-router";
import { ApiError } from "../api/client";
import { usersApi, type FollowState } from "../api/users";

interface Props {
  username: string;
  followedByMe: boolean;
  /** 相手のフォロワー数（プロフィールで件数をすぐ変えるため。一覧では使わない） */
  followerCount?: number;
  /** 表示が変わったとき（押した直後・サーバーの返事・失敗して戻したとき） */
  onChange?: (state: FollowState) => void;
}

export function FollowButton({ username, followedByMe: initialFollowed, followerCount = 0, onChange }: Props) {
  const navigate = useNavigate();
  const [state, setState] = useState<FollowState | null>(null);
  const [hover, setHover] = useState(false);
  const [failed, setFailed] = useState(false);
  // 送っているあいだに押されても、もう一度は送らない
  const sending = useRef(false);

  const current = state ?? { followedByMe: initialFollowed, followerCount };

  const show = (next: FollowState) => {
    setState(next);
    onChange?.(next);
  };

  const toggle = async () => {
    if (sending.current) return;
    sending.current = true;
    const before = current;
    // 押した直後は「フォロー中」と出す（マウスを一度離して乗せ直したら「フォロー解除」）
    setHover(false);
    show({ followedByMe: !before.followedByMe, followerCount: before.followerCount + (before.followedByMe ? -1 : 1) });
    try {
      show(await (before.followedByMe ? usersApi.unfollow(username) : usersApi.follow(username)));
    } catch (e) {
      show(before);
      if (e instanceof ApiError && e.status === 401) navigate("/login", { replace: true });
      else setFailed(true);
    } finally {
      sending.current = false;
    }
  };

  const label = current.followedByMe ? (hover ? "フォロー解除" : "フォロー中") : "フォロー";

  return (
    <>
      <Button
        variant={current.followedByMe ? "outlined" : "contained"}
        color={current.followedByMe && hover ? "error" : "primary"}
        onClick={toggle}
        onMouseEnter={() => setHover(true)}
        onMouseLeave={() => setHover(false)}
        // キーボードで選んだときも「フォロー解除」と出す（マウスを使わない人にも、押すと解除になると分かるように）
        // （マウスで押したあとのフォーカスでは変えない。onFocusVisible はキーボードで選んだときだけ呼ばれる）
        onFocusVisible={() => setHover(true)}
        onBlur={() => setHover(false)}
        sx={{ flexShrink: 0, minWidth: 112, borderRadius: 999 }}
      >
        {label}
      </Button>
      <Snackbar open={failed} autoHideDuration={4000} onClose={() => setFailed(false)} message="通信に失敗しました" />
    </>
  );
}
