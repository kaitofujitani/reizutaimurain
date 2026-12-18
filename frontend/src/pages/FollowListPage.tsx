// S7 フォロー・フォロワー一覧画面（docs/screens.md「2.7」、docs/features/f8-follow.md「3.2」）。
// 「フォロー中」（/users/:username/following）と「フォロワー」（/users/:username/followers）のタブで、
// 新しくフォローした順に20件ずつ出す。各行に「自分がその人をフォローしているか」のボタンを出す（自分の行には出さない）
import { Alert, Box, Button, CircularProgress, Container, Tab, Tabs, Typography } from "@mui/material";
import { useCallback, useEffect, useState } from "react";
import { useLocation, useNavigate, useParams } from "react-router";
import { ApiError } from "../api/client";
import { usersApi, type FollowListKind } from "../api/users";
import { AppHeader } from "../components/AppHeader";
import { FollowButton } from "../components/FollowButton";
import { AvatarLink, NameLink } from "../components/UserLinks";
import { profilePath } from "../paths";
import type { UserProfile, UserSummary } from "../types";

const ERROR_MESSAGE = "エラーが起きました";
const NOT_FOUND_MESSAGE = "このユーザーは見つかりませんでした";

/** 読み込んだ結果。どのユーザーのどのタブの結果かも持つ */
interface Loaded {
  key: string;
  profile: UserProfile | null;
  users: UserSummary[];
  nextCursor: string | null;
  error: string | null;
}

export function FollowListPage({ kind }: { kind: FollowListKind }) {
  const { username = "" } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const key = `${username}/${kind}`;
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [loadingMore, setLoadingMore] = useState(false);

  const current = loaded?.key === key ? loaded : null;
  // タブを切り替えた直後も、見出しの名前は前の結果のものを出し続ける
  const profile = current?.profile ?? (loaded?.key.startsWith(`${username}/`) ? loaded.profile : null);

  const toLogin = useCallback(() => navigate("/login", { replace: true }), [navigate]);

  useEffect(() => {
    let active = true;
    Promise.all([usersApi.profile(username), usersApi.follows(username, kind)]).then(
      ([p, page]) =>
        active && setLoaded({ key: `${username}/${kind}`, profile: p, users: page.items, nextCursor: page.nextCursor, error: null }),
      (e: unknown) => {
        if (!active) return;
        if (e instanceof ApiError && e.status === 401) toLogin();
        else
          setLoaded({
            key: `${username}/${kind}`,
            profile: null,
            users: [],
            nextCursor: null,
            error: e instanceof ApiError ? e.message : ERROR_MESSAGE,
          });
      },
    );
    return () => {
      active = false;
    };
  }, [username, kind, toLogin]);

  const back = () => (location.key === "default" ? navigate(profilePath(username)) : navigate(-1));

  const loadMore = async () => {
    if (!current?.nextCursor) return;
    setLoadingMore(true);
    try {
      const page = await usersApi.follows(username, kind, current.nextCursor);
      setLoaded((prev) =>
        prev?.key === key ? { ...prev, users: [...prev.users, ...page.items], nextCursor: page.nextCursor } : prev,
      );
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) toLogin();
      else setLoaded((prev) => prev && { ...prev, error: e instanceof ApiError ? e.message : ERROR_MESSAGE });
    } finally {
      setLoadingMore(false);
    }
  };

  return (
    <>
      <AppHeader />
      <Container component="main" maxWidth="sm" disableGutters sx={{ borderLeft: 1, borderRight: 1, borderColor: "divider", minHeight: "100vh" }}>
        <Box sx={{ display: "flex", alignItems: "center", gap: 1, px: 1, py: 0.5 }}>
          <Button onClick={back} aria-label="戻る" sx={{ minWidth: 0 }}>
            ←
          </Button>
          <Typography component="h1" variant="subtitle1" sx={{ overflowWrap: "anywhere" }}>
            {profile ? (
              <>
                <Box component="span" sx={{ fontWeight: 700 }}>
                  {profile.displayName}
                </Box>{" "}
                <Box component="span" sx={{ color: "text.secondary" }}>
                  @{profile.username}
                </Box>
              </>
            ) : (
              `@${username}`
            )}
          </Typography>
        </Box>
        <Tabs
          value={kind}
          onChange={(_, value: FollowListKind) => navigate(`${profilePath(username)}/${value}`, { replace: true })}
          variant="fullWidth"
          sx={{ borderBottom: 1, borderColor: "divider" }}
        >
          <Tab label="フォロー中" value="following" />
          <Tab label="フォロワー" value="followers" />
        </Tabs>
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
        {current && !current.error && current.users.length === 0 && (
          <Typography sx={{ p: 4, textAlign: "center" }}>
            {kind === "following" ? "まだだれもフォローしていません" : "まだフォロワーはいません"}
          </Typography>
        )}
        {current && current.users.length > 0 && (
          <Box component="ul" aria-label={kind === "following" ? "フォロー中" : "フォロワー"} sx={{ listStyle: "none", m: 0, p: 0 }}>
            {current.users.map((user) => (
              <UserRow key={user.username} user={user} />
            ))}
          </Box>
        )}
        {current?.nextCursor && (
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

/** 一覧の1行。アイコンと名前を押すとその人のプロフィール（S5）へ。自己紹介は1行目だけ出す */
function UserRow({ user }: { user: UserSummary }) {
  return (
    <Box component="li" sx={{ display: "flex", gap: 1.5, p: 2, borderBottom: 1, borderColor: "divider", alignItems: "flex-start" }}>
      <AvatarLink user={user} />
      <Box sx={{ minWidth: 0, flex: 1 }}>
        <Typography component="div" variant="body2" color="text.secondary" sx={{ overflowWrap: "anywhere" }}>
          <NameLink user={user} />
        </Typography>
        {user.bio && (
          <Typography variant="body2" noWrap>
            {user.bio.split("\n")[0]}
          </Typography>
        )}
      </Box>
      {!user.me && <FollowButton username={user.username} followedByMe={user.followedByMe} />}
    </Box>
  );
}
