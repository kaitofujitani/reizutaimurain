// reizutaimurain プロトタイプの動き。
// 画面は画面設計書（docs/screens.md）の S1〜S8、動きは機能定義書（docs/features/）に合わせている。
// サーバーとデータベースの代わりに、データは localStorage に、ログイン状態は sessionStorage に保存する。
// 利用者が入力した文字は、すべて textContent（文字）として画面に入れ、HTML として解釈しない。
'use strict';

/* =========================================================
 * 決まりごと（機能定義書の数字）
 * ========================================================= */
const MAX_BODY = 280;            // 投稿・コメントの最大文字数（F3・F5）
const MAX_BIO = 160;             // 自己紹介の最大文字数（F7）
const MAX_DISPLAY_NAME = 50;     // 表示名の最大文字数（F1・F7）
const MAX_IMAGES = 4;            // 1投稿の画像の最大枚数（F4）
const MAX_IMAGE_BYTES = 5 * 1024 * 1024; // 画像1枚の最大サイズ（F4）
const IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/gif', 'image/webp'];
const PAGE_SIZE = 20;            // 一覧の1回の読み込み件数（F2-4 など）
const NEW_POSTS_CHECK_MS = 60 * 1000; // 新しい投稿があるかを確かめる間隔（F2-6）
const IDLE_LIMIT_MS = 30 * 60 * 1000; // 30分操作がなければログアウト（要件定義書 Q4）

const APP_NAME = 'RaiseTL';      // 画面に出すアプリ名

const DATA_KEY = 'reizutaimurain-mock-data';
const SESSION_KEY = 'reizutaimurain-mock-session';

/* =========================================================
 * データ（データベースの代わり）
 * ========================================================= */
let db = loadData();

function loadData() {
  try {
    const saved = localStorage.getItem(DATA_KEY);
    if (saved) return JSON.parse(saved);
  } catch (e) {
    // 壊れたデータは捨てて、見本のデータから始める
  }
  return createSeed();
}

function saveData() {
  try {
    localStorage.setItem(DATA_KEY, JSON.stringify(db));
  } catch (e) {
    toast('ブラウザの保存容量を超えたため、読み込み直すと一部の変更が消えます');
  }
}

function userById(id) { return db.users.find((u) => u.id === id); }
function userByName(username) {
  const key = String(username).toLowerCase();
  return db.users.find((u) => u.username.toLowerCase() === key);
}
function postById(id) { return db.posts.find((p) => p.id === id); }

function newestFirst(a, b) { return b.createdAt.localeCompare(a.createdAt) || b.id - a.id; }
function oldestFirst(a, b) { return a.createdAt.localeCompare(b.createdAt) || a.id - b.id; }

function commentCount(postId) { return db.comments.filter((c) => c.postId === postId).length; }
function likeCount(postId) { return db.likes.filter((l) => l.postId === postId).length; }
function likedBy(postId, userId) { return db.likes.some((l) => l.postId === postId && l.userId === userId); }
function isFollowing(followerId, followeeId) {
  return db.follows.some((f) => f.followerId === followerId && f.followeeId === followeeId);
}
function followingCount(userId) { return db.follows.filter((f) => f.followerId === userId).length; }
function followerCount(userId) { return db.follows.filter((f) => f.followeeId === userId).length; }

/* =========================================================
 * ログイン状態（ブラウザを閉じたら消える sessionStorage を使う：要件定義書 Q4）
 * ========================================================= */
let sessionExpired = false;

function currentUser() {
  let session = null;
  try { session = JSON.parse(sessionStorage.getItem(SESSION_KEY) || 'null'); } catch (e) { session = null; }
  if (!session) return null;
  if (Date.now() - session.lastActive > IDLE_LIMIT_MS) {
    sessionStorage.removeItem(SESSION_KEY);
    sessionExpired = true;
    return null;
  }
  return userById(session.userId) || null;
}

function login(user) {
  sessionStorage.setItem(SESSION_KEY, JSON.stringify({ userId: user.id, lastActive: Date.now() }));
}

function logout() {
  sessionStorage.removeItem(SESSION_KEY);
}

// 操作するたびに、最後に操作した時刻を延ばす
function touchSession() {
  const raw = sessionStorage.getItem(SESSION_KEY);
  if (!raw) return;
  const session = JSON.parse(raw);
  if (Date.now() - session.lastActive > IDLE_LIMIT_MS) return; // 期限切れは延ばさない
  session.lastActive = Date.now();
  sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
}
['click', 'keydown'].forEach((type) => document.addEventListener(type, touchSession, true));

// 30分操作がなければ、開いている画面もログイン画面へ移す
setInterval(() => {
  if (sessionStorage.getItem(SESSION_KEY) && !currentUser()) render();
}, 30 * 1000);

/* =========================================================
 * 小さな道具
 * ========================================================= */

// 要素を作る。文字列の子は文字（テキストノード）として入れるので、HTML として解釈されない
function h(tag, props, ...children) {
  const el = document.createElement(tag);
  for (const [key, value] of Object.entries(props || {})) {
    if (value === null || value === undefined || value === false) continue;
    if (key === 'class') el.className = value;
    else if (key === 'value') el.value = value;
    else if (key.startsWith('on')) el.addEventListener(key.slice(2), value);
    else el.setAttribute(key, value === true ? '' : value);
  }
  for (const child of children.flat()) {
    if (child === null || child === undefined || child === false) continue;
    el.append(child instanceof Node ? child : String(child));
  }
  return el;
}

