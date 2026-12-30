// 利用者の操作。1回の繰り返しで、決めた割合から操作を1つ選び、1〜3秒待つ（人が画面を読む時間）
import { sleep } from "k6";
import exec from "k6/execution";
import { call, login } from "./client.ts";
import { POST_COUNT, USER_COUNT, randomInt, username } from "./config.ts";

interface Post {
  id: number;
  likedByMe: boolean;
}

// ここから下の変数は、仮想ユーザーごとに別々に持つ
let loggedIn = false;
let posts: Post[] = [];

/** 最後に見たタイムラインの投稿。まだなければ、新しいほうの1,000件から選ぶ */
function pickPost(): Post {
  if (posts.length > 0) return posts[randomInt(posts.length) - 1];
  return { id: POST_COUNT - randomInt(1000) + 1, likedByMe: false };
}

function timeline() {
  const tab = Math.random() < 0.6 ? "all" : "following";
  const label = tab === "all" ? "すべて" : "フォロー中";
  const res = call("GET", `/api/posts?tab=${tab}`, { name: `A5 タイムライン（${label}）`, kind: "read" });
  if (res.status !== 200) return;
  const page = JSON.parse(res.body) as { items: Post[]; nextCursor: string | null };
  posts = page.items;
  // 3人に1人は「もっと見る」を押す
  if (page.nextCursor && Math.random() < 1 / 3) {
    sleep(1);
    call("GET", `/api/posts?tab=${tab}&cursor=${encodeURIComponent(page.nextCursor)}`, {
      name: `A5 続き（${label}）`,
      kind: "read",
    });
  }
}

function postDetail() {
  const { id } = pickPost();
  call("GET", `/api/posts/${id}`, { name: "A7 投稿詳細", kind: "read" });
  call("GET", `/api/posts/${id}/comments`, { name: "A10 コメント一覧", kind: "read" });
}

function profile() {
  const name = username(randomInt(USER_COUNT));
  call("GET", `/api/users/${name}`, { name: "A15 プロフィール", kind: "read" });
  call("GET", `/api/users/${name}/posts`, { name: "A16 ユーザーの投稿", kind: "read" });
}

function search() {
  // 多くの人に当たる言葉と、少しの人に当たる言葉を混ぜる
  const q = Math.random() < 0.5 ? "user" : String(randomInt(USER_COUNT));
  call("GET", `/api/users?q=${q}`, { name: "A23 ユーザー検索", kind: "read" });
}

function write() {
  const post = pickPost();
  const r = Math.random();
  if (r < 0.6) {
    const res = call(post.likedByMe ? "DELETE" : "PUT", `/api/posts/${post.id}/like`, {
      name: "A13・A14 いいね・取り消し",
      kind: "write",
    });
    if (res.status === 200) post.likedByMe = !post.likedByMe;
  } else if (r < 0.9) {
    call("POST", `/api/posts/${post.id}/comments`, {
      name: "A11 コメント",
      kind: "write",
      body: JSON.stringify({ body: "負荷試験のコメント" }),
    });
  } else {
    // 投稿は multipart/form-data で受け取る。k6 は画像がないと別の形で送るので、自分で組み立てる
    const boundary = "k6-performance-test";
    call("POST", "/api/posts", {
      name: "A6 投稿",
      kind: "write",
      contentType: `multipart/form-data; boundary=${boundary}`,
      body: `--${boundary}\r\nContent-Disposition: form-data; name="body"\r\n\r\n負荷試験の投稿\r\n--${boundary}--\r\n`,
    });
  }
}

/** 仮想ユーザーごとに別のアカウントでログインし、操作を1つする */
export function journey() {
  if (!loggedIn) {
    loggedIn = login(exec.vu.idInTest, "session");
    if (!loggedIn) {
      sleep(1);
      return;
    }
  }
  const r = Math.random();
  if (r < 0.5) timeline();
  else if (r < 0.7) postDetail();
  else if (r < 0.8) profile();
  else if (r < 0.9) search();
  else write();
  sleep(1 + Math.random() * 2);
}

const READ_NAMES = [
  "A5 タイムライン（すべて）",
  "A5 タイムライン（フォロー中）",
  "A5 続き（すべて）",
  "A5 続き（フォロー中）",
  "A7 投稿詳細",
  "A10 コメント一覧",
  "A15 プロフィール",
  "A16 ユーザーの投稿",
  "A23 ユーザー検索",
];
const WRITE_NAMES = ["A13・A14 いいね・取り消し", "A11 コメント", "A6 投稿"];

/** API ごとの基準。基準を書いた API だけが、結果に1行ずつ出る */
export function thresholdsByApi(read: string, write: string): Record<string, string[]> {
  const thresholds: Record<string, string[]> = {};
  for (const name of READ_NAMES) thresholds[`http_req_duration{name:${name}}`] = [read];
  for (const name of WRITE_NAMES) thresholds[`http_req_duration{name:${name}}`] = [write];
  return thresholds;
}
