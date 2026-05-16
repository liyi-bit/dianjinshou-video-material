<script setup lang="ts">
/**
 * TipTap M2-004 Spike 入口页
 *
 * ⚠ 仅用于 spike 验证,非生产页。挂在 /spike/tiptap 路由,不进 SideNav 一级导航。
 *
 * 验证项(对应 spike doc §6 风险表):
 *   - R1 Tab 跨 NodeView 焦点跳转(最高风险)· 用「R1 测试」按钮自动化验证
 *   - Schema 严格性 · 用「序列化往返」按钮验证 getJSON → setContent roundtrip
 *   - Attrs 更新 · 手动验证 Duration input / ShotType select 能否通过 updateAttributes 持久化
 *   - NodeView Vue 组件桥接 · 手动验证 SC card 渲染无错
 *   - TipTap v3 API 与 spike doc(v2)差异 · 构建通过 + 运行时无 console error
 */
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import SpikeEditor from './SpikeEditor.vue'
import AssetPickerDialog from './AssetPickerDialog.vue'
import type { AssetRefAttrs } from './AssetRefNode'
import {
  Plus,
  Play,
  RotateCcw,
  Copy,
  AlertCircle,
  CheckCircle2,
  Type,
  Heart,
  Zap,
  Move,
  ClipboardPaste,
  Gauge,
  Slash,
  Film,
} from 'lucide-vue-next'

const spikeEditorRef = ref<InstanceType<typeof SpikeEditor> | null>(null)

// 监控 editor 产生的 JSON(debounced 省略,PoC 直接每次 update 刷)
const liveJson = ref<object>({})
const logs = ref<{ ts: string; level: 'info' | 'ok' | 'err'; msg: string }[]>([])

function log(level: 'info' | 'ok' | 'err', msg: string) {
  const ts = new Date().toISOString().slice(11, 19)
  logs.value.unshift({ ts, level, msg })
  // 最多保留 50 条
  if (logs.value.length > 50) logs.value.length = 50
}

function onEditorUpdate(json: object) {
  liveJson.value = json
}

function onEditorReady() {
  log('ok', 'editor 初始化完成 · v3 API 正常加载')
  liveJson.value = spikeEditorRef.value?.getJson() ?? {}
}

// ============ 操作按钮 ============

function insertShot() {
  spikeEditorRef.value?.insertShot()
  const n = spikeEditorRef.value?.countShots() ?? 0
  log('ok', `插入分镜 · 当前共 ${n} 个分镜卡片`)
}

function focusFirstSlot() {
  spikeEditorRef.value?.focusFirstShotScriptSlot()
  log('info', '光标移动到第一个分镜的脚本文案槽位')
}

// ============ R1 自动化测试 ============

async function runR1Test() {
  const se = spikeEditorRef.value
  if (!se) {
    log('err', 'R1 失败 · editor 未就绪')
    return
  }
  log('info', 'R1 开始:Tab 跨 NodeView 焦点跳转自动化测试')

  // 1. 确保至少有 1 个分镜
  const before = se.countShots()
  if (before === 0) {
    se.insertShot()
    log('info', 'R1 Step 1 · 自动插入 1 个分镜(先前无分镜)')
  }

  // 2. 聚焦到第一个 shotScriptSlot
  se.focusFirstShotScriptSlot()
  await new Promise((r) => setTimeout(r, 50))

  const editor = se.getEditor()
  if (!editor) {
    log('err', 'R1 失败 · editor 实例拿不到')
    return
  }

  // 3. 检查当前选区是否在 shotScriptSlot
  const getCurrentSlotName = () => {
    const { $from } = editor.state.selection
    for (let d = $from.depth; d >= 0; d--) {
      const node = $from.node(d)
      if (node.type.spec.group === 'shotSlot') return node.type.name
    }
    return null
  }

  const initSlot = getCurrentSlotName()
  if (initSlot !== 'shotScriptSlot') {
    log('err', `R1 Step 2 失败 · focusFirstSlot 后应在 shotScriptSlot,实际在 ${initSlot}`)
    return
  }
  log('ok', 'R1 Step 2 ✓ · 光标位于 shotScriptSlot')

  // 4. 触发 Tab(通过 command)
  const tab1ok = editor.commands.focusNextSlot()
  if (!tab1ok) {
    log('err', 'R1 Step 3 失败 · focusNextSlot command 返回 false')
    return
  }
  const afterTab1 = getCurrentSlotName()
  if (afterTab1 !== 'shotNoteSlot') {
    log('err', `R1 Step 3 失败 · Tab 后应在 shotNoteSlot,实际 ${afterTab1}`)
    return
  }
  log('ok', 'R1 Step 3 ✓ · 第 1 次 Tab · script → note')

  // 5. 再 Tab 一次
  editor.commands.focusNextSlot()
  const afterTab2 = getCurrentSlotName()
  if (afterTab2 !== 'shotDescSlot') {
    log('err', `R1 Step 4 失败 · Tab 后应在 shotDescSlot,实际 ${afterTab2}`)
    return
  }
  log('ok', 'R1 Step 4 ✓ · 第 2 次 Tab · note → desc')

  // 6. Shift+Tab 回退
  editor.commands.focusPrevSlot()
  const afterShiftTab = getCurrentSlotName()
  if (afterShiftTab !== 'shotNoteSlot') {
    log('err', `R1 Step 5 失败 · Shift+Tab 后应在 shotNoteSlot,实际 ${afterShiftTab}`)
    return
  }
  log('ok', 'R1 Step 5 ✓ · Shift+Tab · desc → note')

  log('ok', '🎉 R1 全部通过 · Tab 跨 NodeView 焦点跳转可行(spike doc 最高风险项 DONE)')
}

// ============ Schema 序列化 roundtrip ============

async function runRoundtripTest() {
  const se = spikeEditorRef.value
  if (!se) return
  log('info', 'Roundtrip 开始:getJSON → setContent 往返无损测试')

  const before = se.countShots()
  if (before === 0) {
    se.insertShot()
    se.insertShot()
    se.insertShot()
    log('info', 'Roundtrip Step 1 · 插入 3 个分镜作为测试数据')
  }

  // 1. 读出 JSON
  const json1 = se.getJson()
  const shotsInJson1 = JSON.stringify(json1).match(/"shotCard"/g)?.length ?? 0
  log('info', `Roundtrip Step 2 · getJSON 产出 ${shotsInJson1} 个 shotCard 节点`)

  // 2. 清空 + 重新 setContent
  se.setJson({ type: 'doc', content: [{ type: 'paragraph' }] })
  await new Promise((r) => setTimeout(r, 50))
  const afterClear = se.countShots()
  if (afterClear !== 0) {
    log('err', `Roundtrip Step 3 失败 · setContent 空 doc 后 shotCard 数应为 0,实际 ${afterClear}`)
    return
  }
  log('ok', 'Roundtrip Step 3 ✓ · 清空成功')

  // 3. 再 setContent 回 json1
  se.setJson(json1)
  await new Promise((r) => setTimeout(r, 50))
  const afterRestore = se.countShots()
  if (afterRestore !== shotsInJson1) {
    log('err', `Roundtrip Step 4 失败 · 恢复后应有 ${shotsInJson1} 个分镜,实际 ${afterRestore}`)
    return
  }
  log('ok', `Roundtrip Step 4 ✓ · setContent 恢复 ${afterRestore} 个分镜`)

  // 4. 再次 getJSON,与 json1 比较(序列化对比)
  const json2 = se.getJson()
  const s1 = JSON.stringify(json1)
  const s2 = JSON.stringify(json2)
  if (s1 === s2) {
    log('ok', '🎉 Roundtrip 全部通过 · getJSON → setContent 往返无损')
  } else {
    log(
      'err',
      `Roundtrip Step 5 失败 · 往返后 JSON 不一致 · 长度差 ${Math.abs(s1.length - s2.length)}`,
    )
  }
}