// 見た目の1文字を1文字として数える（絵文字も1文字）：F3「4. 入力のルール」
const segmenter = typeof Intl !== 'undefined' && Intl.Segmenter ? new Intl.Segmenter('ja', { granularity: 'grapheme' }) : null;
function charCount(text) {
  return segmenter ? Array.from(segmenter.segment(text)).length : Array.from(text).length;
}
// 空白と改行だけは空として扱う
function isBlank(text) { return text.trim() === ''; }

function validBody(text) { return !isBlank(text) && charCount(text) <= MAX_BODY; }

function relativeTime(iso) {
  const date = new Date(iso);
  const diff = (Date.now() - date.getTime()) / 1000;
  if (diff < 60) return 'たった今';
  if (diff < 3600) return Math.floor(diff / 60) + '分前';
  if (diff < 86400) return Math.floor(diff / 3600) + '時間前';
  const sameYear = date.getFullYear() === new Date().getFullYear();
  return (sameYear ? '' : date.getFullYear() + '年') + (date.getMonth() + 1) + '月' + date.getDate() + '日';
}

function fullDate(iso) {
  const d = new Date(iso);
  const pad = (n) => String(n).padStart(2, '0');
  return d.getFullYear() + '/' + pad(d.getMonth() + 1) + '/' + pad(d.getDate()) + ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes());
}

function navigate(hash) {
  if (location.hash === hash) render();
  else location.hash = hash;
}

let toastTimer = null;
function toast(message) {
  const el = document.getElementById('toast');
  el.textContent = message;
  el.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove('show'), 2500);
}

// 確認のモーダル。OK なら true を返す
function confirmDialog(message, okLabel) {
  const dialog = document.getElementById('confirm-dialog');
  document.getElementById('confirm-message').textContent = message;
  dialog.querySelector('[data-answer="ok"]').textContent = okLabel || 'OK';
  dialog.showModal();
  return new Promise((resolve) => {
    const onClick = (event) => {
      const answer = event.target.closest('[data-answer]');
      if (!answer) return;
      dialog.close(answer.dataset.answer);
    };
    dialog.addEventListener('click', onClick);
    dialog.addEventListener('close', () => {
      dialog.removeEventListener('click', onClick);
      resolve(dialog.returnValue === 'ok');
      dialog.returnValue = '';
    }, { once: true });
  });
}

// 画像の拡大のモーダル（F4-3）
function showImage(src, alt) {
  const dialog = document.getElementById('image-dialog');
  const img = document.getElementById('image-dialog-img');
  img.src = src;
  img.alt = alt;
  dialog.showModal();
}
document.querySelector('#image-dialog [data-close]').addEventListener('click', () => {
  document.getElementById('image-dialog').close();
});

// 画像ファイルを確かめて、表示用のデータ（data URL）にする（F4「4. 入力のルール」）
function readImage(file) {
  return new Promise((resolve, reject) => {
    if (!IMAGE_TYPES.includes(file.type)) {
      reject(new Error('JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください'));
      return;
    }
    if (file.size > MAX_IMAGE_BYTES) {
      reject(new Error('JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください'));
      return;
    }
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result);
    reader.onerror = () => reject(new Error('画像を読み込めませんでした'));
    reader.readAsDataURL(file);
  });
}

/* =========================================================
 * 部品
 * ========================================================= */

// アイコン。未設定なら、表示名の1文字目を色付きの丸で出す
function avatar(user, size) {
  const cls = 'avatar' + (size ? ' ' + size : '');
  if (user.avatar) return h('img', { class: cls, src: user.avatar, alt: '' });
  const colors = ['#1976d2', '#388e3c', '#f57c00', '#7b1fa2', '#c2185b', '#0097a7'];
  const el = h('span', { class: cls, 'aria-hidden': 'true' }, Array.from(user.displayName)[0] || '?');
  el.style.background = colors[user.id % colors.length];
  return el;
}

function profileLink(user, content) {
  return h('a', { href: '#/users/' + encodeURIComponent(user.username) }, content);
}

// 文字数カウンター
function counter(textarea, max, onChange) {
  const el = h('span', { class: 'counter', 'aria-live': 'polite' });
  const update = () => {
    const count = charCount(textarea.value);
    el.textContent = count + '/' + max;
    el.classList.toggle('over', count > max);
    if (onChange) onChange(count);
  };
  textarea.addEventListener('input', update);
  update();
  return el;
}

// いいねのボタン（F6）。押したらその場で切り替える
function likeButton(post, me) {
  const button = h('button', { type: 'button', class: 'like-btn' });
  const update = () => {
    const liked = likedBy(post.id, me.id);
    button.replaceChildren(
      h('span', { class: 'like-icon', 'aria-hidden': 'true' }, liked ? '♥' : '♡'),
      String(likeCount(post.id)),
    );
    button.setAttribute('aria-pressed', String(liked));
    button.setAttribute('aria-label', (liked ? 'いいねを取り消す' : 'いいね') + '（' + likeCount(post.id) + '件）');
  };
  button.addEventListener('click', (event) => {
    event.stopPropagation();
    if (likedBy(post.id, me.id)) {
      db.likes = db.likes.filter((l) => !(l.postId === post.id && l.userId === me.id));
    } else {
      db.likes.push({ postId: post.id, userId: me.id, createdAt: new Date().toISOString() });
    }
    saveData();
    update();
  });
  update();
  return button;
}

