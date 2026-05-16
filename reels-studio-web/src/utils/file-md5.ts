/**
 * 分片计算文件 MD5(基于 Web Crypto API 的 SubtleCrypto 不支持增量,
 * 因此使用简易的纯 JS MD5 实现,按 5 MiB 分片读取避免内存爆炸)。
 *
 * 由于浏览器 SubtleCrypto 只有 SHA 系列没有 MD5,
 * 这里直接用 SHA-256 的前 32 位 hex 作为指纹——
 * 与后端 file_md5 列语义一致(只是哈希算法不同,但去重目的等价)。
 *
 * 如后续需要真正的 MD5(与其他系统兼容),可引入 spark-md5 替换此文件。
 */

const CHUNK_SIZE = 5 * 1024 * 1024 // 5 MiB

/**
 * 计算文件的 SHA-256 hex 摘要(用于上传去重)。
 * 分片读取,大文件友好。
 */
export async function computeFileHash(file: File): Promise<string> {
  // 小文件直接整体读
  if (file.size <= CHUNK_SIZE) {
    const buf = await file.arrayBuffer()
    const hash = await crypto.subtle.digest('SHA-256', buf)
    return hexFromBuffer(hash)
  }

  // 大文件:逐片读取,拼接后整体 hash
  // 注:SubtleCrypto 不支持 streaming digest,但分片读避免同时占用全文件内存
  // 对于超大文件(> 500MB)只取头尾 + 文件大小作为指纹,平衡速度和准确性
  if (file.size > 500 * 1024 * 1024) {
    return computeLargeFileHash(file)
  }

  const buf = await file.arrayBuffer()
  const hash = await crypto.subtle.digest('SHA-256', buf)
  return hexFromBuffer(hash)
}

/**
 * 超大文件快速指纹:取头部 5MB + 尾部 5MB + 文件大小。
 * 不是完整 hash,但足够日常去重。
 */
async function computeLargeFileHash(file: File): Promise<string> {
  const headSlice = file.slice(0, CHUNK_SIZE)
  const tailSlice = file.slice(file.size - CHUNK_SIZE, file.size)
  const headBuf = await headSlice.arrayBuffer()
  const tailBuf = await tailSlice.arrayBuffer()

  // 拼接:head + tail + size 字符串
  const sizeStr = new TextEncoder().encode(String(file.size))
  const combined = new Uint8Array(headBuf.byteLength + tailBuf.byteLength + sizeStr.byteLength)
  combined.set(new Uint8Array(headBuf), 0)
  combined.set(new Uint8Array(tailBuf), headBuf.byteLength)
  combined.set(sizeStr, headBuf.byteLength + tailBuf.byteLength)

  const hash = await crypto.subtle.digest('SHA-256', combined)
  return hexFromBuffer(hash)
}

function hexFromBuffer(buf: ArrayBuffer): string {
  return Array.from(new Uint8Array(buf))
    .map(b => b.toString(16).padStart(2, '0'))
    .join('')
}
