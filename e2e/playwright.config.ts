// E2E テストの設定（docs/testing.md「7. E2E テスト」）。サーバーと DB の用意・後片付けは run.sh が行う
import { defineConfig, devices } from "@playwright/test";

export default defineConfig({
  testDir: "./tests",
  // テストごとに新しいユーザーを作るので、同時に動かしても混ざらない
  fullyParallel: true,
  forbidOnly: true,
  // 失敗をやり直しで隠さない
  retries: 0,
  reporter: [["list"], ["html", { open: "never" }]],
  use: {
    // 使い捨ての環境だけで動かすので、接続先は手元に固定する
    baseURL: "http://localhost:5173",
    locale: "ja-JP",
    timezoneId: "Asia/Tokyo",
    // 失敗したテストだけ、操作の記録と画面の画像を残す
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
  },
  // 受け入れ基準の「PC（Chrome）とスマートフォン（iPhone の Safari）」に合わせる。WebKit は Safari と同じ系統のブラウザ
  projects: [
    { name: "pc-chromium", use: { ...devices["Desktop Chrome"] } },
    { name: "iphone-webkit", use: { ...devices["iPhone 15"] } },
  ],
});