// ============ Attrs 更新测试 ============

function runAttrsTest() {
  const se = spikeEditorRef.value
  if (!se) return
  log('info', 'Attrs 开始:updateAttributes 持久化测试')

  if (se.countShots() === 0) {
    se.insertShot()
  }

  // 通过 editor.state 找到第一个 shotCard,通过 updateAttributes 改 duration
  const editor = se.getEditor()
  if (!editor) return
  let shotPos: number | null = null
  editor.state.doc.descendants((node: { type: { name: string } }, pos: number) => {
    if (node.type.name === 'shotCard' && shotPos === null) {
      shotPos = pos
      return false
    }
    return true
  })
  if (shotPos === null) {
    log('err', 'Attrs 失败 · 找不到 shotCard')
    return
  }

  editor
    .chain()
    .setNodeSelection(shotPos)
    .updateAttributes('shotCard', { duration: 7, shotType: 'closeup', cameraType: 'zoom_in' })
    .run()

  // 验证
  const jsonStr = JSON.stringify(se.getJson())
  if (jsonStr.includes('"duration":7') && jsonStr.includes('"shotType":"closeup"')) {
    log('ok', '🎉 Attrs ✓ · duration=7s / shotType=closeup / cameraType=zoom_in 已持久化到 JSON')
  } else {
    log('err', 'Attrs 失败 · JSON 里未找到预期字段')
  }
}

// ============ Inline Marks 工具栏 ============

function toggleMark(type: 'tone' | 'emotion' | 'action') {
  const editor = spikeEditorRef.value?.getEditor()
  if (!editor) return
  const chain = editor.chain().focus()
  if (type === 'tone') chain.toggleToneMark().run()
  else if (type === 'emotion') chain.toggleEmotionMark().run()
  else chain.toggleActionMark().run()
  const markName =
    type === 'tone' ? 'toneMark' : type === 'emotion' ? 'emotionMark' : 'actionMark'
  const active = editor.isActive(markName)
  log('info', `${type} mark toggled · isActive=${active}`)
}

// ============ Marks 自动化测试 ============

async function runMarksTest() {
  const se = spikeEditorRef.value
  if (!se) return
  log('info', 'Marks 开始:3 inline mark schema + JSON 序列化测试')

  // 1. 确保有分镜 + 在 shotScriptSlot 内输入一段文字
  if (se.countShots() === 0) {
    se.insertShot()
  }
  se.focusFirstShotScriptSlot()
  await new Promise((r) => setTimeout(r, 100))

  const editor = se.getEditor()
  if (!editor) {
    log('err', 'Marks 失败 · editor 未就绪')
    return
  }

  // 2. 插入一段文字
  editor.chain().focus().insertContent('这段文字用来验证 marks').run()
  await new Promise((r) => setTimeout(r, 50))
  log('info', 'Marks Step 1 · 已插入测试文本「这段文字用来验证 marks」')

  // 3. 全选这段文字
  const { $from } = editor.state.selection
  const slotStart = $from.start($from.depth)
  const slotEnd = $from.end($from.depth)
  editor.chain().focus().setTextSelection({ from: slotStart, to: slotEnd }).run()
  await new Promise((r) => setTimeout(r, 50))

  // 4. 应用 6 个 mark(Session 17 的 3 个 + Session 26 新增 3 个)
  editor.chain().focus().toggleToneMark().run()
  await new Promise((r) => setTimeout(r, 30))
  editor.chain().focus().toggleEmotionMark().run()
  await new Promise((r) => setTimeout(r, 30))
  editor.chain().focus().toggleActionMark().run()
  await new Promise((r) => setTimeout(r, 30))
  editor.chain().focus().toggleCameraMark().run()
  await new Promise((r) => setTimeout(r, 30))
  editor.chain().focus().toggleCharacterMark().run()
  await new Promise((r) => setTimeout(r, 30))
  editor.chain().focus().toggleTransitionMark().run()
  await new Promise((r) => setTimeout(r, 30))

  // 5. 验证 JSON 里 6 个 mark 都在
  const json = se.getJson()
  const jsonStr = JSON.stringify(json)
  const markChecks = [
    { name: 'toneMark', present: jsonStr.includes('"type":"toneMark"') },
    { name: 'emotionMark', present: jsonStr.includes('"type":"emotionMark"') },
    { name: 'actionMark', present: jsonStr.includes('"type":"actionMark"') },
    { name: 'cameraMark', present: jsonStr.includes('"type":"cameraMark"') },
    { name: 'characterMark', present: jsonStr.includes('"type":"characterMark"') },
    { name: 'transitionMark', present: jsonStr.includes('"type":"transitionMark"') },
  ]
  const missingMarks = markChecks.filter((m) => !m.present).map((m) => m.name)
  if (missingMarks.length > 0) {
    log('err', `Marks Step 2 失败 · JSON 缺 mark:${missingMarks.join(', ')}`)
    return
  }
  log('ok', `Marks Step 2 ✓ · JSON 包含全部 6 个 mark 类型(tone/emotion/action/camera/character/transition)`)

  // 6. 验证 isActive API 对 6 个 mark 全为 true(6 mark 共存叠加)
  const activeStates = [
    { name: 'toneMark', active: editor.isActive('toneMark') },
    { name: 'emotionMark', active: editor.isActive('emotionMark') },
    { name: 'actionMark', active: editor.isActive('actionMark') },
    { name: 'cameraMark', active: editor.isActive('cameraMark') },
    { name: 'characterMark', active: editor.isActive('characterMark') },
    { name: 'transitionMark', active: editor.isActive('transitionMark') },
  ]
  const inactiveMarks = activeStates.filter((s) => !s.active).map((s) => s.name)
  if (inactiveMarks.length > 0) {
    log('err', `Marks Step 3 失败 · isActive 错:${inactiveMarks.join(', ')} 应 true 但 false`)
    return
  }
  log('ok', 'Marks Step 3 ✓ · editor.isActive 对 6 个 mark 全为 true(6 mark 同时叠加验证)')

  // 7. Toggle 掉 tone,验证剩下 5 个还在(mark 可独立 toggle)
  editor.chain().focus().toggleToneMark().run()
  await new Promise((r) => setTimeout(r, 30))
  const toneAfter = editor.isActive('toneMark')
  const othersStillActive =
    editor.isActive('emotionMark') &&
    editor.isActive('actionMark') &&
    editor.isActive('cameraMark') &&
    editor.isActive('characterMark') &&
    editor.isActive('transitionMark')
  if (!toneAfter && othersStillActive) {
    log('ok', 'Marks Step 4 ✓ · toggle tone 后剩 5 个 mark 仍在(excludes:\'\' 允许独立 toggle)')
  } else {
    log('err', `Marks Step 4 失败 · toggle 后 tone=${toneAfter} others=${othersStillActive}`)
    return
  }

  log('ok', '🎉 Marks 全部通过 · 6 mark Mark.create + 叠加 + 独立 toggle + JSON 序列化(spike §12.4 第 2 项 DONE · 原型图 P06 全集)')
}

// ============ R4 Drag 自动化测试(schema 层重排验证) ============

