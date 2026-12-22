// ログインが必要な画面（S3〜S8）の共通のヘッダー（docs/screens.md「共通：ヘッダー」）。
// 🔍 を押すとユーザー検索（S8）、自分のアイコンを押すと自分のプロフィール（S5）へ移る
import { AppBar, Button, IconButton, Link, Toolbar } from "@mui/material";
import { useEffect, useState } from "react";
import { Link as RouterLink, useNavigate } from "react-router";
import { authApi } from "../api/auth";
import type { Me } from "../types";
import { APP_NAME } from "./AuthLayout";
import { UserAvatar } from "./UserAvatar";
import { profilePath } from "../paths";

export function AppHeader() {
  const navigate = useNavigate();
  const [loggingOut, setLoggingOut] = useState(false);
  const [me, setMe] = useState<Me | null>(null);

  // 自分のアイコンを出すため。ログインが切れているときの移動は、それぞれの画面が行う
  useEffect(() => {
    authApi.me().then(setMe, () => undefined);
  }, []);

  // ログアウトに失敗しても（通信の失敗など）、ログイン画面へ移る。サーバー側のトークンは期限で使えなくなる
  const logout = async () => {
    setLoggingOut(true);
    await authApi.logout().catch(() => undefined);
    navigate("/login", { replace: true });
  };

  return (
    <AppBar position="sticky" color="inherit" elevation={0} sx={{ borderBottom: 1, borderColor: "divider" }}>
      <Toolbar>
        <Link
          component={RouterLink}
          to="/"
          underline="none"
          variant="h6"
          sx={{ flexGrow: 1, fontWeight: 700, color: "primary.main" }}
        >
          {APP_NAME}
        </Link>
        <IconButton component={RouterLink} to="/search" aria-label="ユーザー検索" title="ユーザー検索" sx={{ mr: 1 }}>
          <span aria-hidden>🔍</span>
        </IconButton>
        {me && (
          <IconButton component={RouterLink} to={profilePath(me.username)} aria-label="自分のプロフィール" sx={{ mr: 1 }}>
            <UserAvatar displayName={me.displayName} avatarUrl={me.avatarUrl} />
          </IconButton>
        )}
        <Button onClick={logout} disabled={loggingOut}>
          ログアウト
        </Button>
      </Toolbar>
    </AppBar>
  );
}
