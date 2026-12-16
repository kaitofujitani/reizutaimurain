// S3 タイムライン画面（docs/screens.md「2.3」、docs/features/f2-timeline.md・f3-post.md「3.1」）。
// 上に投稿フォーム、その下に「すべて」「フォロー中」のタブと投稿の一覧。20件ずつ「もっと見る」で続きを読む
import { Alert, Box, Button, CircularProgress, Container, Tab, Tabs, Typography } from "@mui/material";
import { useCallback, useEffect, useState } from "react";
import { Link as RouterLink, useNavigate, useSearchParams } from "react-router";
import { authApi } from "../api/auth";
import { ApiError } from "../api/client";
import { postsApi } from "../api/posts";
import { AppHeader } from "../components/AppHeader";
import { PostCard } from "../components/PostCard";
import { PostForm } from "../components/PostForm";
import type { Me, Post, TimelineTab } from "../types";

const ERROR_MESSAGE = "エラーが起きました";

/** 読み込んだ一覧。どのタブの結果かも持ち、今のタブと違えば（切り替えた直後は）読み込み中として扱う */
interface Loaded {
  tab: TimelineTab;
  posts: Post[];
  nextCursor: string | null;
}

export function TimelinePage() {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  // URL のタブ（`/` は「すべて」、`/?tab=following` は「フォロー中」）。最初に開くのは「すべて」
  const tab: TimelineTab = searchParams.get("tab") === "following" ? "following" : "all";

  const [me, setMe] = useState<Me | null>(null);
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const current = loaded?.tab === tab ? loaded : null;
  const posts = current?.posts ?? null;
  const nextCursor = current?.nextCursor ?? null;

  const toLogin = useCallback(() => navigate("/login", { replace: true }), [navigate]);

  /** API のエラーを画面に出す。ログインが切れていれば（再発行もできなければ）ログイン画面へ移る */
  const handleError = useCallback(
    (e: unknown) => {
      if (e instanceof ApiError && e.status === 401) toLogin();
      else setError(e instanceof ApiError ? e.message : ERROR_MESSAGE);
    },
    [toLogin],
  );

  // ログインしているかを A4 で確かめる（投稿フォームのアイコンにも使う）
  useEffect(() => {
    authApi.me().then(setMe, handleError);
  }, [handleError]);

  // タブを開いたら（切り替えたら）、最初の20件を読み込む。途中で切り替えたら、前のタブの結果は使わない
  useEffect(() => {
    let active = true;
    postsApi.timeline(tab).then(
      (page) => {
        if (!active) return;
        setError(null);
        setLoaded({ tab, posts: page.items, nextCursor: page.nextCursor });
      },
      (e: unknown) => active && handleError(e),
    );
    return () => {
      active = false;
    };
  }, [tab, handleError]);

  const loadMore = async () => {
    if (!nextCursor) return;
    setLoadingMore(true);
    try {
      const page = await postsApi.timeline(tab, nextCursor);
      setLoaded((prev) =>
        prev?.tab === tab ? { tab, posts: [...prev.posts, ...page.items], nextCursor: page.nextCursor } : prev,
      );
    } catch (e) {
      handleError(e);
    } finally {
      setLoadingMore(false);
    }
  };

  // 自分の投稿は、どちらのタブでも一番上に足す（読み込み中のタブなら、読み込んだ結果に入っている）
  const addPost = (post: Post) => setLoaded((prev) => prev && { ...prev, posts: [post, ...prev.posts] });

  const changeTab = (value: TimelineTab) => {
    setError(null);
    setSearchParams(value === "following" ? { tab: "following" } : {});
  };

  return (
    <>
      <AppHeader />
      <Container component="main" maxWidth="sm" disableGutters sx={{ borderLeft: 1, borderRight: 1, borderColor: "divider", minHeight: "100vh" }}>
        <Typography component="h1" sx={visuallyHidden}>
          タイムライン
        </Typography>
        {me && <PostForm me={me} onPosted={addPost} onUnauthorized={toLogin} />}
        <Tabs value={tab} onChange={(_, value: TimelineTab) => changeTab(value)} variant="fullWidth" sx={{ borderBottom: 1, borderColor: "divider" }}>
          <Tab label="すべて" value="all" />
          <Tab label="フォロー中" value="following" />
        </Tabs>
        {error && (
          <Alert severity="error" role="alert" sx={{ m: 2 }}>
            {error}
          </Alert>
        )}
        {posts === null && !error && (
          <Box sx={{ display: "grid", placeItems: "center", p: 4 }}>
            <CircularProgress aria-label="読み込み中" />
          </Box>
        )}
        {posts?.length === 0 && <EmptyTimeline tab={tab} />}
        {posts?.map((post) => <PostCard key={post.id} post={post} />)}
        {nextCursor && (
          <Box sx={{ display: "grid", placeItems: "center", p: 2 }}>
            <Button variant="outlined" onClick={loadMore} disabled={loadingMore}>
              もっと見る
            </Button>
          </Box>
        )}
      </Container>
    </>
  );
}

/** 投稿がないときの案内（docs/features/f2-timeline.md「5. 投稿がないとき」） */
function EmptyTimeline({ tab }: { tab: TimelineTab }) {
  return (
    <Box sx={{ p: 4, textAlign: "center" }}>
      {tab === "all" ? (
        <Typography>まだ投稿がありません。最初の投稿をしてみましょう</Typography>
      ) : (
        <>
          <Typography>まだ投稿がありません。ユーザーを検索してフォローしてみましょう</Typography>
          {/* S8 ユーザー検索は、その画面を作るまで `/` に戻る */}
          <Button component={RouterLink} to="/search" variant="contained" sx={{ mt: 2 }}>
            ユーザーを探す
          </Button>
        </>
      )}
    </Box>
  );
}

/**
 * 画面には出さず、読み上げにだけ使う（見出しの構造をそろえる）。
 * MUI の sx では width: 1 が 100% の意味になるので、"1px" と単位を付ける
 */
const visuallyHidden = {
  position: "absolute",
  width: "1px",
  height: "1px",
  overflow: "hidden",
  clip: "rect(0 0 0 0)",
  whiteSpace: "nowrap",
} as const;
