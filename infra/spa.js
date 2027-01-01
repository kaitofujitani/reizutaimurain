// 画面の URL（/posts/1 など）を直接開いたときに index.html を返す。URL を見て画面を出すのは React（React Router）
function handler(event) {
  var request = event.request;
  var isFile = request.uri.startsWith('/assets/') || request.uri === '/favicon.svg';
  if (!isFile) request.uri = '/index.html';
  return request;
}
