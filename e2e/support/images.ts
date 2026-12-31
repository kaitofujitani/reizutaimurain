/** 1×1 の本物の PNG（サーバーはファイルの先頭のバイトで形式を確かめるので、中身も PNG にする） */
const PNG = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==",
  "base64",
);

export function png(name: string) {
  return { name, mimeType: "image/png", buffer: PNG };
}
