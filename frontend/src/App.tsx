// URL と画面の対応（docs/screens.md「1.1 画面一覧」）
import { Navigate, Route, Routes } from "react-router";
import { FollowListPage } from "./pages/FollowListPage";
import { LoginPage } from "./pages/LoginPage";
import { PostDetailPage } from "./pages/PostDetailPage";
import { ProfileEditPage } from "./pages/ProfileEditPage";
import { ProfilePage } from "./pages/ProfilePage";
import { SearchPage } from "./pages/SearchPage";
import { SignupPage } from "./pages/SignupPage";
import { TimelinePage } from "./pages/TimelinePage";

export function App() {
  return (
    <Routes>
      <Route path="/signup" element={<SignupPage />} />
      <Route path="/login" element={<LoginPage />} />
      {/* S3 タイムライン（「フォロー中」タブは /?tab=following） */}
      <Route path="/" element={<TimelinePage />} />
      {/* S4 投稿詳細 */}
      <Route path="/posts/:id" element={<PostDetailPage />} />
      {/* S5 プロフィール・S7 フォロー・フォロワー一覧 */}
      <Route path="/users/:username" element={<ProfilePage />} />
      <Route path="/users/:username/following" element={<FollowListPage kind="following" />} />
      <Route path="/users/:username/followers" element={<FollowListPage kind="followers" />} />
      {/* S6 プロフィール編集 */}
      <Route path="/settings/profile" element={<ProfileEditPage />} />
      {/* S8 ユーザー検索（キーワードは /search?q=…） */}
      <Route path="/search" element={<SearchPage />} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
