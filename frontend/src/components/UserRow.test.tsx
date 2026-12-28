// ユーザー一覧の1行とアイコンの単体テスト（docs/screens.md の S7・S8、docs/features/f7-profile.md「5. 決まりごと」）
import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { makeUser } from "../test/factories";
import { renderInRouter } from "../test/render";
import { UserAvatar } from "./UserAvatar";
import { UserRow } from "./UserRow";

describe("ユーザーの1行", () => {
  it("自己紹介は1行目だけ出し、フォローの状態に合わせたボタンを出す", () => {
    renderInRouter(<UserRow user={makeUser({ bio: "1行目\n2行目", followedByMe: true })} />);

    expect(screen.getByRole("link", { name: "佐藤 花子 @sato" })).toHaveAttribute("href", "/users/sato");
    expect(screen.getByText("1行目")).toBeInTheDocument();
    expect(screen.queryByText(/2行目/)).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "フォロー中" })).toBeInTheDocument();
  });

  it("自分の行にはフォローボタンを出さない", () => {
    renderInRouter(<UserRow user={makeUser({ me: true })} />);
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });
});

describe("アイコン", () => {
  it("未設定なら表示名の頭文字を出す。絵文字も見た目の1文字で取り出す", () => {
    render(<UserAvatar displayName="山田" avatarUrl={null} />);
    expect(screen.getByText("山")).toBeInTheDocument();

    render(<UserAvatar displayName="👨‍👩‍👧家族" avatarUrl={null} />);
    expect(screen.getByText("👨‍👩‍👧")).toBeInTheDocument();
  });

  it("設定していれば画像を出す", () => {
    const { container } = render(<UserAvatar displayName="山田" avatarUrl="https://example.com/a.png" />);
    expect(container.querySelector("img")).toHaveAttribute("src", "https://example.com/a.png");
  });
});
