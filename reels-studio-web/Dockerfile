# 直接使用本地预构建的 dist（由 deploy.ps1 在本机执行 npm run build 后上传）
FROM nginx:alpine

COPY dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80
