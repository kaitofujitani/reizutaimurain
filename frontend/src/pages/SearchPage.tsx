// S8 ユーザー検索画面（docs/screens.md「2.8」、docs/features/f9-user-search.md）。
// ユーザー名の一部を入れて Enter か「検索」を押すと、URL を /search?q=… に変えて探す（入力のたびには探さない）。
// 結果は20件ずつで、各行にフォローボタンを出す（自分の行には出さない）。ブラウザの戻るボタンで前の結果に戻れる
import { Alert, Box, Button, CircularProgress, Container, InputAdornment, Stack, TextField, Typography } from "@mui/material";
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { useLocation, useNavigate, useSearchParams } from "react-router";
import { ApiError } from "../api/client";
import { usersApi } from "../api/users";
import { AppHeader } from "../components/AppHeader";
import { UserRow } from "../components/UserRow";
import type { UserSummary } from "../types";
import { searchKeyword, validateSearchKeyword } from "../validation";

const ERROR_MESSAGE = "エラーが起きました";

/** 読み込んだ結果。どのキーワードの結果かも持ち、URL のキーワードと違えば（変えた直後は）読み込み中として扱う */
interface Loaded {
  keyword: string;
  users: UserSummary[];
  nextPage: number | null;
  error: string | null;
}

export function SearchPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const searched = searchParams.has("q");
  const q = searchParams.get("q") ?? "";
  const keyword = searchKeyword(q);
  // キーワードが空・長すぎるときは、サーバーに頼まずにエラーを出す
  const invalid = searched ? validateSearchKeyword(keyword) : null;
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [loadingMore, setLoadingMore] = useState(false);

  const current = loaded?.keyword === keyword ? loaded : null;
  const toLogin = useCallback(() => navigate("/login", { replace: true }), [navigate]);

  // キーワードが変わったら（検索したら・戻るボタンで戻ったら）、最初の20件を読み込む。途中で変わったら前の結果は使わない
  useEffect(() => {
    if (!searched || invalid) return;
    let active = true;
    usersApi.search(keyword).then(
      (page) => active && setLoaded({ keyword, users: page.items, nextPage: page.nextPage, error: null }),
      (e: unknown) => {
        if (!active) return;
        if (e instanceof ApiError && e.status === 401) toLogin();
        else setLoaded({ keyword, users: [], nextPage: null, error: e instanceof ApiError ? e.message : ERROR_MESSAGE });
      },
    );
    return () => {
      active = false;
    };
  }, [searched, invalid, keyword, toLogin]);

  const back = () => (location.key === "default" ? navigate("/") : navigate(-1));

  const loadMore = async () => {
    if (!current?.nextPage) return;
    setLoadingMore(true);
    try {
      const page = await usersApi.search(keyword, current.nextPage);
      setLoaded((prev) =>
        prev?.keyword === keyword ? { ...prev, users: [...prev.users, ...page.items], nextPage: page.nextPage } : prev,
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
          <Typography component="h1" variant="h6" sx={{ fontWeight: 700 }}>
            ユーザー検索
          </Typography>
        </Box>
        {/* 戻るボタンでキーワードが変わったら、入力欄もそのキーワードから始める */}
        <SearchForm key={q} initial={q} onSearch={(value) => navigate(`/search?${new URLSearchParams({ q: value })}`)} />
        {!searched && (
          <Typography color="text.secondary" sx={{ p: 4, textAlign: "center" }}>
            ユーザー名（@ のあとの部分）の一部を入力して検索します
          </Typography>
        )}
        {invalid && (
          <Alert severity="error" role="alert" sx={{ m: 2 }}>
            {invalid}
          </Alert>
        )}
        {searched && !invalid && (
          <>
            <Typography component="h2" variant="subtitle1" sx={{ px: 2, py: 1, fontWeight: 700, overflowWrap: "anywhere", borderBottom: 1, borderColor: "divider" }}>
              「{keyword}」の検索結果
            </Typography>
            {current?.error && (
              <Alert severity="error" role="alert" sx={{ m: 2 }}>
                {current.error}
              </Alert>
            )}
            {!current && (
              <Box sx={{ display: "grid", placeItems: "center", p: 4 }}>
                <CircularProgress aria-label="読み込み中" />
              </Box>
            )}
            {current && !current.error && current.users.length === 0 && (
              <Typography sx={{ p: 4, textAlign: "center", overflowWrap: "anywhere" }}>
                「{keyword}」に一致するユーザーは見つかりませんでした
              </Typography>
            )}
            {current && current.users.length > 0 && (
              <Box component="ul" aria-label="検索結果" sx={{ listStyle: "none", m: 0, p: 0 }}>
                {current.users.map((user) => (
                  <UserRow key={user.username} user={user} />
                ))}
              </Box>
            )}
            {current?.nextPage && (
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

/** キーワードの入力欄と「検索」ボタン。Enter か「検索」を押したときだけ探す */
function SearchForm({ initial, onSearch }: { initial: string; onSearch: (value: string) => void }) {
  const [value, setValue] = useState(initial);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    onSearch(value);
  };

  return (
    <Box component="search" sx={{ px: 2, pb: 2, borderBottom: 1, borderColor: "divider" }}>
      <form onSubmit={submit}>
        <Stack direction="row" spacing={1}>
          <TextField
            type="search"
            size="small"
            placeholder="ユーザー名で検索"
            value={value}
            onChange={(e) => setValue(e.target.value)}
            fullWidth
            slotProps={{
              htmlInput: { "aria-label": "ユーザー名で検索", maxLength: 50 },
              input: { startAdornment: <InputAdornment position="start">@</InputAdornment> },
            }}
          />
          <Button type="submit" variant="contained" sx={{ flexShrink: 0 }}>
            検索
          </Button>
        </Stack>
      </form>
    </Box>
  );
}