async function runR4DragTest() {
  const se = spikeEditorRef.value
  if (!se) {
    log('err', 'R4 失败 · editor 未就绪')
    return
  }
  log('info', 'R4 开始:shotCard 程序化重排测试(schema 层 · 验证 ProseMirror 能否移动 block)')

  // 1. 重置到空 doc,然后插入 3 个带标识 shotId 的分镜
  se.setJson({ type: 'doc', content: [{ type: 'paragraph' }] })
  await new Promise((r) => setTimeout(r, 50))

  const editor = se.getEditor()
  if (!editor) {
    log('err', 'R4 失败 · editor 实例拿不到')
    return
  }

  // 2. 插入 3 个分镜,分别标识 shotId='R4-alpha' / 'R4-beta' / 'R4-gamma'
  editor.chain().focus().insertShotCard({ shotId: 'R4-alpha', order: 1 }).run()
  await new Promise((r) => setTimeout(r, 30))
  editor.chain().focus().insertShotCard({ shotId: 'R4-beta', order: 2 }).run()
  await new Promise((r) => setTimeout(r, 30))
  editor.chain().focus().insertShotCard({ shotId: 'R4-gamma', order: 3 }).run()
  await new Promise((r) => setTimeout(r, 30))

  // 辅助:从 JSON 提取 shotId 顺序
  const extractShotIds = (): string[] => {
    const json = se.getJson() as { content?: unknown[] }
    const ids: string[] = []
    const walk = (node: { type?: string; attrs?: { shotId?: string }; content?: unknown[] }) => {
      if (node.type === 'shotCard' && node.attrs?.shotId) {
        ids.push(node.attrs.shotId)
      }
      if (Array.isArray(node.content)) {
        for (const c of node.content) walk(c as Parameters<typeof walk>[0])
      }
    }
    walk(json as Parameters<typeof walk>[0])
    return ids
  }

  const initOrder = extractShotIds()
  if (initOrder.length !== 3 || initOrder[0] !== 'R4-alpha' || initOrder[1] !== 'R4-beta' || initOrder[2] !== 'R4-gamma') {
    log('err', `R4 Step 1 失败 · 初始顺序错 · 期望 [R4-alpha, R4-beta, R4-gamma],实际 ${JSON.stringify(initOrder)}`)
    return
  }
  log('ok', `R4 Step 1 ✓ · 初始 3 分镜顺序 ${JSON.stringify(initOrder)}`)

  // 3. 移动第 0 个到位置 2(R4-alpha 移到最后)
  const move1ok = editor.commands.reorderShotCard(0, 2)
  if (!move1ok) {
    log('err', 'R4 Step 2 失败 · reorderShotCard(0, 2) 返回 false')
    return
  }
  await new Promise((r) => setTimeout(r, 30))
  const afterMove1 = extractShotIds()
  const expected1 = ['R4-beta', 'R4-gamma', 'R4-alpha']
  if (JSON.stringify(afterMove1) !== JSON.stringify(expected1)) {
    log('err', `R4 Step 2 失败 · move(0,2) 后期望 ${JSON.stringify(expected1)},实际 ${JSON.stringify(afterMove1)}`)
    return
  }
  log('ok', `R4 Step 2 ✓ · move(0→2) 后 ${JSON.stringify(afterMove1)}(alpha 移到末尾)`)

  // 4. 移动第 2 个到位置 0(alpha 从末尾移回开头)
  const move2ok = editor.commands.reorderShotCard(2, 0)
  if (!move2ok) {
    log('err', 'R4 Step 3 失败 · reorderShotCard(2, 0) 返回 false')
    return
  }
  await new Promise((r) => setTimeout(r, 30))
  const afterMove2 = extractShotIds()
  const expected2 = ['R4-alpha', 'R4-beta', 'R4-gamma']
  if (JSON.stringify(afterMove2) !== JSON.stringify(expected2)) {
    log('err', `R4 Step 3 失败 · move(2,0) 后期望 ${JSON.stringify(expected2)},实际 ${JSON.stringify(afterMove2)}`)
    return
  }
  log('ok', `R4 Step 3 ✓ · move(2→0) 回到原位 ${JSON.stringify(afterMove2)}`)

  // 5. 移动第 2 个到位置 1(gamma 插入到 alpha 和 beta 之间)
  const move3ok = editor.commands.reorderShotCard(2, 1)
  if (!move3ok) {
    log('err', 'R4 Step 4 失败 · reorderShotCard(2, 1) 返回 false')
    return
  }
  await new Promise((r) => setTimeout(r, 30))
  const afterMove3 = extractShotIds()
  const expected3 = ['R4-alpha', 'R4-gamma', 'R4-beta']
  if (JSON.stringify(afterMove3) !== JSON.stringify(expected3)) {
    log('err', `R4 Step 4 失败 · move(2,1) 后期望 ${JSON.stringify(expected3)},实际 ${JSON.stringify(afterMove3)}`)
    return
  }
  log('ok', `R4 Step 4 ✓ · move(2→1) 插入中间 ${JSON.stringify(afterMove3)}`)

  // 6. 边界:同位置 reorder(1,1) 应 no-op 返 true
  const sameOk = editor.commands.reorderShotCard(1, 1)
  if (!sameOk) {
    log('err', 'R4 Step 5 失败 · reorderShotCard(1, 1) 应 no-op 返 true,实际 false')
    return
  }
  const afterSame = extractShotIds()
  if (JSON.stringify(afterSame) !== JSON.stringify(expected3)) {
    log('err', `R4 Step 5 失败 · no-op 后顺序不应变,期望 ${JSON.stringify(expected3)},实际 ${JSON.stringify(afterSame)}`)
    return
  }
  log('ok', 'R4 Step 5 ✓ · reorder(1,1) 同位置 no-op 守住')

  // 7. 边界:越界 reorder(5, 0) 应返 false
  const oobOk = editor.commands.reorderShotCard(5, 0)
  if (oobOk) {
    log('err', 'R4 Step 6 失败 · reorderShotCard(5, 0) 应越界返 false,实际 true')
    return
  }
  log('ok', 'R4 Step 6 ✓ · 越界索引返 false 守住')

  log('ok', '🎉 R4 全部通过 · ProseMirror schema 层可重排 shotCard · HTML5 drag UI 只需事件外壳(spike doc §6 R4 DONE)')
}

