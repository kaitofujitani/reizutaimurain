#!/usr/bin/env bash
# 今のコミットのアプリ（サーバーと画面）を AWS に載せる。先に terraform apply で環境を作っておく。
# 途中で変える内容が表示されるので、確かめてから yes と入力する
set -euo pipefail
cd "$(dirname "$0")"

# どのコードが動いているかをタグで分かるようにするため、コミットしていない変更があれば止める
if [ -n "$(git status --porcelain -- ../backend ../frontend)" ]; then
  echo "backend/ か frontend/ に、コミットしていない変更があります" >&2
  exit 1
fi
tag=$(git rev-parse --short=12 HEAD)

region=$(terraform output -raw region)
repository=$(terraform output -raw ecr_repository_url)
bucket=$(terraform output -raw web_bucket)
distribution=$(terraform output -raw distribution_id)
cluster=$(terraform output -raw cluster)
service=$(terraform output -raw service)

echo "== 1. サーバーのイメージを作って ECR に送る（${tag}）"
if aws ecr describe-images --region "$region" --repository-name "${repository#*/}" --image-ids imageTag="$tag" >/dev/null 2>&1; then
  echo "同じ版がもうあるので使う"
else
  aws ecr get-login-password --region "$region" | docker login --username AWS --password-stdin "${repository%%/*}"
  docker build --platform linux/arm64 --provenance=false -t "$repository:$tag" ../backend
  docker push "$repository:$tag"
fi

echo "== 2. コンテナを新しい版に入れ替える"
terraform apply -var "image_tag=$tag"
aws ecs wait services-stable --region "$region" --cluster "$cluster" --services "$service"

# 新しい版が起動できないと ECS が前の版に戻し、そのままでも「安定した」になる。本当に新しい版かを確かめる
running=$(aws ecs describe-services --region "$region" --cluster "$cluster" --services "$service" \
  --query 'services[0].deployments[?status==`PRIMARY`].taskDefinition | [0]' --output text)
image=$(aws ecs describe-task-definition --region "$region" --task-definition "$running" \
  --query 'taskDefinition.containerDefinitions[0].image' --output text)
if [ "$image" != "$repository:$tag" ]; then
  echo "新しい版が起動できず、前の版に戻りました。CloudWatch のログを確かめてください" >&2
  exit 1
fi

echo "== 3. 画面をビルドして S3 に置く"
(cd ../frontend && npm ci && npm run build)
# 名前に中身の印が付くファイル（assets/）は長くキャッシュし、index.html は毎回確かめさせる。
# 前の画面を開いている人のために、古い assets/ は消さない
aws s3 sync ../frontend/dist/assets "s3://$bucket/assets" --region "$region" --cache-control "public,max-age=31536000,immutable"
aws s3 cp ../frontend/dist/favicon.svg "s3://$bucket/favicon.svg" --region "$region" --cache-control "public,max-age=3600"
aws s3 cp ../frontend/dist/index.html "s3://$bucket/index.html" --region "$region" --cache-control "no-cache"
aws cloudfront create-invalidation --distribution-id "$distribution" --paths /index.html /favicon.svg >/dev/null

echo "できました：$(terraform output -raw url)"
