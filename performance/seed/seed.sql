-- パフォーマンステスト用のデータ。空に近い DB では何でも速く、測る意味が薄いため、件数を入れてから測る。
-- run.sh が専用の DB（reizutaimurain_perf）にだけ流す。件数とパスワードは lib/config.ts と同じにする
\set ON_ERROR_STOP on

-- 間違えて開発用の DB に流したら止める
SELECT current_database() = 'reizutaimurain_perf' AS is_perf \gset
\if :is_perf
\else
  \echo 'reizutaimurain_perf 以外の DB には流せません'
  SELECT 1 / 0;
\endif

-- 乱数の並びを固定し、毎回同じデータにする
SELECT setseed(0.42);

-- パスワードは全員同じ。ハッシュは Spring と同じ BCrypt（強さ10）を1回だけ作って使い回す
CREATE EXTENSION pgcrypto;
INSERT INTO users (username, display_name, email, password_hash, bio)
SELECT 'perfuser' || lpad(n::text, 4, '0'), '負荷試験 ' || n, 'perfuser' || lpad(n::text, 4, '0') || '@example.com',
       h.hash, '負荷試験用のユーザーです'
FROM generate_series(1, 1000) n, (SELECT crypt('password123', gen_salt('bf', 10)) AS hash) h
ORDER BY n;

-- 投稿：5万件。90日前から今まで、id の順に新しくなる
INSERT INTO posts (user_id, body, created_at, updated_at)
SELECT 1 + floor(random() * 1000)::int, '負荷試験の投稿 ' || n || repeat(' 今日の出来事を書いています。', 1 + n % 8), t, t
FROM (SELECT n, now() - interval '90 days' * (1 - n / 50000.0) AS t FROM generate_series(1, 50000) n) s
ORDER BY n;

-- コメント10万件・いいね20万件。新しい投稿ほど多く付くように偏らせる（random() ^ 3）
INSERT INTO comments (post_id, user_id, body, created_at, updated_at)
SELECT p.id, s.user_id, '負荷試験のコメント', p.created_at + s.n * interval '1 millisecond', p.created_at + s.n * interval '1 millisecond'
FROM (SELECT n, 50000 - floor(50000 * random() ^ 3)::int AS post_id, 1 + floor(random() * 1000)::int AS user_id
      FROM generate_series(1, 100000) n) s
JOIN posts p ON p.id = s.post_id;

INSERT INTO likes (post_id, user_id)
SELECT post_id, user_id
FROM (SELECT DISTINCT 50000 - floor(50000 * random() ^ 3)::int AS post_id, 1 + floor(random() * 1000)::int AS user_id
      FROM generate_series(1, 260000)) s
LIMIT 200000;

-- フォロー：1人が20人ずつ
INSERT INTO follows (follower_id, followee_id)
SELECT u, 1 + (u - 1 + k * 47) % 1000
FROM generate_series(1, 1000) u, generate_series(1, 20) k;

-- 索引を使うかどうかの判断に使う統計を最新にする
VACUUM ANALYZE;

SELECT (SELECT count(*) FROM users) AS users, (SELECT count(*) FROM posts) AS posts,
       (SELECT count(*) FROM comments) AS comments, (SELECT count(*) FROM likes) AS likes,
       (SELECT count(*) FROM follows) AS follows;