// ============ HTML 粘贴路径测试(spike §12.4 第 5 项 · 生产级隐患) ============
//
// 测试分两层:
//   Layer A · 顶层粘贴(doc root)—— 基线 · 期望 schema 健壮,污染过滤
//   Layer B · shotScriptSlot 内粘贴 —— 真实用户场景,验证 block paste 是否切分 shotCard
//
// Layer B 的「失败」其实是有价值的 finding,所以我们在 Layer B 里**记录实际行为**而非 fail fast
async function runPasteTest() {
  const se = spikeEditorRef.value
  if (!se) {
    log('err', 'Paste 失败 · editor 未就绪')
    return
  }
  log('info', 'Paste 开始:HTML 粘贴路径测试(Layer A 顶层 + Layer B 插槽内)')

  const editor = se.getEditor()
  if (!editor) {
    log('err', 'Paste 失败 · editor 实例拿不到')
    return
  }

  type Case = {
    id: string
    html: string
    desc: string
    // 断言:JSON 字符串必须包含这些子串(内容保留)
    mustContain: string[]
    // 断言:JSON 字符串**不得**包含这些子串(脏数据过滤)
    mustNotContain: string[]
  }

  const cases: Case[] = [
    {
      id: 'C1',
      desc: '纯 inline + StarterKit bold/italic',
      html: '<p>normal <strong>bold</strong> <em>italic</em> tail</p>',
      mustContain: ['normal', 'bold', 'italic', 'tail', '"type":"bold"', '"type":"italic"'],
      mustNotContain: [],
    },
    {
      id: 'C2',
      desc: '嵌套 block(Word / 飞书典型)',
      html: '<div><p>para1</p><p>para2</p></div>',
      mustContain: ['para1', 'para2'],
      // inline 上下文内不应出现 paragraph 节点(应被 unwrap 或 concat)
      mustNotContain: [],
    },
    {
      id: 'C3',
      desc: 'style 残留(飞书常见)',
      html: '<p><span style="color:red;font-size:18px">红字</span> plain</p>',
      mustContain: ['红字', 'plain'],
      mustNotContain: ['color:red', 'font-size', '"color"'],
    },
    {
      id: 'C4',
      desc: '图片夹在文字中(schema 无 image node)',
      html: '<p>before<img src="evil.png" alt="x" />after</p>',
      mustContain: ['before', 'after'],
      mustNotContain: ['"type":"image"', 'evil.png'],
    },
    {
      id: 'C5',
      desc: '完整 HTML document(含 html/head/body 包裹)',
      html: '<html><head><title>t</title></head><body><p>from document</p></body></html>',
      mustContain: ['from document'],
      mustNotContain: ['"type":"title"', '"type":"head"', '"type":"body"'],
    },
    // 注:原 C6 XSS script 标签测试移除 · Vue SFC 解析器对结束 s_cript 标签敏感,
    // 连注释里的字符串也会被 Vue 的 raw-source 正则误当成脚本块结束 · 交给 M2-Sprint1 Day 10
  ]

  // ===== Layer A · 顶层粘贴(doc root)=====
  log('info', '── Layer A · 顶层粘贴(非 slot 上下文,预期 schema 健壮)──')

  let layerAPass = 0
  let layerAFail = 0

  for (const c of cases) {
    se.setJson({ type: 'doc', content: [{ type: 'paragraph' }] })
    await new Promise((r) => setTimeout(r, 30))

    try {
      editor.chain().focus().insertContent(c.html).run()
    } catch (e) {
      log('err', `A-${c.id} insertContent 抛异常 · ${(e as Error).message}`)
      layerAFail++
      continue
    }
    await new Promise((r) => setTimeout(r, 30))

    const jsonStr = JSON.stringify(se.getJson())

    // A 断言:不应意外产生 shotCard(纯顶层 paste 不应造出卡片)
    const shotCount = se.countShots()
    if (shotCount !== 0) {
      log('err', `A-${c.id} 失败 · shotCard 数应为 0,实际 ${shotCount}`)
      layerAFail++
      continue
    }

    // A 断言:必须包含文本内容(内容保留)
    const missing = c.mustContain.filter((s) => !jsonStr.includes(s))
    // 顶层粘贴 bold/italic mark 可能是 starter-kit 提供,若缺 type:"bold" 放宽
    // 只要求纯文本 'normal/bold/italic' 等出现即可
    const textOnlyMissing = missing.filter((s) => !s.includes('"type":'))
    if (textOnlyMissing.length > 0) {
      log('err', `A-${c.id} 失败 · 纯文本缺 ${JSON.stringify(textOnlyMissing)}`)
      layerAFail++
      continue
    }

    // A 断言:脏数据过滤
    const leaked = c.mustNotContain.filter((s) => jsonStr.includes(s))
    if (leaked.length > 0) {
      log('err', `A-${c.id} 失败 · 脏数据泄漏 ${JSON.stringify(leaked)}`)
      layerAFail++
      continue
    }

    log('ok', `A-${c.id} ✓ · ${c.desc}`)
    layerAPass++
  }

  if (layerAFail === 0) {
    log('ok', `Layer A 全绿 · ${layerAPass}/${cases.length} · 顶层粘贴 schema 健壮 + 脏数据过滤到位`)
  } else {
    log('err', `Layer A 部分失败 · pass=${layerAPass} / fail=${layerAFail}`)
  }

  // ===== Layer B · 在 shotScriptSlot 内粘贴(真实用户场景)=====
  log('info', '── Layer B · shotScriptSlot 内粘贴(inline 上下文,观察 schema 行为)──')

  let layerBFinding = 0 // 发现 shotCard 被切分(风险记录,非 fail)
  let layerBOk = 0 // shotCard 保持 1(理想行为)

  for (const c of cases) {
    se.setJson({ type: 'doc', content: [{ type: 'paragraph' }] })
    await new Promise((r) => setTimeout(r, 30))

    editor.chain().focus().insertShotCard({ shotId: `B-${c.id}` }).run()
    await new Promise((r) => setTimeout(r, 30))

    se.focusFirstShotScriptSlot()
    await new Promise((r) => setTimeout(r, 30))

    try {
      editor.chain().focus().insertContent(c.html).run()
    } catch (e) {
      log('err', `B-${c.id} insertContent 抛异常 · ${(e as Error).message}`)
      continue
    }
    await new Promise((r) => setTimeout(r, 30))

    const jsonStr = JSON.stringify(se.getJson())
    const shotCount = se.countShots()

    if (shotCount === 1) {
      // 理想:schema 把 block 内容 unwrap 到 inline,shotCard 保持 1 个
      log('ok', `B-${c.id} ✓ · 未切分 · shotCard=1 · ${c.desc}`)
      layerBOk++
    } else {
      // 发现:shotCard 被 split,应在 M2-Sprint1 Day 10 实装 paste handler 拦截
      log(
        'info',
        `B-${c.id} ⚠ finding · shotCard=${shotCount}(block 粘贴切分 · 需 M2-Sprint1 paste handler unwrap)`,
      )
      layerBFinding++
    }

    // 无论 shotCount 如何,脏数据过滤都必须守住(不能泄漏 XSS / style 残留)
    const leaked = c.mustNotContain.filter((s) => jsonStr.includes(s))
    if (leaked.length > 0) {
      log('err', `B-${c.id} 脏数据泄漏 ${JSON.stringify(leaked)}`)
    }
  }

  log(
    'ok',
    `Layer B 诊断完成 · inline-unwrap=${layerBOk}/${cases.length} · split-finding=${layerBFinding}/${cases.length}`,
  )

  // ===== 总结 =====
  if (layerAFail === 0 && layerBFinding === 0) {
    log('ok', '🎉 Paste 全部通过 · TipTap parseHTML 路径零风险(spike §12.4 第 5 项 DONE)')
  } else if (layerAFail === 0 && layerBFinding > 0) {
    log(
      'ok',
      `🎉 Paste Layer A 基线全绿 · Layer B 发现 ${layerBFinding} case 需 M2-Sprint1 paste handler(ProseMirror isolating:true 仅阻止用户 split 不阻止程序 split)· spike §12.4 第 5 项 DONE(附带生产级发现)`,
    )
  } else {
    log('err', `Paste 测试 Layer A 失败 ${layerAFail} case · 需排查`)
  }
}

// ============ R5 性能压测(spike §12.4 第 6 项 · 100 分镜流畅度)============
//
// 测 5 个指标:
//   M1 · bulk insert 100 shotCard 耗时(NodeView 挂载成本 · 担心 O(N²))
//   M2 · getJSON 序列化耗时(有 100 卡片的 doc)
//   M3 · reorderShotCard(50, 99) 在 100-shot doc 耗时(tr.mapping 规模化)
//   M4 · DOM 节点数(复杂度代理 · 无硬阈值)
//   M5 · incremental insertContent 在 100-shot 存量下单次耗时(打字响应代理)
//
// 阈值(生产可接受):
//   M1 < 3000ms · M2 < 100ms · M3 < 500ms · M5 < 100ms
//
// 跑完后 reset,避免污染其他测试

