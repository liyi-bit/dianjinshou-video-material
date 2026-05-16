# 运行时镜像（JAR 由 deploy 脚本在本地编译后传入，不在服务器做 Maven 构建）
FROM eclipse-temurin:21-jre-alpine

# ffmpeg / ffprobe（AI 解析 P0 需要）—— 使用阿里云镜像加速
RUN sed -i 's/dl-cdn.alpinelinux.org/mirrors.aliyun.com/g' /etc/apk/repositories \
    && apk add --no-cache ffmpeg

WORKDIR /app

COPY app.jar app.jar

EXPOSE 8080

# 默认 prod；docker-compose.quanyu.yml 用 SPRING_PROFILES_ACTIVE=quanyu 覆盖
ENV SPRING_PROFILES_ACTIVE=prod

ENTRYPOINT ["java", "-jar", "app.jar"]
