// S6 プロフィール編集画面（docs/screens.md「2.6」、docs/features/f7-profile.md「3.2」）。
// 今の表示名・自己紹介を入れて開き、書き換えて「保存」を押すと、サーバーが確かめて保存し、自分のプロフィール（S5）に戻る。
// アイコンの変更（「画像を変更」・A18）は S3 の準備ができてから足す
import { Alert, Box, Button, CircularProgress, Container, Stack, TextField, Typography } from "@mui/material";
import { useEffect, useState, type FormEvent } from "react";
import { useLocation, useNavigate } from "react-router";
import { authApi } from "../api/auth";
import { ApiError } from "../api/client";
import { usersApi } from "../api/users";
import { AppHeader } from "../components/AppHeader";
import { UserAvatar } from "../components/UserAvatar";
import { profilePath } from "../paths";
import type { Me } from "../types";
import { MAX_BIO_LENGTH, charCount, validateBio, validateDisplayName } from "../validation";

const ERROR_MESSAGE = "エラーが起きました";

type Field = "displayName" | "bio";
type Errors = Partial<Record<Field, string | null>>;

/** 表示名と自己紹介を確かめる（サーバーと同じルール） */
const check = (name: string, text: string): Errors => ({ displayName: validateDisplayName(name), bio: validateBio(text) });

export function ProfileEditPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const [me, setMe] = useState<Me | null>(null);
  const [displayName, setDisplayName] = useState("");
  const [bio, setBio] = useState("");
  const [errors, setErrors] = useState<Errors>({});
  // 一度「保存」を押したら、そのあとは入力するたびに確かめ直す（打ち始めからエラーを出さないため）
  const [submitted, setSubmitted] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  // 今の値（A4）を入れて開く。ログインしていなければログイン画面へ移る
  useEffect(() => {
    let active = true;
    authApi.me().then(
      (user) => {
        if (!active) return;
        setMe(user);
        setDisplayName(user.displayName);
        setBio(user.bio ?? "");
      },
      (e: unknown) => {
        if (!active) return;
        if (e instanceof ApiError && e.status === 401) navigate("/login", { replace: true });
        else setFormError(e instanceof ApiError ? e.message : ERROR_MESSAGE);
      },
    );
    return () => {
      active = false;
    };
  }, [navigate]);

  const back = () => (location.key === "default" ? navigate(me ? profilePath(me.username) : "/") : navigate(-1));

  const changeDisplayName = (value: string) => {
    setDisplayName(value);
    if (submitted) setErrors(check(value, bio));
  };

  const changeBio = (value: string) => {
    setBio(value);
    if (submitted) setErrors(check(displayName, value));
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!me) return;
    setFormError(null);
    setSubmitted(true);
    const next = check(displayName, bio);
    setErrors(next);
    if (Object.values(next).some(Boolean)) return;

    setSubmitting(true);
    try {
      const saved = await usersApi.updateProfile({ displayName: displayName.trim(), bio });
      navigate(profilePath(saved.username));
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        navigate("/login", { replace: true });
        return;
      }
      const error = e instanceof ApiError ? e : new ApiError(0, ERROR_MESSAGE);
      // 欄ごとのエラー（400 の入力の誤り）は、その欄の下に出す
      if (Object.keys(error.fields).length > 0) setErrors(error.fields);
      else setFormError(error.message);
      setSubmitting(false);
    }
  };

  const bioCount = charCount(bio);

  return (
    <>
      <AppHeader />
      <Container component="main" maxWidth="sm" disableGutters sx={{ borderLeft: 1, borderRight: 1, borderColor: "divider", minHeight: "100vh" }}>
        <Stack direction="row" spacing={1} sx={{ alignItems: "center", px: 1, py: 0.5, borderBottom: 1, borderColor: "divider" }}>
          <Button onClick={back}>← 戻る</Button>
          <Typography component="h1" variant="h6" sx={{ fontWeight: 700 }}>
            プロフィールを編集
          </Typography>
        </Stack>
        {formError && (
          <Alert severity="error" role="alert" sx={{ m: 2 }}>
            {formError}
          </Alert>
        )}
        {!me && !formError && (
          <Box sx={{ display: "grid", placeItems: "center", p: 4 }}>
            <CircularProgress aria-label="読み込み中" />
          </Box>
        )}
        {me && (
          <Box component="form" noValidate onSubmit={submit} sx={{ p: 2 }}>
            <Stack spacing={2}>
              {/* 入力中の表示名の頭文字で出す（アイコンが未設定のとき） */}
              <UserAvatar displayName={displayName.trim() || me.displayName} avatarUrl={me.avatarUrl} size={72} />
              <TextField
                id="displayName"
                name="displayName"
                label="表示名"
                autoComplete="name"
                value={displayName}
                onChange={(e) => changeDisplayName(e.target.value)}
                error={Boolean(errors.displayName)}
                helperText={errors.displayName}
                fullWidth
              />
              <Box>
                <TextField
                  id="bio"
                  name="bio"
                  label="自己紹介"
                  multiline
                  minRows={4}
                  value={bio}
                  onChange={(e) => changeBio(e.target.value)}
                  error={Boolean(errors.bio)}
                  helperText={errors.bio}
                  fullWidth
                  slotProps={{ htmlInput: { "aria-describedby": "bio-count" } }}
                />
                <Typography
                  id="bio-count"
                  variant="body2"
                  align="right"
                  color={bioCount > MAX_BIO_LENGTH ? "error" : "text.secondary"}
                  sx={{ mt: 0.5 }}
                >
                  {bioCount}/{MAX_BIO_LENGTH}
                </Typography>
              </Box>
              <Button type="submit" variant="contained" size="large" fullWidth disabled={submitting}>
                保存
              </Button>
            </Stack>
          </Box>
        )}
      </Container>
    </>
  );
}