// フォローのボタン（F8）。自分自身には出さない
function followButton(target, me, onChange) {
  if (target.id === me.id) return null;
  const button = h('button', { type: 'button', class: 'btn follow-btn' });
  let hovering = false;
  const update = () => {
    const following = isFollowing(me.id, target.id);
    button.classList.toggle('following', following);
    button.textContent = following ? (hovering ? 'フォロー解除' : 'フォロー中') : 'フォロー';
    button.setAttribute('aria-label', following
      ? '@' + target.username + ' のフォローを解除する'
      : '@' + target.username + ' をフォローする');
  };
  button.addEventListener('mouseenter', () => { hovering = true; update(); });
  button.addEventListener('mouseleave', () => { hovering = false; update(); });
  // キーボードで選んだときも「フォロー解除」と出す（マウスで押したあとのフォーカスでは変えない）
  button.addEventListener('focus', () => { if (button.matches(':focus-visible')) { hovering = true; update(); } });
  button.addEventListener('blur', () => { hovering = false; update(); });
  button.addEventListener('click', (event) => {
    event.stopPropagation();
    if (isFollowing(me.id, target.id)) {
      db.follows = db.follows.filter((f) => !(f.followerId === me.id && f.followeeId === target.id));
    } else {
      db.follows.push({ followerId: me.id, followeeId: target.id, createdAt: new Date().toISOString() });
    }
    saveData();
    hovering = false;
    update();
    if (onChange) onChange();
  });
  update();
  return button;
}

function imageGrid(post) {
  if (post.images.length === 0) return null;
  return h('div', { class: 'images count-' + post.images.length },
    post.images.map((src, i) => {
      const alt = '投稿の画像 ' + (i + 1) + '/' + post.images.length;
      return h('button', {
        type: 'button',
        'aria-label': alt + 'を拡大する',
        onclick: (event) => { event.stopPropagation(); showImage(src, alt); },
      }, h('img', { src, alt }));
    }));
}

// 投稿の表示（画面設計書「共通：投稿の表示」）
function postCard(post, me, options) {
  const detail = options && options.detail;
  const author = userById(post.userId);
  const mine = post.userId === me.id;
  const body = h('p', { class: 'post-body' }, post.body);

  const head = h('div', { class: 'post-head' },
    profileLink(author, h('span', { class: 'name' }, author.displayName)),
    profileLink(author, h('span', { class: 'username' }, '@' + author.username)),
    detail ? null : h('span', { class: 'time' }, '・ ' + relativeTime(post.createdAt) + (post.editedAt ? '（編集済み）' : '')),
  );

  const main = h('div', { class: 'post-main' }, head, body, imageGrid(post));

  if (detail) {
    main.append(h('p', { class: 'post-date' }, fullDate(post.createdAt) + (post.editedAt ? '（編集済み）' : '')));
    if (mine) {
      head.append(h('span', { class: 'owner-actions' },
        h('button', { type: 'button', class: 'btn-text', onclick: () => openEditDialog(post) }, '編集'),
        h('button', { type: 'button', class: 'btn-text danger', onclick: () => deletePost(post) }, '削除'),
      ));
    }
  }

  main.append(h('div', { class: 'post-actions' },
    h('a', { href: '#/posts/' + post.id, 'aria-label': 'コメント（' + commentCount(post.id) + '件）' },
      h('span', { 'aria-hidden': 'true' }, '💬'), String(commentCount(post.id))),
    likeButton(post, me),
  ));

  const article = h('article', { class: 'post' + (detail ? '' : ' clickable') },
    profileLink(author, avatar(author)), main);
  if (!detail) body.addEventListener('click', () => navigate('#/posts/' + post.id));
  return article;
}

// 投稿の本文をモーダルで編集する（F3-4）
function openEditDialog(post) {
  const dialog = document.getElementById('edit-dialog');
  const textarea = h('textarea', { class: 'textarea', id: 'edit-body', 'aria-label': '投稿の本文', rows: 5, value: post.body });
  const save = h('button', { type: 'button', class: 'btn' }, '保存');
  save.addEventListener('click', () => {
    if (!validBody(textarea.value)) return;
    if (textarea.value !== post.body) {
      post.body = textarea.value;
      post.editedAt = new Date().toISOString();
      saveData();
      toast('投稿を編集しました');
    }
    dialog.close();
    render();
  });
  dialog.replaceChildren(
    h('h2', { id: 'edit-title', class: 'dialog-title' }, '投稿を編集'),
    textarea,
    h('p', { class: 'muted dialog-note' }, '編集できるのは本文だけです。画像は変えられません'),
    h('div', { class: 'dialog-actions' },
      counter(textarea, MAX_BODY, () => { save.disabled = !validBody(textarea.value); }),
      h('span', { class: 'spacer' }),
      h('button', { type: 'button', class: 'btn-text', onclick: () => dialog.close() }, 'キャンセル'),
      save,
    ),
  );
  dialog.showModal();
  textarea.focus();
}

