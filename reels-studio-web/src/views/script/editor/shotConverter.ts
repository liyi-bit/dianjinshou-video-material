/**
 * Shot ↔ TipTap doc 格式转换 · TASK-M2-004
 *
 * shotsToTiptapDoc : 加载脚本时把 Shot[] → TipTap doc JSON(供 editor.setContent)
 * tiptapDocToShots : 保存时把 TipTap doc JSON → Shot[](供 PUT /v1/scripts/{id})
 *
 * Mapping(双向):
 *   Shot.index           ↔ shotCard.attrs.order
 *   Shot.voiceover       ↔ shotScriptSlot 文本内容
 *   Shot.notes           ↔ shotNoteSlot 文本内容
 *   Shot.visual          ↔ shotDescSlot 文本内容
 *   Shot.params.duration ↔ shotCard.attrs.duration
 *   Shot.params.scene    ↔ shotCard.attrs.shotType
 *   Shot.params.camera   ↔ shotCard.attrs.cameraType
 *   Shot.params.sfx      ↔ (保留字段,编辑器暂不展示)
 *   Shot.params.props    ↔ (保留字段,编辑器暂不展示)
 *   Shot.assetRefs[].assetId ↔ assetRef.attrs.assetCode (业务码 AST-xxx)
 *   Shot.assetRefs[].label   ↔ assetRef.attrs.title
 *   Shot.assetRefs[].range   ↔ '' (固定空字符串，TipTap 不存 range)
 */
import type { Shot } from '@/types/script'

// -------- Internal TipTap JSON types --------

interface TiptapText {
  type: 'text'
  text?: string
  marks?: Array<{ type: string; attrs?: Record<string, unknown> }>
}

export interface TiptapNode {
  type: string
  attrs?: Record<string, unknown>
  content?: TiptapNode[]
  text?: string
}

export interface TiptapDoc {
  type: 'doc'
  content: TiptapNode[]
}

// -------- Helpers --------

/** Recursively extract plain text from a TipTap node array (strips all marks) */
function extractText(nodes: TiptapNode[] | undefined): string {
  if (!nodes) return ''
  return nodes
    .map((n) => {
      if (n.type === 'text') return (n as TiptapText).text ?? ''
      if (n.content) return extractText(n.content)
      return ''
    })
    .join('')
}

/** Build a TipTap inline content array from a plain-text string */
function textContent(text: string): TiptapNode[] {
  if (!text) return []
  return [{ type: 'text', text }]
}

// -------- Public API --------

/**
 * Convert BE Shot[] → TipTap doc JSON for initial editor load.
 * Returns a single empty paragraph when shots array is empty.
 *
 * V43: 第二个参数 shotPreviews 是 {shotIndex(string): url} 映射,
 * 由 BE 在 ScriptDetailDTO.shotPreviews 字段返回,shotCard.previewSrc 按 index 读取。
 */
export function shotsToTiptapDoc(
  shots: Shot[],
  shotPreviews?: Record<string, string> | null,
): TiptapDoc {
  if (!shots || shots.length === 0) {
    return {
      type: 'doc',
      content: [{ type: 'paragraph', content: [] }],
    }
  }

  const previews = shotPreviews ?? {}
  const content: TiptapNode[] = []

  for (const shot of shots) {
    // 分镜卡片节点
    content.push({
      type: 'shotCard',
      attrs: {
        shotId: `shot-${shot.index}`,
        order: shot.index,
        duration: shot.params?.duration ?? null,
        shotType: (shot.params?.scene as string) || null,
        cameraType: (shot.params?.camera as string) || null,
        assetRefs: [],
        previewSrc: previews[String(shot.index)] ?? null,
      },
      content: [
        {
          type: 'shotScriptSlot',
          content: textContent(shot.voiceover ?? ''),
        },
        {
          type: 'shotNoteSlot',
          content: textContent(shot.notes ?? ''),
        },
        {
          type: 'shotDescSlot',
          content: textContent(shot.visual ?? ''),
        },
      ],
    })

    // 紧跟 shotCard 的 assetRef 节点（每个引用一个）
    // thumbnailUrl / duration / format 通过 shots_json 透传存储,刷新后不丢缩略图。
    for (const ref of shot.assetRefs ?? []) {
      content.push({
        type: 'assetRef',
        attrs: {
          assetId:      null,         // 后端不存 numeric PK，渲染时仅依赖 assetCode
          assetCode:    ref.assetId,  // 业务码 AST-xxx
          title:        ref.label,
          thumbnailUrl: ref.thumbnailUrl ?? null,
          duration:     ref.duration ?? null,
          format:       ref.format ?? null,
        },
      })
    }
  }

  return { type: 'doc', content }
}