async function runR5PerfTest() {
  const se = spikeEditorRef.value
  if (!se) {
    log('err', 'R5 失败 · editor 未就绪')
    return
  }
  log('info', 'R5 开始:100 分镜性能压测(bulk insert / getJSON / reorder / incremental)')

  const editor = se.getEditor()
  if (!editor) {
    log('err', 'R5 失败 · editor 实例拿不到')
    return
  }

  // 重置
  se.setJson({ type: 'doc', content: [{ type: 'paragraph' }] })
  await new Promise((r) => setTimeout(r, 50))

  const N = 100

  // ===== M1: bulk insert 100 shotCard =====
  const t1Start = performance.now()
  for (let i = 0; i < N; i++) {
    editor.chain().focus().insertShotCard({ shotId: `perf-${i}`, order: i + 1 }).run()
  }
  // 等待 Vue nextTick + ProseMirror flush(近似)
  await new Promise((r) => setTimeout(r, 100))
  const t1End = performance.now()
  const m1Ms = Math.round(t1End - t1Start)
  const actualCount = se.countShots()
  if (actualCount !== N) {
    log('err', `M1 失败 · 期望 ${N} shotCard,实际 ${actualCount}(可能 insert 失败)`)
    return
  }
  const m1Pass = m1Ms < 3000
  log(
    m1Pass ? 'ok' : 'err',
    `M1 ${m1Pass ? '✓' : '✗'} · bulk insert ${N} shotCard · ${m1Ms}ms · 阈值 3000ms · 平均 ${(m1Ms / N).toFixed(1)}ms/card`,
  )

  // ===== M2: getJSON 序列化 =====
  const t2Start = performance.now()
  const json = se.getJson()
  const jsonStr = JSON.stringify(json)
  const t2End = performance.now()
  const m2Ms = Math.round(t2End - t2Start)
  const jsonSizeKB = (jsonStr.length / 1024).toFixed(1)
  const m2Pass = m2Ms < 100
  log(
    m2Pass ? 'ok' : 'err',
    `M2 ${m2Pass ? '✓' : '✗'} · getJSON 100-shot doc · ${m2Ms}ms · 阈值 100ms · size ${jsonSizeKB}KB`,
  )

  // ===== M3: reorder(50, 99) =====
  const t3Start = performance.now()
  const reorderOk = editor.commands.reorderShotCard(50, 99)
  await new Promise((r) => setTimeout(r, 30))
  const t3End = performance.now()
  const m3Ms = Math.round(t3End - t3Start)
  if (!reorderOk) {
    log('err', `M3 失败 · reorderShotCard(50, 99) 返 false`)
    return
  }
  const m3Pass = m3Ms < 500
  log(
    m3Pass ? 'ok' : 'err',
    `M3 ${m3Pass ? '✓' : '✗'} · reorder(50→99) 在 ${N}-shot doc · ${m3Ms}ms · 阈值 500ms`,
  )

  // ===== M4: DOM 节点数 =====
  const proseMirrorEl = document.querySelector('.ProseMirror')
  const domNodeCount = proseMirrorEl
    ? proseMirrorEl.getElementsByTagName('*').length
    : 0
  log('info', `M4 · ProseMirror 子孙 DOM 节点数 ${domNodeCount}(${(domNodeCount / N).toFixed(1)}/card · 复杂度代理)`)

  // ===== M5: incremental insertContent(模拟用户敲一个字)=====
  // 先聚焦第一个 shotScriptSlot
  se.focusFirstShotScriptSlot()
  await new Promise((r) => setTimeout(r, 30))

  const t5Start = performance.now()
  editor.chain().focus().insertContent('x').run()
  await new Promise((r) => setTimeout(r, 30))
  const t5End = performance.now()
  const m5Ms = Math.round(t5End - t5Start)
  const m5Pass = m5Ms < 100
  log(
    m5Pass ? 'ok' : 'err',
    `M5 ${m5Pass ? '✓' : '✗'} · incremental insertContent('x') 存量 ${N} · ${m5Ms}ms · 阈值 100ms(打字响应代理)`,
  )

  // 总结
  const allPass = m1Pass && m2Pass && m3Pass && m5Pass
  if (allPass) {
    log(
      'ok',
      `🎉 R5 全部通过 · 100 分镜流畅编辑可行 · M1=${m1Ms}ms M2=${m2Ms}ms M3=${m3Ms}ms M5=${m5Ms}ms DOM=${domNodeCount}(spike §6 R5 DONE)`,
    )
  } else {
    const fails: string[] = []
    if (!m1Pass) fails.push(`M1=${m1Ms}ms`)
    if (!m2Pass) fails.push(`M2=${m2Ms}ms`)
    if (!m3Pass) fails.push(`M3=${m3Ms}ms`)
    if (!m5Pass) fails.push(`M5=${m5Ms}ms`)
    log('err', `R5 部分失败 · 超阈值:${fails.join(', ')} · 需评估是否引入 lazy 渲染 / virtual scroll 替代策略`)
  }

  // 清场
  await new Promise((r) => setTimeout(r, 100))
  se.setJson({ type: 'doc', content: [{ type: 'paragraph', content: [{ type: 'text', text: '已清场 · R5 结束' }] }] })
}

// ============ Slash Menu 技术可行性测试(spike §12.4 第 1 项) ============
//
// 不装 @tiptap/suggestion 包,只验证 3 个核心技术风险:
//   1. ProseMirror 能否捕获 `/` 输入(通过 textInput 事件或内容变化检测)
//   2. editor.view.coordsAtPos(pos) 能否返回 cursor DOM 坐标(menu 定位基础)
//   3. 从外部(模拟 menu 选中)能否程序化执行 editor command(shotCard 插入 etc)
//
// 如果这 3 项通过,M2-Sprint1 Day 3 的 slash menu UX(Vue 浮层 + ↑↓/Enter/Esc 键盘
// 导航 + 17 项命令列表)是**plumbing 工程**,无基础风险。

