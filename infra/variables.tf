variable "name" {
  description = "AWS に作るものの名前の先頭に付ける文字"
  type        = string
  default     = "reizutaimurain"
}

variable "region" {
  description = "作る場所。東京が使えないためシドニー（docs/infra.md「リージョンについて」）"
  type        = string
  default     = "ap-southeast-2"
}

variable "image_tag" {
  description = "動かすイメージのタグ。空ならコンテナを動かさない（最初に環境だけを作るとき）。deploy.sh が渡す"
  type        = string
  default     = ""
}

variable "secrets_version" {
  description = "DB のパスワードと JWT の鍵の版。作り直したいときに1つ増やす"
  type        = number
  default     = 1
}