async function deletePost(post) {
  if (!(await confirmDialog('この投稿を削除しますか？', '削除'))) return;
  db.posts = db.posts.filter((p) => p.id !== post.id);
  db.comments = db.comments.filter((c) => c.postId !== post.id);
  db.likes = db.likes.filter((l) => l.postId !== post.id);
  saveData();
  toast('投稿を削除しました');
  navigate('#/');
}

// 20件ずつ表示し、「もっと見る」で続きを足す
function pagedList(items, renderItem) {
  const container = h('div');
  let shown = 0;
  const more = h('div', { class: 'more' },
    h('button', { type: 'button', class: 'btn-outline', onclick: () => showMore() }, 'もっと見る'));
  const showMore = () => {
    items.slice(shown, shown + PAGE_SIZE).forEach((item) => container.insertBefore(renderItem(item), more));
    shown += PAGE_SIZE;
    if (shown >= items.length) more.remove();
  };
  container.append(more);
  showMore();
  return container;
}

// ユーザーの1行（S7・S8）
function userRow(user, me) {
  const firstLine = (user.bio || '').split('\n')[0];
  return h('div', { class: 'user-row' },
    profileLink(user, avatar(user)),
    h('div', { class: 'user-row-main' },
      profileLink(user, h('div', null,
        h('span', { class: 'name' }, user.displayName), ' ',
        h('span', { class: 'muted' }, '@' + user.username))),
      firstLine ? h('p', { class: 'bio-line' }, firstLine) : null,
    ),
    followButton(user, me),
  );
}

function backButton() {
  return h('button', {
    type: 'button',
    class: 'btn-text',
    'aria-label': '戻る',
    onclick: () => (history.length > 1 ? history.back() : navigate('#/')),
  }, '←');
}

// ヘッダー：左にアプリ名、右に検索・自分のプロフィール・ログアウト
function header(me) {
  return h('header', { class: 'header' },
    h('a', { class: 'logo', href: '#/' }, APP_NAME),
    h('nav', { class: 'header-actions', 'aria-label': 'メニュー' },
      h('a', { class: 'icon-btn', href: '#/search', 'aria-label': 'ユーザー検索', title: 'ユーザー検索' },
        h('span', { 'aria-hidden': 'true' }, '🔍')),
      h('a', {
        class: 'icon-btn',
        href: '#/users/' + encodeURIComponent(me.username),
        'aria-label': 'プロフィール',
        title: 'プロフィール',
      }, avatar(me, 'small')),
      h('button', { type: 'button', class: 'logout-btn', onclick: () => { logout(); navigate('#/login'); } }, 'ログアウト'),
    ),
  );
}

/* =========================================================
 * 入力フォームの部品（S1・S2・S6）
 * ========================================================= */
function field(label, input, hint) {
  const error = h('p', { class: 'error', id: input.id + '-error', hidden: true });
  input.setAttribute('aria-describedby', error.id);
  const wrapper = h('div', { class: 'field' },
    h('label', { for: input.id }, label), input, hint ? h('p', { class: 'hint' }, hint) : null, error);
  wrapper.setError = (message) => {
    error.textContent = message || '';
    error.hidden = !message;
    input.setAttribute('aria-invalid', message ? 'true' : 'false');
  };
  return wrapper;
}

/* =========================================================
 * 画面
 * ========================================================= */

// S1 ユーザー登録（F1-1）
function signupPage() {
  const username = h('input', { id: 'username', autocomplete: 'username' });
  const displayName = h('input', { id: 'display-name', autocomplete: 'name' });
  const email = h('input', { id: 'email', type: 'email', autocomplete: 'email' });
  const password = h('input', { id: 'password', type: 'password', autocomplete: 'new-password' });

  const fields = {
    username: field('ユーザー名', username, '英数字と _ の3〜15文字。@ のあとに表示されます'),
    displayName: field('表示名', displayName),
    email: field('メールアドレス', email),
    password: field('パスワード', password, '8文字以上'),
  };

  // 入力のルール（F1「4. 入力のルール」）。問題がなければ null を返す
  const rules = {
    username: () => {
      if (!/^[A-Za-z0-9_]{3,15}$/.test(username.value)) return '3〜15文字の英数字と _ で入力してください';
      if (userByName(username.value)) return 'すでに使われています';
      return null;
    },
    displayName: () => {
      const count = charCount(displayName.value.trim());
      return count < 1 || count > MAX_DISPLAY_NAME ? '1〜50文字で入力してください' : null;
    },
    email: () => {
      if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.value)) return 'メールアドレスの形で入力してください';
      if (db.users.some((u) => u.email.toLowerCase() === email.value.toLowerCase())) return 'すでに使われています';
      return null;
    },
    password: () => (password.value.length < 8 ? '8文字以上で入力してください' : null),
  };
  const inputs = { username, displayName, email, password };

  // リアルタイムの入力チェック：入力欄から離れたときにチェックし、
  // 一度チェックした欄は、そのあと入力するたびにチェックし直す（打ち始めからエラーを出さないため）
  const touched = {};
  Object.entries(inputs).forEach(([key, input]) => {
    input.addEventListener('blur', () => {
      if (input.value === '' && !touched[key]) return;
      touched[key] = true;
      fields[key].setError(rules[key]());
    });
    input.addEventListener('input', () => {
      if (touched[key]) fields[key].setError(rules[key]());
    });
  });

  const submit = (event) => {
    event.preventDefault();
    let ok = true;
    Object.keys(fields).forEach((key) => {
      touched[key] = true;
      const error = rules[key]();
      fields[key].setError(error);
      if (error) ok = false;
    });
    if (!ok) return;

    const user = {
      id: db.nextId.user++,
      username: username.value,
      displayName: displayName.value.trim(),
      email: email.value,
      password: password.value,
      bio: '',
      avatar: null,
      createdAt: new Date().toISOString(),
    };
    db.users.push(user);
    saveData();
    login(user);
    toast('ようこそ、' + user.displayName + ' さん');
    navigate('#/');
  };

  return h('form', { class: 'form', novalidate: true, onsubmit: submit },
    h('h1', { class: 'logo' }, APP_NAME),
    fields.username, fields.displayName, fields.email, fields.password,
    h('button', { type: 'submit', class: 'btn btn-block' }, '登録する'),
    h('p', { class: 'form-links' }, h('a', { href: '#/login' }, 'アカウントをお持ちの方はこちら')),
  );
}