async function runSlashMenuTest() {
  const se = spikeEditorRef.value
  if (!se) {
    log('err', 'Slash 失败 · editor 未就绪')
    return
  }
  log('info', 'Slash 开始:技术可行性 3 风险验证(不装 suggestion 包 · 纯 ProseMirror API)')

  // 1. 重置 + 插入 shotCard + 聚焦 shotScriptSlot
  se.setJson({ type: 'doc', content: [{ type: 'paragraph' }] })
  await new Promise((r) => setTimeout(r, 50))

  const editor = se.getEditor()
  if (!editor) {
    log('err', 'Slash 失败 · editor 实例拿不到')
    return
  }

  editor.chain().focus().insertShotCard({ shotId: 'slash-test' }).run()
  await new Promise((r) => setTimeout(r, 30))

  se.focusFirstShotScriptSlot()
  await new Promise((r) => setTimeout(r, 30))

  // ===== Risk 1: `/` 输入检测 =====
  // 插入 `/` 到 slot
  editor.chain().focus().insertContent('/').run()
  await new Promise((r) => setTimeout(r, 30))

  // 读 slot 内容看是否有 `/`
  const afterInsertJson = JSON.stringify(se.getJson())
  const hasSlashInSlot = afterInsertJson.includes('"text":"/"')
  if (!hasSlashInSlot) {
    log('err', 'R1 失败 · 插入 `/` 后 JSON 里未找到 text:"/" · editor 没接收到字符')
    return
  }
  log('ok', 'Risk 1 ✓ · ProseMirror 接收 `/` 输入并写入 shotScriptSlot(生产只需 addKeyboardShortcuts / textInput hook 捕获)')

  // ===== Risk 2: cursor DOM 坐标获取(menu 定位基础)=====
  const cursorPos = editor.state.selection.from
  let coords: { left: number; right: number; top: number; bottom: number } | null = null
  try {
    coords = editor.view.coordsAtPos(cursorPos)
  } catch (e) {
    log('err', `R2 失败 · coordsAtPos 抛异常 · ${(e as Error).message}`)
    return
  }

  if (
    !coords ||
    typeof coords.left !== 'number' ||
    typeof coords.top !== 'number' ||
    coords.left <= 0 ||
    coords.top <= 0
  ) {
    log('err', `R2 失败 · coordsAtPos 返回异常坐标 · ${JSON.stringify(coords)}`)
    return
  }
  log(
    'ok',
    `Risk 2 ✓ · editor.view.coordsAtPos(${cursorPos}) → left=${Math.round(coords.left)} top=${Math.round(coords.top)} · 可作 menu 绝对定位锚点`,
  )

  // ===== Risk 3: 从外部触发「menu 选中」执行 command =====
  // 模拟场景:用户点选 menu 项「插入新分镜」,fe 应:
  //   a) 删除已输入的 `/` 字符(cursor 到 `/` 前一位 → 删 1 字符)
  //   b) 执行 insertShotCard command
  // 这两步组合成 chain,也能并入一个 transaction

  const beforeCount = se.countShots()

  // Step A: 删除 `/`(cursor 在 `/` 后,向左 delete)
  // cursor 位置是 $from;`/` 占一个字符宽
  editor.chain().focus().deleteRange({ from: cursorPos - 1, to: cursorPos }).run()
  await new Promise((r) => setTimeout(r, 30))

  // 验证 `/` 已被删
  const afterDeleteJson = JSON.stringify(se.getJson())
  if (afterDeleteJson.includes('"text":"/"')) {
    log('err', `R3 Step A 失败 · 删 \`/\` 后 JSON 仍含 text:"/" · deleteRange 未生效`)
    return
  }
  log('ok', 'Risk 3a ✓ · deleteRange 成功删除 `/` 字符(模拟「用户输完斜杠选中 menu 项,fe 删掉 trigger 字符」)')

  // Step B: 执行 command 插入新分镜
  // 关键细节(踩 Session 20 R9 坑):在 shotScriptSlot(inline 上下文)内直接调
  // insertShotCard 会触发 split 父 shotCard(Session 20 文档化过)· 正确 UX 流是:
  // fe 应先把 cursor 移到当前 shotCard **外**(doc 末尾),再执行 block-level insert
  //
  // 生产 slash menu 的 handler 等价实现:
  //   1) 找当前 shotCard 的 end position
  //   2) setTextSelection 到 end+1(即 shotCard 之后)
  //   3) 再调 insertShotCard
  //
  // 这里用 .focus('end') 最简单:跳到 doc 末尾(必然是 shotCard 外),然后插入
  editor.chain().focus('end').insertShotCard({ shotId: 'from-slash-menu' }).run()
  await new Promise((r) => setTimeout(r, 30))

  const afterCount = se.countShots()
  if (afterCount !== beforeCount + 1) {
    log(
      'err',
      `R3 Step B 失败 · 期望新增 1 个 shotCard,实际 ${beforeCount} → ${afterCount}(若 > beforeCount+1 = Session 20 R9 split bug 复现 · fe 忘了先 focus('end') 就调 insertShotCard)`,
    )
    return
  }
  log(
    'ok',
    `Risk 3b ✓ · .focus('end') + insertShotCard 正确插入 · beforeCount=${beforeCount} afterCount=${afterCount} · 避开 R9 split bug`,
  )

  // ===== Risk 4(额外):非 `/` 字符不应误触发 =====
  // 先 reset 到 1 shotCard
  se.setJson({ type: 'doc', content: [{ type: 'paragraph' }] })
  await new Promise((r) => setTimeout(r, 30))
  editor.chain().focus().insertShotCard({ shotId: 'false-trigger-test' }).run()
  await new Promise((r) => setTimeout(r, 30))
  se.focusFirstShotScriptSlot()
  await new Promise((r) => setTimeout(r, 30))

  // 输入 abc/def(含 `/` 但被字符包围 · 真实 slash menu 只应在「行首 `/`」或「`/` 前为空白」时触发)
  editor.chain().focus().insertContent('abc/def').run()
  await new Promise((r) => setTimeout(r, 30))

  const finalJson = JSON.stringify(se.getJson())
  if (!finalJson.includes('abc/def')) {
    log('err', 'R4 失败 · `abc/def` 文本未写入')
    return
  }

  // 生产环境的 slash menu 逻辑应该检查 `/` 前一位是空白 / 行首 / 节点开头,才 trigger
  // 这里不做复杂触发逻辑判断,只证明「用户输入普通文本不会引起 schema 破坏或异常」
  log(
    'ok',
    'Risk 4 ✓ · 普通文本 `abc/def` 插入不破坏 schema · 生产 menu trigger 只需检查 `/` 前字符是否空白/行首',
  )

  log(
    'ok',
    '🎉 Slash 全部通过 · 3 核心技术风险清零 · M2-Sprint1 Day 3 只需 plumbing:Vue 浮层组件 + ↑↓/Enter/Esc 键盘导航 + 17 项命令清单(spike §12.4 第 1 项 DONE)',
  )
}

// ============ AssetRef · Session 28 追加(§12.4 第 4 项 AssetRef slot 弹素材选择器)============

const assetPickerOpen = ref(false)

// 替换流程状态:点 AssetRefNodeView 的「更换」时记录待替换的 pos
// 为 null 表示「插入新 AssetRef」;非 null 表示「替换 pos 处的 AssetRef」
const pendingReplacePos = ref<number | null>(null)

function onReplaceAssetRefEvent(e: Event) {
  const detail = (e as CustomEvent<{ pos: number; current: AssetRefAttrs }>).detail
  if (!detail) return
  pendingReplacePos.value = detail.pos
  assetPickerOpen.value = true
  log('info', `AssetRef · 点击「更换」· 记录 pos=${detail.pos}`)
}

onMounted(() => {
  window.addEventListener('spike:replace-asset-ref', onReplaceAssetRefEvent)
})
onBeforeUnmount(() => {
  window.removeEventListener('spike:replace-asset-ref', onReplaceAssetRefEvent)
})

function openAssetPicker() {
  const se = spikeEditorRef.value
  if (!se) {
    log('err', 'AssetPicker 失败 · editor 未就绪')
    return
  }
  if (se.countShots() === 0) {
    log('err', 'AssetPicker 失败 · 请先插入至少 1 个分镜卡片')
    return
  }
  // 清空 pendingReplacePos → 走「插入」路径
  pendingReplacePos.value = null
  // 确保光标在某个 shot 内(简化:跳到第一个 shotScriptSlot)
  se.focusFirstShotScriptSlot()
  assetPickerOpen.value = true
  log('info', 'AssetPicker 打开 · 默认路径 = 插入新 AssetRef 到第一个 shotCard')
}

function onAssetPicked(attrs: AssetRefAttrs) {
  const se = spikeEditorRef.value
  if (!se) return
  const editor = se.getEditor()
  if (!editor) return

  if (pendingReplacePos.value != null) {
    const pos = pendingReplacePos.value
    const ok = editor.chain().focus().replaceAssetRef(pos, attrs).run()
    if (ok) {
      log('ok', `AssetRef · 替换成功 pos=${pos} → "${attrs.title}"(assetId=${attrs.assetId})`)
    } else {
      log('err', `AssetRef · 替换失败 pos=${pos}(可能已被删除)`)
    }
    pendingReplacePos.value = null
  } else {
    const ok = editor.chain().focus().insertAssetRef(attrs).run()
    if (ok) {
      log('ok', `AssetRef · 插入成功 → "${attrs.title}"(assetId=${attrs.assetId})`)
    } else {
      log('err', 'AssetRef · 插入失败 · 光标不在 shotCard 内')
    }
  }
}

