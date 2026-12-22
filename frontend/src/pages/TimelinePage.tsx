// S3 タイムライン画面（docs/screens.md「2.3」、docs/features/f2-timeline.md・f3-post.md「3.1」）。
// 上に投稿フォーム、その下に「すべて」「フォロー中」のタブと投稿の一覧。20件ずつ「もっと見る」で続きを読む。
// 新しい投稿は一覧に勝手に足さない（WebSocket は使わない）。「最新を読み込む」を押したときだけ読み直す。
// 60秒ごとに新しい投稿があるかだけを確かめ、あれば「新しい投稿があります」を画面に浮かせて出す
import { Alert, Box, Button, CircularProgress, Container, Tab, Tabs, Typography } from "@mui/material";
import { useCallback, useEffect, useRef, useState } from "react";
import { Link as RouterLink, useNavigate, useSearchParams } from "react-router";
import { authApi } from "../api/auth";
import { ApiError } from "../api/client";
import { postsApi } from "../api/posts";
import { AppHeader } from "../components/AppHeader";
import { PostCard } from "../components/PostCard";
import { PostForm } from "../components/PostForm";
import { VisuallyHidden } from "../components/VisuallyHidden";
import type { Me, Post, TimelineTab } from "../types";

const ERROR_MESSAGE = "エラーが起きました";

/** 新しい投稿があるかを確かめる間隔（docs/features/f2-timeline.md「4. 決まりごと」） */
export const NEW_POSTS_CHECK_INTERVAL_MS = 60_000;

/** 読み込んだ一覧。どのタブの結果かも持ち、今のタブと違えば（切り替えた直後は）読み込み中として扱う */
interface Loaded {
  tab: TimelineTab;
  posts: Post[];
  nextCursor: string | null;
  /** 「最新を読み込む」で読み直した回数。投稿の key に入れ、読み直したら押したときの表示（いいねなど）を捨てる */
  reloads: number;
}

export function TimelinePage() {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  // URL のタブ（`/` は「すべて」、`/?tab=following` は「フォロー中」）。最初に開くのは「すべて」
  const tab: TimelineTab = searchParams.get("tab") === "following" ? "following" : "all";

  const [me, setMe] = useState<Me | null>(null);
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [loadingMore, setLoadingMore] = useState(false);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // 新しい投稿が見つかったタブ。今のタブと同じときだけ「新しい投稿があります」を出す（タブを切り替えたら消える）
  const [newPostsTab, setNewPostsTab] = useState<TimelineTab | null>(null);

  const current = loaded?.tab === tab ? loaded : null;
  const posts = current?.posts ?? null;
  const nextCursor = current?.nextCursor ?? null;
  const ready = current !== null;
  const hasNewPosts = ready && newPostsTab === tab;

  // 表示中の投稿の ID。新しい投稿があるかを確かめるときに比べる（自分の投稿は足した時点でここに入る）
  const shownIds = useRef<Set<number>>(new Set());
  useEffect(() => {
    shownIds.current = new Set(posts?.map((post) => post.id));
  }, [posts]);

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
        setLoaded({ tab, posts: page.items, nextCursor: page.nextCursor, reloads: 0 });
      },
      (e: unknown) => active && handleError(e),
    );
    return () => {
      active = false;
    };
  }, [tab, handleError]);

  // 一覧を読み込んだあと、60秒ごとに今のタブの最初の20件を取り、表示していない投稿があれば知らせる。
  // 一覧は変えない。画面を見ていないとき（ほかのタブを開いているときなど）は確かめない。失敗しても何も出さない
  useEffect(() => {
    if (!ready) return;
    let active = true;
    const timer = setInterval(() => {
      if (document.hidden) return;
      postsApi.timeline(tab).then(
        (page) => {
          if (active && page.items.some((post) => !shownIds.current.has(post.id))) setNewPostsTab(tab);
        },
        () => undefined,
      );
    }, NEW_POSTS_CHECK_INTERVAL_MS);
    return () => {
      active = false;
      clearInterval(timer);
    };
  }, [tab, ready]);

  const loadMore = async () => {
    if (!nextCursor) return;
    setLoadingMore(true);
    try {
      const page = await postsApi.timeline(tab, nextCursor);
      setLoaded((prev) =>
        prev?.tab === tab ? { ...prev, posts: [...prev.posts, ...page.items], nextCursor: page.nextCursor } : prev,
      );
    } catch (e) {
      handleError(e);
    } finally {
      setLoadingMore(false);
    }
  };

  // 「最新を読み込む」：今のタブの最初の20件を読み直し、一覧を置き換える。失敗しても今の一覧は残す
  const refresh = async () => {
    setNewPostsTab(null);
    setRefreshing(true);
    try {
      const page = await postsApi.timeline(tab);
      setError(null);
      // 読み込みのあいだにタブを切り替えていたら、前のタブの結果は使わない
      setLoaded((prev) =>
        prev?.tab === tab ? { tab, posts: page.items, nextCursor: page.nextCursor, reloads: prev.reloads + 1 } : prev,
      );
    } catch (e) {
      handleError(e);
    } finally {
      setRefreshing(false);
    }
  };

  // 「新しい投稿があります」：一番上までスクロールして、最新を読み込む
  const showNewPosts = () => {
    window.scrollTo({ top: 0, behavior: "smooth" });
    void refresh();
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
        <VisuallyHidden component="h1">タイムライン</VisuallyHidden>
        {/* スクロールしていても見えるよう、ヘッダーのすぐ下に浮かせて出す。<output>（role="status"）で、出たことを読み上げでも知らせる */}
        <Box
          component="output"
          sx={{ position: "fixed", top: 76, left: 0, right: 0, display: "flex", justifyContent: "center", zIndex: "snackbar", pointerEvents: "none" }}
        >
          {hasNewPosts && (
            <Button variant="contained" onClick={showNewPosts} disabled={refreshing} sx={{ borderRadius: 999, boxShadow: 4, pointerEvents: "auto" }}>
              <span aria-hidden="true">↑&nbsp;</span>新しい投稿があります
            </Button>
          )}
        </Box>
        {me && <PostForm me={me} onPosted={addPost} onUnauthorized={toLogin} />}
        <Tabs value={tab} onChange={(_, value: TimelineTab) => changeTab(value)} variant="fullWidth" sx={{ borderBottom: 1, borderColor: "divider" }}>
          <Tab label="すべて" value="all" />
          <Tab label="フォロー中" value="following" />
        </Tabs>
        {/* 最初の読み込みが終わってから出す。「もっと見る」と同時に動かすと一覧が混ざるので、どちらかの読み込み中は押せない */}
        {posts !== null && (
          <Box sx={{ display: "grid", placeItems: "center", py: 1, borderBottom: 1, borderColor: "divider" }}>
            <Button size="small" onClick={refresh} disabled={refreshing || loadingMore}>
              最新を読み込む
            </Button>
          </Box>
        )}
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
        {posts?.map((post) => <PostCard key={`${current?.reloads}:${post.id}`} post={post} />)}
        {nextCursor && (
          <Box sx={{ display: "grid", placeItems: "center", p: 2 }}>
            <Button variant="outlined" onClick={loadMore} disabled={loadingMore || refreshing}>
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