// S2 ログイン（F1-2）
function loginPage() {
  const email = h('input', { id: 'email', type: 'email', autocomplete: 'email' });
  const password = h('input', { id: 'password', type: 'password', autocomplete: 'current-password' });
  const error = h('p', { class: 'error', role: 'alert', hidden: true });

  const submit = (event) => {
    event.preventDefault();
    const user = db.users.find((u) => u.email.toLowerCase() === email.value.toLowerCase());
    if (!user || user.password !== password.value) {
      // どちらが違うかは教えない（F1「5. 決まりごと」）
      error.textContent = 'メールアドレスまたはパスワードが違います';
      error.hidden = false;
      return;
    }
    login(user);
    navigate('#/');
  };

  const expiredNotice = sessionExpired
    ? h('p', { class: 'error', role: 'alert' }, '30分操作がなかったため、ログアウトしました。もう一度ログインしてください')
    : null;
  sessionExpired = false;

  return h('form', { class: 'form', novalidate: true, onsubmit: submit },
    h('h1', { class: 'logo' }, APP_NAME),
    expiredNotice,
    field('メールアドレス', email),
    field('パスワード', password),
    error,
    h('button', { type: 'submit', class: 'btn btn-block' }, 'ログイン'),
    h('p', { class: 'form-links' }, h('a', { href: '#/signup' }, '新規登録はこちら')),
    h('p', { class: 'demo-hint' }, '見本のアカウント：yamada@example.com / password123（ほかに sato・suzuki・koyama・yamamoto も同じパスワード）'),
  );
}

// 投稿フォーム（F3-1・F4-1）
function composeForm(me) {
  let images = []; // 選んだ画像の data URL
  const textarea = h('textarea', { class: 'textarea', 'aria-label': '投稿の本文', placeholder: 'いまどうしてる？' });
  const fileInput = h('input', { type: 'file', accept: IMAGE_TYPES.join(','), multiple: true, hidden: true });
  const imageButton = h('button', { type: 'button', class: 'btn-text', onclick: () => fileInput.click() }, '🖼 画像');
  const submit = h('button', { type: 'submit', class: 'btn' }, '投稿');
  const previews = h('div', { class: 'previews' });
  const error = h('p', { class: 'error', role: 'alert', hidden: true });

  const refresh = () => {
    submit.disabled = !validBody(textarea.value);
    imageButton.disabled = images.length >= MAX_IMAGES;
    previews.replaceChildren(...images.map((src, i) => h('div', { class: 'preview' },
      h('img', { src, alt: '選んだ画像 ' + (i + 1) }),
      h('button', {
        type: 'button',
        'aria-label': '画像 ' + (i + 1) + ' を外す',
        onclick: () => { images.splice(i, 1); refresh(); },
      }, '×'))));
  };

  fileInput.addEventListener('change', async () => {
    error.hidden = true;
    const files = Array.from(fileInput.files);
    fileInput.value = '';
    for (const file of files) {
      if (images.length >= MAX_IMAGES) {
        error.textContent = '画像は4枚まで付けられます';
        error.hidden = false;
        break;
      }
      try {
        images.push(await readImage(file));
      } catch (e) {
        error.textContent = e.message;
        error.hidden = false;
      }
    }
    refresh();
  });

  const form = h('form', {
    class: 'compose',
    onsubmit: (event) => {
      event.preventDefault();
      if (!validBody(textarea.value)) return;
      submit.disabled = true; // 二重に投稿されないようにする
      db.posts.push({
        id: db.nextId.post++,
        userId: me.id,
        body: textarea.value,
        images,
        createdAt: new Date().toISOString(),
        editedAt: null,
      });
      saveData();
      toast('投稿しました');
      render();
    },
  },
  avatar(me),
  h('div', { class: 'compose-main' },
    textarea,
    previews,
    error,
    h('div', { class: 'compose-bar' }, imageButton, fileInput, h('span', { class: 'spacer' }),
      counter(textarea, MAX_BODY, refresh), submit),
  ));
  refresh();
  return form;
}