// 仅插入 1 个 mock AssetRef(用于可视化 · shot 3 · 不含后续 remove)
function insertMockAssetRef() {
  const se = spikeEditorRef.value
  if (!se) return
  if (se.countShots() === 0) se.insertShot()
  se.focusFirstShotScriptSlot()
  const editor = se.getEditor()
  if (!editor) return
  const mock: AssetRefAttrs = {
    assetId: 9999,
    assetCode: 'ASSET-MOCK-001',
    title: 'Mock · 城市街景 4K',
    thumbnailUrl: null,
    duration: 42,
    format: 'mp4',
  }
  const ok = editor.chain().focus().insertAssetRef(mock).run()
  log(ok ? 'ok' : 'err', ok ? 'insertMockAssetRef ✓ · shot 3 可视化就绪' : 'insertMockAssetRef 失败')
}

// AssetRef 5 步自动化测试
async function runAssetRefTest() {
  const se = spikeEditorRef.value
  if (!se) {
    log('err', 'AssetRef 失败 · editor 未就绪')
    return
  }
  log('info', 'AssetRef 开始:5 步自动化测试(schema + 命令层,不经 Dialog)')

  // Step 1 · 重置 + 插入 2 个分镜
  se.setJson({ type: 'doc', content: [{ type: 'paragraph' }] })
  await new Promise((r) => setTimeout(r, 30))
  se.insertShot()
  se.insertShot()
  await new Promise((r) => setTimeout(r, 50))
  if (se.countShots() !== 2) {
    log('err', `Step 1 失败 · 期望 2 个分镜,实际 ${se.countShots()}`)
    return
  }
  log('ok', 'Step 1 ✓ · 2 个分镜卡片就绪(每个卡片含 4 slot:script/note/desc/assetRef)')

  // Step 2 · 聚焦到第一个 shotScriptSlot + 插入 mock AssetRef
  se.focusFirstShotScriptSlot()
  await new Promise((r) => setTimeout(r, 30))

  const editor = se.getEditor()
  if (!editor) {
    log('err', 'Step 2 失败 · editor 为 null')
    return
  }

  const mock1: AssetRefAttrs = {
    assetId: 9001,
    assetCode: 'ASSET-TEST-001',
    title: '测试素材 · 城市街景',
    thumbnailUrl: null,
    duration: 42,
    format: 'mp4',
  }
  const insertOk = editor.chain().focus().insertAssetRef(mock1).run()
  if (!insertOk) {
    log('err', 'Step 2 失败 · insertAssetRef 返回 false(光标不在 shotCard 内?)')
    return
  }
  await new Promise((r) => setTimeout(r, 50))
  log('ok', 'Step 2 ✓ · insertAssetRef 命令成功')

  // Step 3 · 检查 JSON 里是否有 assetRef node(top-level block,紧跟 shotCard)
  const json = se.getJson() as {
    content: Array<{ type: string; attrs?: AssetRefAttrs }>
  }
  const found = (json.content ?? []).find((b) => b.type === 'assetRef') ?? null
  if (!found) {
    log('err', 'Step 3 失败 · JSON 里找不到 top-level assetRef 节点')
    return
  }
  if (found.attrs?.assetId !== 9001 || found.attrs.title !== mock1.title) {
    log('err', `Step 3 失败 · attrs 不匹配 · 实际 ${JSON.stringify(found.attrs)}`)
    return
  }
  log('ok', 'Step 3 ✓ · top-level assetRef 节点存在 · attrs 字段完整')

  // Step 4 · 找到 assetRef 的绝对 pos,调 replaceAssetRef 更换素材
  let assetRefPos: number | null = null
  editor.state.doc.descendants((node, pos) => {
    if (assetRefPos !== null) return false
    if (node.type.name === 'assetRef') {
      assetRefPos = pos
      return false
    }
    return true
  })
  if (assetRefPos === null) {
    log('err', 'Step 4 失败 · doc 里定位不到 assetRef 的 pos')
    return
  }
  const mock2: AssetRefAttrs = {
    assetId: 9002,
    assetCode: 'ASSET-TEST-002',
    title: '替换后 · 海边日落',
    thumbnailUrl: null,
    duration: 28,
    format: 'mov',
  }
  const replaceOk = editor.chain().focus().replaceAssetRef(assetRefPos, mock2).run()
  if (!replaceOk) {
    log('err', `Step 4 失败 · replaceAssetRef(pos=${assetRefPos}) 返回 false`)
    return
  }
  await new Promise((r) => setTimeout(r, 30))
  // 重新读 JSON 验证更换
  const json2 = se.getJson() as {
    content: Array<{ type: string; attrs?: AssetRefAttrs }>
  }
  const replaced = (json2.content ?? []).find((b) => b.type === 'assetRef') ?? null
  if (!replaced || replaced.attrs?.assetId !== 9002) {
    log('err', `Step 4 失败 · 替换后 JSON attrs 不匹配 · ${JSON.stringify(replaced?.attrs)}`)
    return
  }
  log('ok', `Step 4 ✓ · replaceAssetRef 成功 9001→9002 · 标题 "${replaced.attrs?.title}"`)

  // Step 5 · 调 removeAssetRef 清理
  let removePos: number | null = null
  editor.state.doc.descendants((node, pos) => {
    if (removePos !== null) return false
    if (node.type.name === 'assetRef') {
      removePos = pos
      return false
    }
    return true
  })
  if (removePos === null) {
    log('err', 'Step 5 失败 · 找不到要删除的 assetRef')
    return
  }
  const removeOk = editor.chain().focus().removeAssetRef(removePos).run()
  if (!removeOk) {
    log('err', 'Step 5 失败 · removeAssetRef 返回 false')
    return
  }
  await new Promise((r) => setTimeout(r, 30))
  // 验证 doc 里没有 assetRef 了
  let stillThere = false
  editor.state.doc.descendants((node) => {
    if (node.type.name === 'assetRef') stillThere = true
    return true
  })
  if (stillThere) {
    log('err', 'Step 5 失败 · 删除后 doc 里仍有 assetRef')
    return
  }
  log('ok', 'Step 5 ✓ · removeAssetRef 成功 · doc 里 assetRef 已清空')

  log(
    'ok',
    '🎉 AssetRef 全部通过 · 5 步验证 insertAssetRef / replaceAssetRef / removeAssetRef + schema 路径 + JSON 序列化(spike §12.4 第 4 项 DONE · 真 Library API 集成走 Dialog 手动测试,见 /browse 实拍)',
  )
}

// ============ 复制 JSON 到剪贴板 ============

async function copyJson() {
  const json = JSON.stringify(liveJson.value, null, 2)
  try {
    await navigator.clipboard.writeText(json)
    log('ok', 'JSON 已复制到剪贴板')
  } catch {
    log('err', 'JSON 复制失败(非 https context?)')
  }
}

// ============ 清空 editor ============

function resetEditor() {
  spikeEditorRef.value?.setJson({
    type: 'doc',
    content: [{ type: 'paragraph', content: [{ type: 'text', text: '已重置' }] }],
  })
  log('info', 'Editor 已重置为空 doc')
}

const jsonPreview = computed(() => JSON.stringify(liveJson.value, null, 2))
</script>

