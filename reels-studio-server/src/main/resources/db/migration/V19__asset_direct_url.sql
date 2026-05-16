-- ============================================================
-- V19 · 浏览器插件 P3.5 · asset.direct_url
--
-- 浏览器插件 main-world fetch hook 抓到的真实可下载视频直链
-- (抖音 aweme/v1/web/aweme/detail 的 video.play_addr.url_list[0]、
-- 小红书 feed 的 stream.h264[0].master_url、B站 playurl 的 durl[0].url)。
--
-- 不为空时,AssetMediaFetcher 跳过 yt-dlp,直接 HTTP GET 这个 URL,
-- 速度快且无需 cookies.txt。
-- ============================================================

ALTER TABLE asset
    ADD COLUMN IF NOT EXISTS direct_url VARCHAR(2000);

COMMENT ON COLUMN asset.direct_url IS '浏览器插件抓取的真实视频直链(优先于 source_url 下载),P3.5';