/**
 * Convert TipTap doc JSON → BE Shot[] for PUT /v1/scripts/{id}.
 * Only extracts plain text; inline mark annotations are not sent to BE
 * (BE stores the raw shots_json TipTap doc for round-trip fidelity).
 */
export function tiptapDocToShots(doc: TiptapDoc): Shot[] {
  if (!doc?.content) return []

  const shots: Shot[] = []

  for (const node of doc.content) {
    if (node.type === 'shotCard') {
      const attrs = (node.attrs ?? {}) as {
        order?: number
        duration?: number | null
        shotType?: string | null
        cameraType?: string | null
      }

      const slotContent = node.content ?? []
      const scriptSlot = slotContent.find((s) => s.type === 'shotScriptSlot')
      const noteSlot   = slotContent.find((s) => s.type === 'shotNoteSlot')
      const descSlot   = slotContent.find((s) => s.type === 'shotDescSlot')

      const notes = extractText(noteSlot?.content)

      shots.push({
        index:     attrs.order ?? shots.length + 1,
        visual:    extractText(descSlot?.content),
        voiceover: extractText(scriptSlot?.content),
        notes:     notes || undefined,
        params: {
          duration: attrs.duration ?? 0,
          scene:    attrs.shotType ?? '',
          camera:   attrs.cameraType ?? '',
          sfx:      '',
          props:    '',
        },
        assetRefs: [],  // 将由紧跟的 assetRef 节点填充
      })
    } else if (node.type === 'assetRef' && shots.length > 0) {
      // assetRef 是 top-level block，紧跟在所属 shotCard 之后
      // assetCode = 业务码（AST-xxx），对应后端 AssetRef.assetId
      const attrs = (node.attrs ?? {}) as {
        assetCode?: string | null
        title?: string
        thumbnailUrl?: string | null
        duration?: number | null
        format?: string | null
      }
      if (!attrs.assetCode) continue  // 跳过 assetCode 缺失的节点
      const lastShot = shots[shots.length - 1]
      lastShot.assetRefs.push({
        assetId:      attrs.assetCode,
        range:        '',
        label:        attrs.title ?? '',
        thumbnailUrl: attrs.thumbnailUrl ?? null,
        duration:     attrs.duration ?? null,
        format:       attrs.format ?? null,
      })
    }
  }

  return shots
}

/**
 * V43 · 从 TipTap doc 中提取 {shotIndex: previewSrc} 映射,
 * 用于 PUT /v1/scripts/{id} 时同步持久化 shot_previews。
 * 保存时调用,确保 reorder/delete 后 index→URL 映射跟 shots 同步。
 */
export function extractShotPreviews(doc: TiptapDoc): Record<string, string> {
  const out: Record<string, string> = {}
  if (!doc?.content) return out
  let order = 0
  for (const node of doc.content) {
    if (node.type !== 'shotCard') continue
    order += 1
    const attrs = (node.attrs ?? {}) as { order?: number; previewSrc?: string | null }
    const idx = attrs.order ?? order
    const url = attrs.previewSrc
    if (typeof url === 'string' && url.length > 0) {
      out[String(idx)] = url
    }
  }
  return out
}

// -------- Outline --------

export interface ShotOutlineItem {
  order: number
  /** First 40 chars of voiceover text */
  preview: string
  /** 镜头时长(秒),null 表示未设 */
  duration: number | null
  /** 景别 key(wide/medium/closeup/extreme_closeup) · S2 StoryboardRail 用 */
  shotType: string | null
  /** 预览帧 URL(ShotCard 本身的 previewSrc 或第一个 AssetRef 的 thumbnailUrl) */
  previewSrc: string | null
}

/** Extract outline items for the left sidebar */
export function extractOutline(doc: TiptapDoc): ShotOutlineItem[] {
  const items: ShotOutlineItem[] = []
  const content = doc?.content ?? []

  for (let i = 0; i < content.length; i++) {
    const n = content[i]
    if (n.type !== 'shotCard') continue

    const attrs = (n.attrs ?? {}) as {
      order?: number
      duration?: number | null
      shotType?: string | null
      previewSrc?: string | null
    }
    const scriptSlot = (n.content ?? []).find((s) => s.type === 'shotScriptSlot')
    const preview = extractText(scriptSlot?.content)

    // Look for the first assetRef node that immediately follows this shotCard
    let previewSrc: string | null = attrs.previewSrc ?? null
    if (!previewSrc) {
      const next = content[i + 1]
      if (next?.type === 'assetRef') {
        previewSrc =
          (next.attrs as { thumbnailUrl?: string | null } | undefined)?.thumbnailUrl ?? null
      }
    }

    items.push({
      order: attrs.order ?? 0,
      preview: preview.slice(0, 40) || '（空）',
      duration: attrs.duration ?? null,
      shotType: attrs.shotType ?? null,
      previewSrc,
    })
  }

  return items
}