// S3 タイムライン（F2）
// タブに出す投稿（新しい順）。data は db か、読み直したデータ
function timelinePosts(data, me, tab) {
  let posts = data.posts.slice();
  if (tab === 'following') {
    const ids = new Set(data.follows.filter((f) => f.followerId === me.id).map((f) => f.followeeId));
    ids.add(me.id);
    posts = posts.filter((p) => ids.has(p.userId));
  }
  return posts.sort(newestFirst);
}

function timelinePage(me, params) {
  const tab = params.get('tab') === 'following' ? 'following' : 'all';
  const posts = timelinePosts(db, me, tab);

  const tabs = h('nav', { class: 'tabs', 'aria-label': 'タイムラインの種類' },
    h('a', { href: '#/', 'aria-current': tab === 'all' ? 'page' : null }, 'すべて'),
    h('a', { href: '#/?tab=following', 'aria-current': tab === 'following' ? 'page' : null }, 'フォロー中'));

  let list;
  if (posts.length > 0) {
    list = pagedList(posts, (p) => postCard(p, me));
  } else if (tab === 'following') {
    list = h('div', { class: 'notice' },
      h('p', null, 'まだ投稿がありません。ユーザーを検索してフォローしてみましょう'),
      h('a', { class: 'btn', href: '#/search' }, 'ユーザーを探す'));
  } else {
    list = h('div', { class: 'notice' }, h('p', null, 'まだ投稿がありません。最初の投稿をしてみましょう'));
  }

  // 新しい投稿は一覧に勝手に足さない。押したときだけ、保存してあるデータを読み直して描き直す（F2-5「最新を読み込む」）
  const reload = h('div', { class: 'more' },
    h('button', { type: 'button', class: 'btn-text', onclick: () => { db = loadData(); render(); } }, '最新を読み込む'));

  // 60秒ごとに新しい投稿があるかだけを確かめ、あれば画面に浮かせて知らせる（F2-6）。
  // 押すと一番上までスクロールして読み直す。タイマーは描き直すたびに render() が止める
  const shownIds = new Set(posts.map((p) => p.id));
  const banner = h('output', { class: 'new-posts' });
  newPostsTimer = setInterval(() => {
    if (document.hidden || banner.firstChild) return;
    if (!timelinePosts(loadData(), me, tab).some((p) => !shownIds.has(p.id))) return;
    banner.append(h('button', {
      type: 'button',
      class: 'btn',
      onclick: () => { window.scrollTo({ top: 0, behavior: 'smooth' }); db = loadData(); render(); },
    }, h('span', { 'aria-hidden': 'true' }, '↑ '), '新しい投稿があります'));
  }, NEW_POSTS_CHECK_MS);

  return h('main', null, banner, composeForm(me), tabs, reload, list);
}

// S4 投稿詳細（F3-2〜4・F5）
function postPage(me, id) {
  const post = postById(id);
  const title = h('h1', { class: 'page-title' }, backButton(), '投稿');
  if (!post) {
    return h('main', null, title, h('div', { class: 'notice' },
      h('p', null, 'この投稿は削除されました'), h('a', { href: '#/' }, 'タイムラインに戻る')));
  }

  // コメントの入力欄（F5-1）
  const textarea = h('textarea', { class: 'textarea', 'aria-label': 'コメント', placeholder: 'コメントを書く' });
  const send = h('button', { type: 'submit', class: 'btn' }, '送信');
  const commentForm = h('form', {
    class: 'compose',
    onsubmit: (event) => {
      event.preventDefault();
      if (!validBody(textarea.value)) return;
      send.disabled = true;
      db.comments.push({
        id: db.nextId.comment++,
        postId: post.id,
        userId: me.id,
        body: textarea.value,
        createdAt: new Date().toISOString(),
      });
      saveData();
      toast('コメントしました');
      render();
    },
  },
  avatar(me),
  h('div', { class: 'compose-main' }, textarea,
    h('div', { class: 'compose-bar' }, h('span', { class: 'spacer' }),
      counter(textarea, MAX_BODY, () => { send.disabled = !validBody(textarea.value); }), send)));

  // コメントの一覧（F5-2・F5-3）。古い順
  const comments = db.comments.filter((c) => c.postId === post.id).sort(oldestFirst);
  const commentItem = (comment) => {
    const author = userById(comment.userId);
    return h('div', { class: 'comment' },
      profileLink(author, avatar(author, 'small')),
      h('div', { class: 'post-main' },
        h('div', { class: 'post-head' },
          profileLink(author, h('span', { class: 'name' }, author.displayName)),
          profileLink(author, h('span', { class: 'username' }, '@' + author.username)),
          h('span', { class: 'time' }, '・ ' + relativeTime(comment.createdAt)),
          comment.userId === me.id
            ? h('span', { class: 'owner-actions' }, h('button', {
              type: 'button',
              class: 'btn-text danger',
              onclick: async () => {
                if (!(await confirmDialog('このコメントを削除しますか？', '削除'))) return;
                db.comments = db.comments.filter((c) => c.id !== comment.id);
                saveData();
                toast('コメントを削除しました');
                render();
              },
            }, '削除'))
            : null),
        h('p', { class: 'post-body' }, comment.body)));
  };

  return h('main', null,
    title,
    postCard(post, me, { detail: true }),
    commentForm,
    comments.length > 0 ? pagedList(comments, commentItem) : h('div', { class: 'notice' }, h('p', null, 'まだコメントはありません')));
}

