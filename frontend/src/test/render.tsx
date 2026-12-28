// 部品を1つだけ描画する。リンクと画面の移動を使えるように Router で包み、今の URL を画面に出す
import { render } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter } from "react-router";
import { CurrentPath } from "./CurrentPath";

export function renderInRouter(ui: ReactNode) {
  return render(
    <MemoryRouter initialEntries={["/start"]}>
      {ui}
      <CurrentPath />
    </MemoryRouter>,
  );
}
