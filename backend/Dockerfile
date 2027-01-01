# 公開用のサーバー（Spring Boot）のイメージ。ECS Fargate で動かす（docs/infra.md）
# 秘密の値は入れない。DB の接続先や JWT の鍵は、起動するときに環境変数で渡す（docs/api.md「1.5 環境変数」）

# 1. ビルド
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
# 先に Gradle だけを用意する（コードを変えただけなら、ここは前の結果を使い回せる）
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN ./gradlew --no-daemon --version
COPY src src
# テストと静的解析は CI で済ませているので、ここでは jar を作るだけにする
RUN ./gradlew --no-daemon bootJar && mv build/libs/*.jar app.jar

# 2. 実行。ビルドの道具やソースコードは入れない
FROM eclipse-temurin:25-jre
WORKDIR /app
# 管理者（root）では動かさない
RUN useradd --system --no-create-home app
COPY --from=build /app/app.jar app.jar
USER app
EXPOSE 8080
# メモリーは、コンテナに割り当てた分の75%までをヒープに使う
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
