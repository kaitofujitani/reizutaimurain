// S5 プロフィール画面（docs/screens.md「2.5」、docs/features/f7-profile.md「3.1」・f8-follow.md）。
// アイコン・表示名・ユーザー名・自己紹介・フォロー数・フォロワー数と、その人の投稿を新しい順に20件ずつ出す。
// ボタンは、自分のときは「編集」、他人のときは「フォロー」か「フォロー中」。件数を押すと S7 の一覧へ移る。
// 存在しないユーザー名を開いたら「このユーザーは見つかりませんでした」と出す
import { Alert, Box, Button, CircularProgress, Container, Link, Stack, Typography } from "@mui/material";
import { useCallback, useEffect, useState } from "react";
import { Link as RouterLink, useLocation, useNavigate, useParams } from "react-router";
import { ApiError } from "../api/client";
import { usersApi, type FollowState } from "../api/users";
import { AppHeader } from "../components/AppHeader";
import { FollowButton } from "../components/FollowButton";
import { PostCard } from "../components/PostCard";
import { UserAvatar } from "../components/UserAvatar";
import { profilePath } from "../paths";
import type { Post, UserProfile } from "../types";

const NOT_FOUND_MESSAGE = "このユーザーは見つかりませんでした";
const ERROR_MESSAGE = "エラーが起きました";

/** 読み込んだ結果。どのユーザーの結果かも持ち、URL のユーザーと違えば（移った直後は）読み込み中として扱う */
interface Loaded {
  username: string;
  profile: UserProfile | null;
  posts: Post[];
  nextCursor: string | null;
  error: string | null;
}

export function ProfilePage() {
  const { username = "" } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [loadingMore, setLoadingMore] = useState(false);

  const current = loaded?.username === username ? loaded : null;
  const profile = current?.profile ?? null;

  const toLogin = useCallback(() => navigate("/login", { replace: true }), [navigate]);

  // プロフィール（A15）と投稿（A16）を読み込む。途中でほかのユーザーに移ったら、前の結果は使わない
  useEffect(() => {
    let active = true;
    Promise.all([usersApi.profile(username), usersApi.posts(username)]).then(
      ([p, page]) =>
        active && setLoaded({ username, profile: p, posts: page.items, nextCursor: page.nextCursor, error: null }),
      (e: unknown) => {
        if (!active) return;
        if (e instanceof ApiError && e.status === 401) toLogin();
        else
          setLoaded({
            username,
            profile: null,
            posts: [],
            nextCursor: null,
            error: e instanceof ApiError ? e.message : ERROR_MESSAGE,
          });
      },
    );
    return () => {
      active = false;
    };
  }, [username, toLogin]);

  const back = () => (location.key === "default" ? navigate("/") : navigate(-1));

  const loadMore = async () => {
    if (!current?.nextCursor) return;
    setLoadingMore(true);
    try {
      const page = await usersApi.posts(username, current.nextCursor);
      setLoaded((prev) =>
        prev?.username === username ? { ...prev, posts: [...prev.posts, ...page.items], nextCursor: page.nextCursor } : prev,
      );
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) toLogin();
      else setLoaded((prev) => prev && { ...prev, error: e instanceof ApiError ? e.message : ERROR_MESSAGE });
    } finally {
      setLoadingMore(false);
    }
  };

  // フォローボタンを押したら、すぐにフォロワー数を変える（サーバーの返事・失敗のときも合わせる）
  const followChanged = (state: FollowState) =>
    setLoaded((prev) => (prev?.profile ? { ...prev, profile: { ...prev.profile, ...state } } : prev));

  return (
    <>
      <AppHeader />
      <Container component="main" maxWidth="sm" disableGutters sx={{ borderLeft: 1, borderRight: 1, borderColor: "divider", minHeight: "100vh" }}>
        <Box sx={{ px: 1, py: 0.5, borderBottom: 1, borderColor: "divider" }}>
          <Button onClick={back}>← 戻る</Button>
        </Box>
        {current?.error && (
          <Alert severity={current.error === NOT_FOUND_MESSAGE ? "info" : "error"} role="alert" sx={{ m: 2 }}>
            {current.error}
          </Alert>
        )}
        {!current && (
          <Box sx={{ display: "grid", placeItems: "center", p: 4 }}>
            <CircularProgress aria-label="読み込み中" />
          </Box>
        )}
        {profile && (
          <>
            <Box sx={{ p: 2, borderBottom: 1, borderColor: "divider" }}>
              <Stack direction="row" sx={{ alignItems: "flex-start", justifyContent: "space-between" }}>
                <UserAvatar displayName={profile.displayName} avatarUrl={profile.avatarUrl} size={72} />
                {profile.me ? (
                  // 編集（S6・F7-2）の画面は、その機能を作るときに足す
                  <Button component={RouterLink} to="/settings/profile" variant="outlined" sx={{ borderRadius: 999 }}>
                    編集
                  </Button>
                ) : (
                  <FollowButton
                    // ほかのユーザーに移ったら、ボタンの状態を持ち越さない
                    key={profile.username}
                    username={profile.username}
                    followedByMe={profile.followedByMe}
                    followerCount={profile.followerCount}
                    onChange={followChanged}
                  />
                )}
              </Stack>
              <Typography component="h1" variant="h6" sx={{ fontWeight: 700, mt: 1, overflowWrap: "anywhere" }}>
                {profile.displayName}
              </Typography>
              <Typography color="text.secondary">@{profile.username}</Typography>
              {profile.bio && (
                <Typography sx={{ mt: 1, whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>{profile.bio}</Typography>
              )}
              <Stack direction="row" spacing={2} sx={{ mt: 1 }}>
                <Link component={RouterLink} to={`${profilePath(profile.username)}/following`} color="inherit" underline="hover">
                  <Box component="span" sx={{ fontWeight: 700 }}>
                    {profile.followingCount}
                  </Box>{" "}
                  フォロー中
                </Link>
                <Link component={RouterLink} to={`${profilePath(profile.username)}/followers`} color="inherit" underline="hover">
                  <Box component="span" sx={{ fontWeight: 700 }}>
                    {profile.followerCount}
                  </Box>{" "}
                  フォロワー
                </Link>
              </Stack>
            </Box>
            {current?.posts.length === 0 && (
              <Typography sx={{ p: 4, textAlign: "center" }}>まだ投稿がありません</Typography>
            )}
            {current?.posts.map((post) => <PostCard key={post.id} post={post} />)}
            {current?.nextCursor && (
              <Box sx={{ display: "grid", placeItems: "center", p: 2 }}>
                <Button variant="outlined" onClick={loadMore} disabled={loadingMore}>
                  もっと見る
                </Button>
              </Box>
            )}
          </>
        )}
      </Container>
    </>
  );
}