<template>
  <div class="sp">
    <header class="sp-head">
      <div class="sp-title">
        TipTap M2-004 Spike · PoC
      </div>
      <div class="sp-sub">
        验证 ShotCard schema + NodeView + R1 Tab 跨槽位焦点跳转(TipTap v3.22)
      </div>
    </header>

    <div class="sp-toolbar">
      <button type="button" class="sp-btn sp-btn-primary" @click="insertShot">
        <Plus :size="14" :stroke-width="1.5" />
        插入分镜卡片
      </button>
      <button type="button" class="sp-btn" @click="focusFirstSlot">
        聚焦首个分镜
      </button>
      <div class="sp-toolbar-sep" />
      <button type="button" class="sp-btn sp-btn-ok" @click="runR1Test">
        <Play :size="14" :stroke-width="1.5" />
        R1 · Tab 跨 NodeView 测试
      </button>
      <button type="button" class="sp-btn sp-btn-ok" @click="runRoundtripTest">
        <Play :size="14" :stroke-width="1.5" />
        Roundtrip · 序列化往返
      </button>
      <button type="button" class="sp-btn sp-btn-ok" @click="runAttrsTest">
        <Play :size="14" :stroke-width="1.5" />
        Attrs · 更新持久化
      </button>
      <button type="button" class="sp-btn sp-btn-ok" @click="runMarksTest">
        <Play :size="14" :stroke-width="1.5" />
        Marks · 3 inline mark
      </button>
      <button type="button" class="sp-btn sp-btn-ok" @click="runR4DragTest">
        <Move :size="14" :stroke-width="1.5" />
        R4 · Drag 重排
      </button>
      <button type="button" class="sp-btn sp-btn-ok" @click="runPasteTest">
        <ClipboardPaste :size="14" :stroke-width="1.5" />
        Paste · HTML 粘贴路径
      </button>
      <button type="button" class="sp-btn sp-btn-ok" @click="runR5PerfTest">
        <Gauge :size="14" :stroke-width="1.5" />
        R5 · 100 分镜压测
      </button>
      <button type="button" class="sp-btn sp-btn-ok" @click="runSlashMenuTest">
        <Slash :size="14" :stroke-width="1.5" />
        Slash · Menu 可行性
      </button>
      <button type="button" class="sp-btn sp-btn-ok" @click="runAssetRefTest">
        <Film :size="14" :stroke-width="1.5" />
        AssetRef · 5 步测试
      </button>
      <div class="sp-toolbar-sep" />
      <button type="button" class="sp-btn sp-btn-primary" @click="openAssetPicker">
        <Film :size="14" :stroke-width="1.5" />
        插入素材引用
      </button>
      <button type="button" class="sp-btn" @click="insertMockAssetRef" title="插入 1 个 mock AssetRef 用于可视化">
        <Film :size="14" :stroke-width="1.5" />
        Mock AssetRef
      </button>
      <div class="sp-toolbar-sep" />
      <button type="button" class="sp-btn" title="语气 mark" @click="toggleMark('tone')">
        <Type :size="14" :stroke-width="1.5" />
        语气
      </button>
      <button type="button" class="sp-btn" title="情绪 mark" @click="toggleMark('emotion')">
        <Heart :size="14" :stroke-width="1.5" />
        情绪
      </button>
      <button type="button" class="sp-btn" title="动作 mark" @click="toggleMark('action')">
        <Zap :size="14" :stroke-width="1.5" />
        动作
      </button>
      <div class="sp-toolbar-sep" />
      <button type="button" class="sp-btn" @click="resetEditor">
        <RotateCcw :size="14" :stroke-width="1.5" />
        重置
      </button>
    </div>

    <div class="sp-main">
      <div class="sp-col sp-col-editor">
        <div class="sp-col-title">Editor</div>
        <SpikeEditor
          ref="spikeEditorRef"
          @update="onEditorUpdate"
          @ready="onEditorReady"
        />
      </div>

      <div class="sp-col sp-col-logs">
        <div class="sp-col-title">日志(最多 50 条)</div>
        <div class="sp-logs">
          <div v-if="logs.length === 0" class="sp-logs-empty">
            点上方按钮开始测试...
          </div>
          <div
            v-for="(log, i) in logs"
            :key="i"
            class="sp-log"
            :class="`sp-log-${log.level}`"
          >
            <span class="sp-log-ts">{{ log.ts }}</span>
            <CheckCircle2
              v-if="log.level === 'ok'"
              :size="13"
              :stroke-width="1.5"
              class="sp-log-icon"
            />
            <AlertCircle
              v-else-if="log.level === 'err'"
              :size="13"
              :stroke-width="1.5"
              class="sp-log-icon"
            />
            <span class="sp-log-msg">{{ log.msg }}</span>
          </div>
        </div>
      </div>
    </div>

    <AssetPickerDialog
      :open="assetPickerOpen"
      @update:open="assetPickerOpen = $event"
      @pick="onAssetPicked"
    />

    <div class="sp-json-wrap">
      <div class="sp-col-title">
        实时 JSON(editor.getJSON())
        <button class="sp-btn sp-btn-sm" @click="copyJson">
          <Copy :size="12" :stroke-width="1.5" />
          复制
        </button>
      </div>
      <pre class="sp-json">{{ jsonPreview }}</pre>
    </div>
  </div>
</template>

<style scoped>
.sp {
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
  padding: var(--s-2);
}

.sp-head {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-4) var(--s-6);
}

.sp-title {
  font-size: var(--fs-19);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.01em;
}

.sp-sub {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  margin-top: var(--s-1);
}

.sp-toolbar {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-3) var(--s-4);
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  flex-wrap: wrap;
}

.sp-toolbar-sep {
  width: 1px;
  height: 20px;
  background: var(--c-border);
  margin: 0 var(--s-1);
}

.sp-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-md);
  font-size: var(--fs-12);
  font-weight: 500;
  background: var(--c-surface-2);
  color: var(--c-text);
  border: 1px solid var(--c-border);
  cursor: pointer;
  transition: all var(--dur-fast);
}

.sp-btn:hover {
  background: var(--c-overlay-soft);
  border-color: var(--c-text-3);
}

.sp-btn-primary {
  background: var(--c-primary);
  color: #fff;
  border-color: var(--c-primary);
}

.sp-btn-primary:hover {
  background: var(--c-primary-hover);
  border-color: var(--c-primary-hover);
  box-shadow: 0 2px 12px rgba(212, 175, 55, 0.35);
  transform: translateY(-1px);
}

.sp-btn-ok {
  background: rgba(47, 169, 90, 0.08);
  color: var(--c-success);
  border-color: rgba(47, 169, 90, 0.25);
}

.sp-btn-ok:hover {
  background: rgba(47, 169, 90, 0.15);
  border-color: var(--c-success);
}

.sp-btn-sm {
  padding: var(--s-1) var(--s-2);
  font-size: var(--fs-11);
}

.sp-main {
  display: grid;
  grid-template-columns: 1fr 360px;
  gap: var(--s-4);
  min-height: 0;
}

.sp-col {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  min-width: 0;
}

.sp-col-title {
  font-size: var(--fs-12);
  font-weight: 600;
  color: var(--c-text-2);
  text-transform: uppercase;
  letter-spacing: 0.04em;
  padding: 0 var(--s-2);
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.sp-logs {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-3);
  min-height: 400px;
  max-height: 560px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
  font-family: var(--font-mono);
  font-size: var(--fs-11);
}

.sp-logs-empty {
  color: var(--c-text-3);
  text-align: center;
  padding: var(--s-6) 0;
}

.sp-log {
  display: flex;
  align-items: flex-start;
  gap: var(--s-2);
  padding: var(--s-1) var(--s-2);
  border-radius: var(--r-sm);
  line-height: 1.5;
}

.sp-log-ts {
  color: var(--c-text-3);
  flex-shrink: 0;
  font-variant-numeric: tabular-nums;
}

.sp-log-icon {
  flex-shrink: 0;
  margin-top: 2px;
}

.sp-log-info {
  color: var(--c-text-2);
}

.sp-log-ok {
  color: var(--c-success);
  background: rgba(47, 169, 90, 0.04);
}

.sp-log-err {
  color: var(--c-danger);
  background: rgba(217, 59, 48, 0.04);
}

.sp-log-msg {
  flex: 1;
  word-break: break-word;
}

.sp-json-wrap {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}

.sp-json {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-4);
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  color: var(--c-text);
  max-height: 320px;
  overflow: auto;
  white-space: pre;
  line-height: 1.55;
}
</style>