// S5 プロフィール（F7-1・F8-3）
function profilePage(me, username) {
  const user = userByName(username);
  if (!user) {
    return h('main', null, h('h1', { class: 'page-title' }, backButton(), 'プロフィール'),
      h('div', { class: 'notice' }, h('p', null, 'このユーザーは見つかりませんでした')));
  }
  const base = '#/users/' + encodeURIComponent(user.username);
  const counts = h('div', { class: 'counts' });
  const updateCounts = () => counts.replaceChildren(
    h('a', { href: base + '/following' }, h('strong', null, String(followingCount(user.id))), ' フォロー中'),
    h('a', { href: base + '/followers' }, h('strong', null, String(followerCount(user.id))), ' フォロワー'));
  updateCounts();

  const action = user.id === me.id
    ? h('a', { class: 'btn-outline', href: '#/settings/profile' }, '編集')
    : followButton(user, me, updateCounts);

  const posts = db.posts.filter((p) => p.userId === user.id).sort(newestFirst);

  return h('main', null,
    h('h1', { class: 'page-title' }, backButton(), user.displayName),
    h('section', { class: 'profile' },
      h('div', { class: 'profile-top' }, avatar(user, 'large'), action),
      h('h2', null, user.displayName),
      h('div', { class: 'muted' }, '@' + user.username),
      user.bio ? h('p', { class: 'bio' }, user.bio) : null,
      counts),
    posts.length > 0 ? pagedList(posts, (p) => postCard(p, me)) : h('div', { class: 'notice' }, h('p', null, 'まだ投稿がありません')));
}

// S6 プロフィール編集（F7-2）
function profileEditPage(me) {
  let newAvatar = me.avatar;
  const preview = h('span');
  const showPreview = () => preview.replaceChildren(avatar({ ...me, avatar: newAvatar }, 'large'));
  showPreview();

  const fileInput = h('input', { type: 'file', accept: IMAGE_TYPES.join(','), hidden: true });
  const avatarError = h('p', { class: 'error', role: 'alert', hidden: true });
  fileInput.addEventListener('change', async () => {
    const file = fileInput.files[0];
    fileInput.value = '';
    if (!file) return;
    try {
      newAvatar = await readImage(file);
      avatarError.hidden = true;
      showPreview();
    } catch (e) {
      avatarError.textContent = e.message;
      avatarError.hidden = false;
    }
  });

  const displayName = h('input', { id: 'display-name', value: me.displayName });
  const bio = h('textarea', { id: 'bio', rows: 4, value: me.bio });
  const nameField = field('表示名', displayName);
  const bioField = field('自己紹介', bio);
  bioField.append(counter(bio, MAX_BIO));

  const submit = (event) => {
    event.preventDefault();
    const name = displayName.value.trim();
    const nameError = charCount(name) < 1 || charCount(name) > MAX_DISPLAY_NAME ? '1〜50文字で入力してください' : null;
    const bioError = charCount(bio.value) > MAX_BIO ? '160文字までで入力してください' : null;
    nameField.setError(nameError);
    bioField.setError(bioError);
    if (nameError || bioError) return;
    me.displayName = name;
    me.bio = bio.value;
    me.avatar = newAvatar;
    saveData();
    toast('プロフィールを保存しました');
    navigate('#/users/' + encodeURIComponent(me.username));
  };

  return h('main', null,
    h('h1', { class: 'page-title' }, backButton(), 'プロフィールを編集'),
    h('form', { class: 'form', novalidate: true, onsubmit: submit },
      h('div', { class: 'field' },
        h('div', { class: 'profile-top' }, preview,
          h('button', { type: 'button', class: 'btn-outline', onclick: () => fileInput.click() }, '画像を変更')),
        fileInput, avatarError),
      nameField,
      bioField,
      h('button', { type: 'submit', class: 'btn btn-block' }, '保存')));
}

// S7 フォロー・フォロワー一覧（F8-4）
function followListPage(me, username, kind) {
  const user = userByName(username);
  if (!user) {
    return h('main', null, h('h1', { class: 'page-title' }, backButton(), 'フォロー'),
      h('div', { class: 'notice' }, h('p', null, 'このユーザーは見つかりませんでした')));
  }
  const base = '#/users/' + encodeURIComponent(user.username);
  const relations = db.follows
    .filter((f) => (kind === 'following' ? f.followerId === user.id : f.followeeId === user.id))
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt)); // 新しくフォローした順
  const users = relations.map((f) => userById(kind === 'following' ? f.followeeId : f.followerId));

  return h('main', null,
    h('h1', { class: 'page-title' }, backButton(), user.displayName + ' ', h('span', { class: 'muted' }, '@' + user.username)),
    h('nav', { class: 'tabs', 'aria-label': 'フォローの種類' },
      h('a', { href: base + '/following', 'aria-current': kind === 'following' ? 'page' : null }, 'フォロー中'),
      h('a', { href: base + '/followers', 'aria-current': kind === 'followers' ? 'page' : null }, 'フォロワー')),
    users.length > 0
      ? pagedList(users, (u) => userRow(u, me))
      : h('div', { class: 'notice' }, h('p', null, kind === 'following' ? 'まだだれもフォローしていません' : 'まだフォロワーはいません')));
}

