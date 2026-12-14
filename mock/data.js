// 見本のデータ。テーブルの形はデータベース設計書（docs/database.md）に合わせている。
// 見本のアカウントのパスワードは、すべて password123。
'use strict';

// 投稿の画像の代わりに使う、色付きの SVG 画像
function sampleImage(color, label) {
  const svg =
    '<svg xmlns="http://www.w3.org/2000/svg" width="800" height="600">' +
    '<rect width="800" height="600" fill="' + color + '"/>' +
    '<text x="400" y="320" font-size="56" text-anchor="middle" fill="#ffffff" font-family="sans-serif">' +
    label + '</text></svg>';
  return 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svg);
}

function createSeed() {
  const now = Date.now();
  const minutesAgo = (m) => new Date(now - m * 60 * 1000).toISOString();

  const users = [
    { id: 1, username: 'yamada', displayName: '山田 太郎', email: 'yamada@example.com', bio: 'よろしくお願いします。散歩と写真が好きです。' },
    { id: 2, username: 'sato', displayName: '佐藤 花子', email: 'sato@example.com', bio: 'カフェ巡りが趣味です☕' },
    { id: 3, username: 'suzuki', displayName: '鈴木 一郎', email: 'suzuki@example.com', bio: 'エンジニア見習い。毎日コードを書いています。' },
    { id: 4, username: 'koyama', displayName: '小山 ゆい', email: 'koyama@example.com', bio: '' },
    { id: 5, username: 'yamamoto', displayName: '山本 健', email: 'yamamoto@example.com', bio: '読書記録をつけています📚\n月に5冊が目標。' },
    { id: 6, username: 'tanaka_dev', displayName: '田中', email: 'tanaka@example.com', bio: 'Java と React を勉強中' },
  ].map((u) => ({ ...u, password: 'password123', avatar: null, createdAt: minutesAgo(60 * 24 * 30) }));

  // [投稿者ID, 本文, 何分前, 画像の数]
  const postSources = [
    [1, '今日はいい天気！散歩してきました。', 5, 2],
    [2, '新しくできたカフェに行ってきました。ラテアートがかわいい☕', 18, 1],
    [3, 'Spring Boot のテストを書いていたら一日が終わった…\nでも全部通ったのでよし。', 42, 0],
    [5, '今月読んだ本：3冊目。小説は通勤時間にちょうどいい。', 75, 0],
    [4, 'はじめまして！今日から使ってみます。', 120, 0],
    [6, 'React のフックがやっと分かってきた気がする', 150, 0],
    [1, '夕焼けがきれいだった', 200, 1],
    [2, '週末は友だちとピクニックの予定🍙', 260, 0],
    [3, 'リーダブルコードを読み返している。名前の付け方は大事。', 320, 0],
    [5, '図書館で予約していた本がやっと届いた！', 400, 0],
    [1, '写真を整理していたら、去年の旅行の写真が出てきた。また行きたいな。', 480, 4],
    [6, 'TypeScript の型エラー、読めるようになると楽しい', 560, 0],
    [2, '雨の日はおうちでお菓子作り', 640, 3],
    [3, 'Docker で PostgreSQL を立ち上げるの、思ったより簡単だった', 720, 0],
    [4, '朝ごはんはトースト派です🍞', 900, 0],
    [5, '積読が増えていく…', 1100, 0],
    [1, '新しいカメラを買いました。しばらくは練習の日々です。', 1300, 0],
    [2, 'お気に入りのマグカップが割れてしまった😢', 1500, 0],
    [3, 'Git のブランチの運用ルールをチームで決めた。Issue → ブランチ → PR の流れが分かりやすい。', 1700, 0],
    [6, '今日の学び：SQL インジェクションはプレースホルダーで防ぐ', 1900, 0],
    [5, '長い文章のテストです。最近読んだ本の感想を書いてみます。登場人物それぞれの考え方が丁寧に描かれていて、読み終わったあとも、自分ならどうするだろうと考え続けてしまいました。特に後半の展開は予想外で、一気に読んでしまいました。おすすめです。次は同じ作者の別の作品も読んでみたいと思います。皆さんのおすすめもぜひ教えてください。', 2200, 0],
    [1, '早起きできた日は一日が長く感じる', 2600, 0],
    [2, 'パン屋さんの新作がおいしかった', 3000, 0],
    [3, 'ついにポートフォリオを作り始めた', 3500, 0],
    [4, '最近、植物を育て始めました🌱', 4200, 0],
  ];
  const colors = ['#4a7c59', '#3b6ea5', '#b5651d', '#8e44ad'];

  const posts = postSources.map(([userId, body, ago, imageCount], i) => ({
    id: i + 1,
    userId,
    body,
    images: Array.from({ length: imageCount }, (_, n) =>
      sampleImage(colors[(i + n) % colors.length], '画像 ' + (n + 1))),
    createdAt: minutesAgo(ago),
    editedAt: null,
  }));
  // 編集済みの見本
  posts[2].editedAt = minutesAgo(30);

  const comments = [
    { postId: 1, userId: 2, body: 'いい天気でしたね！', ago: 3 },
    { postId: 1, userId: 3, body: 'どこまで歩いたんですか？', ago: 2 },
    { postId: 1, userId: 1, body: '川沿いを1時間くらいです', ago: 1 },
    { postId: 2, userId: 1, body: '行ってみたいです！', ago: 10 },
    { postId: 3, userId: 6, body: 'お疲れさまです！', ago: 35 },
  ].map((c, i) => ({ id: i + 1, postId: c.postId, userId: c.userId, body: c.body, createdAt: minutesAgo(c.ago) }));

  const likes = [
    [1, 2], [1, 3], [1, 4], [2, 1], [2, 5], [3, 1], [3, 6], [5, 1], [7, 2], [11, 3], [13, 1],
  ].map(([postId, userId]) => ({ postId, userId, createdAt: minutesAgo(1) }));

  const follows = [
    [1, 2, 300], [1, 3, 200], [2, 1, 250], [3, 1, 180], [4, 1, 100], [5, 2, 90], [6, 3, 60], [6, 1, 30],
  ].map(([followerId, followeeId, ago]) => ({ followerId, followeeId, createdAt: minutesAgo(ago) }));

  return {
    users,
    posts,
    comments,
    likes,
    follows,
    nextId: { user: users.length + 1, post: posts.length + 1, comment: comments.length + 1 },
  };
}
