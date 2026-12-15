// ユーザー登録（S1）・ログイン（S2）の共通の枠。中央のカードにアプリ名とフォームを置く（docs/screens.md「2.1」「2.2」）
import { Box, Paper, Typography } from "@mui/material";
import type { ReactNode } from "react";

export const APP_NAME = "RaiseTL";

export function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <Box component="main" sx={{ minHeight: "100vh", display: "grid", placeItems: "center", p: 2 }}>
      <Paper variant="outlined" sx={{ width: "100%", maxWidth: 400, p: 4 }}>
        <Typography component="h1" variant="h4" align="center" sx={{ fontWeight: 700, color: "primary.main", mb: 3 }}>
          {APP_NAME}
        </Typography>
        {children}
      </Paper>
    </Box>
  );
}