// S8 ユーザー検索（F9）
function searchPage(me, params) {
  const q = params.get('q') || '';
  const input = h('input', { type: 'search', 'aria-label': 'ユーザー名で検索', placeholder: 'ユーザー名で検索', value: q, maxlength: 16 });
  const form = h('form', {
    class: 'search-form',
    role: 'search',
    onsubmit: (event) => {
      event.preventDefault();
      navigate('#/search?q=' + encodeURIComponent(input.value));
    },
  }, h('label', { class: 'search-input' }, h('span', { 'aria-hidden': 'true' }, '@'), input),
  h('button', { type: 'submit', class: 'btn' }, '検索'));

  const children = [h('h1', { class: 'page-title' }, backButton(), 'ユーザー検索'), form];

  if (params.has('q')) {
    // 前後の空白と先頭の @ を除いて、1〜15文字（F9「4. 検索のルール」）
    const keyword = q.trim().replace(/^@/, '');
    if (keyword.length < 1 || keyword.length > 15) {
      children.push(h('p', { class: 'error notice' }, '@ を除いて1〜15文字で入力してください'));
    } else {
      const lower = keyword.toLowerCase();
      const results = db.users
        .filter((u) => u.username.toLowerCase().includes(lower))
        .sort((a, b) => {
          const exact = Number(b.username.toLowerCase() === lower) - Number(a.username.toLowerCase() === lower);
          return exact || a.username.toLowerCase().localeCompare(b.username.toLowerCase());
        });
      children.push(h('p', { class: 'result-title' }, '「' + keyword + '」の検索結果'));
      children.push(results.length > 0
        ? pagedList(results, (u) => userRow(u, me))
        : h('div', { class: 'notice' }, h('p', null, '「' + keyword + '」に一致するユーザーは見つかりませんでした')));
    }
  } else {
    children.push(h('div', { class: 'notice' }, h('p', null, 'ユーザー名（@ のあとの部分）の一部を入力して検索します')));
  }
  return h('main', null, ...children);
}

/* =========================================================
 * 画面の切り替え（URL の # のあとで画面を決める）
 * ========================================================= */
function parseHash() {
  const raw = location.hash.slice(1) || '/';
  const [path, query] = raw.split('?');
  return { path: path || '/', params: new URLSearchParams(query || '') };
}

let lastPath = null;
let newPostsTimer = null; // タイムラインで新しい投稿を確かめるタイマー（F2-6）

function render() {
  // 画面を描き直すときは、前の画面のタイマーを止める（タイムラインなら描き直したときにまた始まる）
  clearInterval(newPostsTimer);
  newPostsTimer = null;

  const app = document.getElementById('app');
  const { path, params } = parseHash();
  const me = currentUser();
  const publicPage = path === '/login' || path === '/signup';

  // ログインしていなければログイン画面へ（F1-4）。ログイン中に登録・ログイン画面を開いたらタイムラインへ
  // （hash を変えると hashchange で render がもう一度呼ばれる）
  if (!me && !publicPage) { location.hash = '#/login'; return; }
  if (me && publicPage) { location.hash = '#/'; return; }

  let page;
  let m;
  if (path === '/signup') page = signupPage();
  else if (path === '/login') page = loginPage();
  else if (path === '/') page = timelinePage(me, params);
  else if ((m = path.match(/^\/posts\/(\d+)$/))) page = postPage(me, Number(m[1]));
  else if ((m = path.match(/^\/users\/([^/]+)\/(following|followers)$/))) page = followListPage(me, decodeURIComponent(m[1]), m[2]);
  else if ((m = path.match(/^\/users\/([^/]+)$/))) page = profilePage(me, decodeURIComponent(m[1]));
  else if (path === '/settings/profile') page = profileEditPage(me);
  else if (path === '/search') page = searchPage(me, params);
  else page = h('main', null, h('div', { class: 'notice' }, h('p', null, 'ページが見つかりませんでした'), h('a', { href: '#/' }, 'タイムラインに戻る')));

  app.replaceChildren(...[me ? header(me) : null, page].filter(Boolean));

  // 別の画面に移ったときだけ、一番上に戻す（いいねなどで描き直したときは位置を保つ）
  const key = path + '?' + params.toString();
  if (key !== lastPath) window.scrollTo(0, 0);
  lastPath = key;
}

window.addEventListener('hashchange', render);

document.getElementById('reset-data').addEventListener('click', async () => {
  if (!(await confirmDialog('投稿やアカウントをすべて消して、見本のデータに戻しますか？', '戻す'))) return;
  localStorage.removeItem(DATA_KEY);
  sessionStorage.removeItem(SESSION_KEY);
  db = createSeed();
  navigate('#/login');
});

render();
