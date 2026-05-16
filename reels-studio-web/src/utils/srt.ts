/**
 * SRT 字幕解析工具 · 从 AssetDetailPanel 抽出
 *
 * 支持 "HH:MM:SS,mmm" 和 "HH:MM:SS.mmm" 两种时间码格式。
 */

export interface SrtLine {
  index: number
  startSec: number
  endSec: number
  text: string
}

/** 解析一条时间码字符串为秒数。 */
export function parseSrtTimecode(t: string): number {
  const [hms, ms] = t.replace(',', '.').split('.')
  const [h, m, s] = hms.split(':').map(Number)
  return h * 3600 + m * 60 + s + (parseFloat('0.' + (ms ?? '0')) || 0)
}

/** 把完整 SRT 文本解析成有序行数组。空行跳过,无效 block 跳过。 */
export function parseSrt(srt: string): SrtLine[] {
  const blocks = srt.trim().split(/\n\n+/)
  const lines: SrtLine[] = []
  for (const block of blocks) {
    const rows = block.trim().split('\n')
    if (rows.length < 2) continue
    const idx = parseInt(rows[0].trim(), 10)
    const timeParts = rows[1].match(
      /(\d{2}:\d{2}:\d{2}[,.]\d{3})\s*-->\s*(\d{2}:\d{2}:\d{2}[,.]\d{3})/,
    )
    if (!timeParts) continue
    const text = rows.slice(2).join(' ').trim()
    if (!text) continue
    lines.push({
      index: isNaN(idx) ? lines.length + 1 : idx,
      startSec: parseSrtTimecode(timeParts[1]),
      endSec: parseSrtTimecode(timeParts[2]),
      text,
    })
  }
  return lines
}

/** 把秒数格式化为 MM:SS 或 HH:MM:SS(超过 1 小时才带 H)。 */
export function formatSrtTime(sec: number): string {
  const h = Math.floor(sec / 3600)
  const m = Math.floor((sec % 3600) / 60)
  const s = Math.floor(sec % 60)
  if (h > 0) {
    return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
  }
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
}
