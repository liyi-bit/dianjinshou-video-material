# 表单控件 Tier 2 · 顶级版(前端必读)

> 本文件是 `DESIGN.md` 的 **Tier 2 升级**:规定**输入框 / 下拉 / 菜单 / 弹出层**等交互控件的完整实现,目标对齐 Linear / Arc / Raycast / Vercel / Stripe / Apple macOS 应用的质感。
>
> 必须复习 `DESIGN.md` 的 token 系统后再读本文件。

---

## 核心原则

1. **禁止原生 `<select>`**。原生 select 在 Windows 上由操作系统 chrome 渲染,CSS 无法定制箭头 / 下拉列表 / 选中态,永远是 90 年代风。**必须用 Reka UI 的 Listbox 替换**。
2. **禁止原生 `<option>` 分组 `<optgroup>`**,同上。
3. **浮层必须用 Floating UI**(`@floating-ui/vue`)定位,避免被父元素 `overflow: hidden` 裁剪,自动处理翻转 / 滚动跟随 / 屏幕边缘。
4. **所有控件必须有完整的键盘导航**:Tab / Shift+Tab 聚焦、↑↓ 在下拉项移动、Enter 确认、Esc 关闭、首字母跳转(listbox)、typeahead(combobox)。
5. **微动效**:hover / focus / open / close 四态都有 150-200ms 过渡,不允许"啪"地跳变。
6. **可访问性**:`aria-expanded` / `aria-selected` / `aria-haspopup` / `role="listbox"` 等属性必须齐全(Reka UI 默认就有)。

---

## 依赖安装(前端首先做这个)

```bash
cd reels-studio-web
npm install reka-ui @floating-ui/vue @vueuse/core
```

三个库的作用:

| 库 | 大小(gzip) | 作用 |
|---|---|---|
| **reka-ui** | ~30 KB(tree-shakable) | Radix 规格 headless primitives:Listbox / Combobox / DropdownMenu / Dialog / Popover / Tooltip / Tabs / Switch / Checkbox / RadioGroup / Toggle 等,**完全无样式**,你自己套 Apple token |
| **@floating-ui/vue** | ~10 KB | 浮层锚定定位(flip / shift / offset / arrow),Reka UI 内部已用,但独立安装方便自定义场景(LibrarySwitcher 的工作区面板等) |
| **@vueuse/core** | tree-shakable | `useClickOutside` / `useFocusWithin` / `useMagicKeys` / `useElementBounding` 等 90+ 个交互 hook |

装完后 `package.json` 应该多三行,**不要装别的 UI 库**(禁止 Element Plus / NaiveUI / PrimeVue / Arco)。

---

## tokens.css 追加片段

在 `src/assets/tokens.css` 的 `:root` 末尾追加(如果没有):

```css
  /* ---------- 表单控件专用 token ---------- */
  --h-input-sm: 32px;
  --h-input-md: 40px;  /* 默认 */
  --h-input-lg: 44px;  /* 登录 / hero 场景 */

  /* 输入框内部微高光(苹果的物理凹陷感) */
  --sh-inset:        inset 0 1px 0 rgba(255,255,255,0.6), 0 1px 2px rgba(0,0,0,0.03);
  --sh-inset-hover:  inset 0 1px 0 rgba(255,255,255,0.6), 0 1px 3px rgba(0,0,0,0.05);

  /* 错误态焦点光晕(和主色光晕对称) */
  --sh-danger-focus: 0 0 0 3px rgba(217,59,48,0.18);

  /* 菜单 / dropdown 浮层(比 --sh-4 更轻,带内阴影增强质感) */
  --sh-menu: 0 4px 24px rgba(0,0,0,0.08), 0 0 0 1px rgba(0,0,0,0.04);

  /* 半透明叠色(hover / overlay) */
  --c-overlay-soft:   rgba(0,0,0,0.04);
  --c-overlay-medium: rgba(0,0,0,0.08);
  --c-overlay-strong: rgba(0,0,0,0.45);

  /* kbd 键盘提示胶囊 */
  --c-kbd-bg:     rgba(0,0,0,0.06);
  --c-kbd-border: rgba(0,0,0,0.08);
```

---

## 一、AppInput.vue —— 顶级输入框

### 能力清单(和 Linear 对齐)

- [x] size: `sm | md | lg`
- [x] leading icon slot(左侧 16px lucide 图标,色 `text-3`)
- [x] trailing slot(右侧,可放 clear button / kbd hint / 计数 / loading spinner)
- [x] clear button(有内容 + hover 时淡入,点击清空 + 重新聚焦)
- [x] kbd hint(搜索框显示 ⌘K / Esc 等)
- [x] inset 微高光(`--sh-inset`)
- [x] 焦点态 border-primary + sh-focus 光晕
- [x] 错误态 border-danger + sh-danger-focus 光晕 + 错误文本淡入
- [x] 禁用态 bg-surface-alt + text-3
- [x] loading 态(trailing spinner)
- [x] 自动 id 生成 + `<label for>` 配对(可访问性)
- [x] 支持 v-model(`modelValue` / `update:modelValue`)

### 完整实现(可直接粘贴到 `src/components/primitives/AppInput.vue`)

```vue
<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { X as IconClear } from 'lucide-vue-next'

interface Props {
  modelValue?: string | number
  type?: 'text' | 'email' | 'password' | 'number' | 'search' | 'tel' | 'url'
  size?: 'sm' | 'md' | 'lg'
  placeholder?: string
  label?: string
  hint?: string
  error?: string
  disabled?: boolean
  readonly?: boolean
  clearable?: boolean
  loading?: boolean
  autocomplete?: string
  kbd?: string               // 例如 '⌘K' 或 'Esc'
  required?: boolean
  maxlength?: number
  autofocus?: boolean
}

const props = withDefaults(defineProps<Props>(), {
  type: 'text',
  size: 'md',
  clearable: false,
})

const emit = defineEmits<{
  'update:modelValue': [value: string | number]
  'enter': [value: string | number]
  'focus': []
  'blur': []
  'clear': []
}>()

const inputRef = ref<HTMLInputElement>()
const id = useId()

const hasValue = computed(() => props.modelValue !== '' && props.modelValue != null)
const showClear = computed(() => props.clearable && hasValue.value && !props.disabled && !props.readonly)

function onInput(e: Event) {
  const el = e.target as HTMLInputElement
  emit('update:modelValue', props.type === 'number' ? Number(el.value) : el.value)
}

function onEnter() {
  emit('enter', props.modelValue ?? '')
}

function clear() {
  emit('update:modelValue', '')
  emit('clear')
  inputRef.value?.focus()
}

function focus() {
  inputRef.value?.focus()
}

defineExpose({ focus, inputRef })
</script>

<template>
  <div class="field" :class="{ 'field--error': error, 'field--disabled': disabled }">
    <label v-if="label" :for="id" class="field-label">
      {{ label }}
      <span v-if="required" class="field-req">*</span>
    </label>

    <div class="input-shell" :class="`input-shell--${size}`">
      <!-- leading icon -->
      <span v-if="$slots.leading" class="input-leading">
        <slot name="leading" />
      </span>

      <input
        :id="id"
        ref="inputRef"
        :type="type"
        :value="modelValue"
        :placeholder="placeholder"
        :disabled="disabled"
        :readonly="readonly"
        :autocomplete="autocomplete"
        :maxlength="maxlength"
        :autofocus="autofocus"
        class="input-el"
        @input="onInput"
        @keydown.enter="onEnter"
        @focus="emit('focus')"
        @blur="emit('blur')"
      />

      <!-- trailing area -->
      <span class="input-trailing">
        <!-- loading spinner -->
        <span v-if="loading" class="input-spinner" aria-hidden="true"></span>

        <!-- clear button -->
        <button
          v-else-if="showClear"
          type="button"
          class="input-clear"
          tabindex="-1"
          aria-label="清空"
          @click="clear"
        >
          <IconClear :size="14" :stroke-width="1.75" />
        </button>

        <!-- kbd hint -->
        <kbd v-if="kbd && !hasValue" class="input-kbd">{{ kbd }}</kbd>

        <!-- user custom trailing -->
        <slot name="trailing" />
      </span>
    </div>

    <!-- hint / error message -->
    <Transition name="field-msg">
      <p v-if="error" class="field-error">{{ error }}</p>
      <p v-else-if="hint" class="field-hint">{{ hint }}</p>
    </Transition>
  </div>
</template>

<style scoped>
.field {
  display: grid;
  gap: var(--s-2);
}

.field-label {
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text-2);
  user-select: none;
}
.field-req {
  color: var(--c-danger);
  margin-left: 2px;
}

.input-shell {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: 0 var(--s-4);
  background: var(--c-surface);
  border: 1px solid var(--c-border-2);
  border-radius: var(--r-md);
  box-shadow: var(--sh-inset);
  transition: border-color var(--dur-default) var(--ease-default),
              box-shadow var(--dur-default) var(--ease-default),
              background var(--dur-default) var(--ease-default);
}

.input-shell--sm { height: var(--h-input-sm); }
.input-shell--md { height: var(--h-input-md); }
.input-shell--lg { height: var(--h-input-lg); padding: 0 var(--s-5); }

.input-shell:hover:not(.field--disabled *) {
  border-color: var(--c-text-3);
  box-shadow: var(--sh-inset-hover);
}

.input-shell:focus-within {
  border-color: var(--c-primary);
  box-shadow: var(--sh-inset), var(--sh-focus);
  background: var(--c-surface);
}

.field--error .input-shell {
  border-color: var(--c-danger);
}
.field--error .input-shell:focus-within {
  box-shadow: var(--sh-inset), var(--sh-danger-focus);
}

.field--disabled .input-shell {
  background: var(--c-surface-alt);
  cursor: not-allowed;
  box-shadow: none;
}
.field--disabled .input-el {
  color: var(--c-text-3);
  cursor: not-allowed;
}

.input-leading {
  display: flex;
  align-items: center;
  color: var(--c-text-3);
  flex-shrink: 0;
}

.input-el {
  flex: 1;
  min-width: 0;
  height: 100%;
  background: transparent;
  border: none;
  outline: none;
  color: var(--c-text);
  font-size: var(--fs-14);
  font-family: inherit;
  padding: 0;
}
.input-shell--lg .input-el { font-size: var(--fs-15); }

.input-el::placeholder { color: var(--c-text-3); }
.input-el::-webkit-search-cancel-button { display: none; }

.input-trailing {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  flex-shrink: 0;
}

.input-clear {
  width: 18px;
  height: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: var(--c-overlay-soft);
  color: var(--c-text-2);
  cursor: pointer;
  transition: all var(--dur-fast) var(--ease-default);
  opacity: 0;
  animation: clear-in var(--dur-default) var(--ease-default) forwards;
}
.input-shell:hover .input-clear,
.input-shell:focus-within .input-clear {
  opacity: 1;
}
.input-clear:hover {
  background: var(--c-overlay-medium);
  color: var(--c-text);
}

@keyframes clear-in {
  from { opacity: 0; transform: scale(0.8); }
  to   { opacity: 1; transform: scale(1); }
}

.input-spinner {
  width: 14px; height: 14px;
  border: 2px solid var(--c-border-2);
  border-top-color: var(--c-primary);
  border-radius: 50%;
  animation: spin 0.6s linear infinite;
}
@keyframes spin { to { transform: rotate(360deg); } }

.input-kbd {
  display: inline-flex;
  align-items: center;
  padding: 1px 6px;
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  color: var(--c-text-3);
  background: var(--c-kbd-bg);
  border: 1px solid var(--c-kbd-border);
  border-radius: var(--r-sm);
  line-height: 1.4;
  user-select: none;
}

.field-hint {
  font-size: var(--fs-12);
  color: var(--c-text-3);
}
.field-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
  display: flex;
  align-items: center;
  gap: var(--s-1);
}

/* error/hint animation */
.field-msg-enter-active,
.field-msg-leave-active {
  transition: all var(--dur-default) var(--ease-default);
}
.field-msg-enter-from,
.field-msg-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}
</style>
```

### 用法示例

```vue
<AppInput
  v-model="email"
  type="email"
  size="lg"
  label="邮箱"
  placeholder="you@company.com"
  autocomplete="email"
  :error="errors.email"
  clearable
  required
>
  <template #leading>
    <IconMail :size="16" :stroke-width="1.5" />
  </template>
</AppInput>

<AppInput
  v-model="searchQuery"
  type="search"
  placeholder="搜索素材 / 脚本 / 成片..."
  kbd="⌘K"
  clearable
>
  <template #leading>
    <IconSearch :size="16" :stroke-width="1.5" />
  </template>
</AppInput>

<AppInput
  v-model="password"
  type="password"
  label="密码"
  :error="errors.password"
  required
>
  <template #leading>
    <IconLock :size="16" :stroke-width="1.5" />
  </template>
</AppInput>
```

**从此 LoginPage 的输入框就长得像 Linear 的了**。

---

## 二、AppSelect.vue —— 顶级下拉(Listbox)

### 能力清单

- [x] 完全**替换原生 `<select>`**,自由样式
- [x] 用 Reka UI 的 Listbox(Combobox 的简化版)
- [x] 浮层用 Floating UI 定位(自动 flip + shift,不被父 overflow 裁剪)
- [x] 进入动画:opacity + scale + translateY
- [x] 键盘导航:↑↓ / Enter / Esc / 首字母跳转 / Space
- [x] group heading 支持
- [x] 禁用项
- [x] 选中项右侧 ✓ 图标
- [x] max-height + 内部 smooth scroll
- [x] 空状态文案
- [x] 多种 size

### 完整实现(`src/components/primitives/AppSelect.vue`)

```vue
<script setup lang="ts" generic="T extends string | number">
import { computed } from 'vue'
import {
  SelectRoot,
  SelectTrigger,
  SelectPortal,
  SelectContent,
  SelectViewport,
  SelectItem,
  SelectItemText,
  SelectItemIndicator,
  SelectValue,
  SelectIcon,
  SelectGroup,
  SelectLabel,
} from 'reka-ui'
import { ChevronDown as IconChevron, Check as IconCheck } from 'lucide-vue-next'

interface Option {
  label: string
  value: T
  disabled?: boolean
  group?: string    // 可选分组键
  icon?: string     // 可选左侧图标名
  description?: string  // 可选副标题
}

interface Props {
  modelValue?: T
  options: Option[]
  placeholder?: string
  size?: 'sm' | 'md' | 'lg'
  disabled?: boolean
  error?: string
  label?: string
}

const props = withDefaults(defineProps<Props>(), {
  size: 'md',
  placeholder: '请选择',
})

const emit = defineEmits<{
  'update:modelValue': [value: T]
}>()

const value = computed({
  get: () => props.modelValue as any,
  set: (v) => emit('update:modelValue', v),
})

// 按 group 聚合
const grouped = computed(() => {
  const result: Record<string, Option[]> = {}
  for (const opt of props.options) {
    const g = opt.group ?? ''
    if (!result[g]) result[g] = []
    result[g].push(opt)
  }
  return result
})

const selectedLabel = computed(
  () => props.options.find(o => o.value === props.modelValue)?.label ?? ''
)
</script>

<template>
  <div class="field" :class="{ 'field--error': error, 'field--disabled': disabled }">
    <label v-if="label" class="field-label">{{ label }}</label>

    <SelectRoot v-model="value" :disabled="disabled">
      <SelectTrigger class="sel-trigger" :class="`sel-trigger--${size}`">
        <SelectValue :placeholder="placeholder">
          {{ selectedLabel }}
        </SelectValue>
        <SelectIcon class="sel-chevron">
          <IconChevron :size="16" :stroke-width="1.75" />
        </SelectIcon>
      </SelectTrigger>

      <SelectPortal>
        <SelectContent
          class="sel-content"
          :side-offset="6"
          position="popper"
        >
          <SelectViewport class="sel-viewport">
            <template v-for="(opts, groupKey) in grouped" :key="groupKey">
              <SelectLabel v-if="groupKey" class="sel-group">
                {{ groupKey }}
              </SelectLabel>
              <SelectGroup>
                <SelectItem
                  v-for="opt in opts"
                  :key="String(opt.value)"
                  :value="opt.value"
                  :disabled="opt.disabled"
                  class="sel-item"
                >
                  <div class="sel-item-body">
                    <SelectItemText>{{ opt.label }}</SelectItemText>
                    <div v-if="opt.description" class="sel-item-desc">
                      {{ opt.description }}
                    </div>
                  </div>
                  <SelectItemIndicator class="sel-item-check">
                    <IconCheck :size="14" :stroke-width="2" />
                  </SelectItemIndicator>
                </SelectItem>
              </SelectGroup>
            </template>

            <div v-if="options.length === 0" class="sel-empty">
              暂无选项
            </div>
          </SelectViewport>
        </SelectContent>
      </SelectPortal>
    </SelectRoot>

    <p v-if="error" class="field-error">{{ error }}</p>
  </div>
</template>

<style scoped>
.field { display: grid; gap: var(--s-2); }
.field-label {
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text-2);
  user-select: none;
}

.sel-trigger {
  display: inline-flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-3);
  width: 100%;
  padding: 0 var(--s-4);
  background: var(--c-surface);
  border: 1px solid var(--c-border-2);
  border-radius: var(--r-md);
  box-shadow: var(--sh-inset);
  color: var(--c-text);
  font-size: var(--fs-14);
  font-family: inherit;
  text-align: left;
  cursor: pointer;
  transition: all var(--dur-default) var(--ease-default);
}
.sel-trigger--sm { height: var(--h-input-sm); }
.sel-trigger--md { height: var(--h-input-md); }
.sel-trigger--lg { height: var(--h-input-lg); padding: 0 var(--s-5); font-size: var(--fs-15); }

.sel-trigger:hover {
  border-color: var(--c-text-3);
  box-shadow: var(--sh-inset-hover);
}
.sel-trigger[data-state='open'],
.sel-trigger:focus-visible {
  border-color: var(--c-primary);
  box-shadow: var(--sh-inset), var(--sh-focus);
  outline: none;
}
.sel-trigger[data-placeholder] { color: var(--c-text-3); }
.sel-trigger:disabled {
  background: var(--c-surface-alt);
  color: var(--c-text-3);
  cursor: not-allowed;
  box-shadow: none;
}

.field--error .sel-trigger {
  border-color: var(--c-danger);
}

.sel-chevron {
  color: var(--c-text-3);
  transition: transform var(--dur-default) var(--ease-default);
}
.sel-trigger[data-state='open'] .sel-chevron {
  transform: rotate(180deg);
  color: var(--c-primary);
}

.sel-content {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-menu);
  min-width: var(--reka-select-trigger-width);
  max-height: 320px;
  overflow: hidden;
  z-index: 100;
  transform-origin: var(--reka-select-content-transform-origin);
  animation: sel-in var(--dur-default) var(--ease-default);
}

@keyframes sel-in {
  from { opacity: 0; transform: scale(0.96) translateY(-4px); }
  to   { opacity: 1; transform: scale(1) translateY(0); }
}

.sel-content[data-state='closed'] {
  animation: sel-out 120ms var(--ease-default) forwards;
}
@keyframes sel-out {
  to { opacity: 0; transform: scale(0.96) translateY(-4px); }
}

.sel-viewport {
  padding: var(--s-1);
}

.sel-group {
  font-size: var(--fs-11);
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.06em;
  color: var(--c-text-3);
  padding: var(--s-3) var(--s-4) var(--s-2);
}

.sel-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-3);
  padding: var(--s-2) var(--s-3);
  min-height: 32px;
  border-radius: var(--r-sm);
  color: var(--c-text);
  font-size: var(--fs-14);
  cursor: pointer;
  outline: none;
  transition: background var(--dur-fast) var(--ease-default),
              color var(--dur-fast) var(--ease-default);
  user-select: none;
}
.sel-item[data-highlighted] {
  background: var(--c-overlay-soft);
}
.sel-item[data-state='checked'] {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-weight: 500;
}
.sel-item[data-disabled] {
  color: var(--c-text-3);
  cursor: not-allowed;
  pointer-events: none;
}

.sel-item-body {
  display: grid;
  gap: 2px;
  flex: 1;
  min-width: 0;
}

.sel-item-desc {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  font-weight: 400;
}

.sel-item-check {
  display: flex;
  align-items: center;
  color: var(--c-primary);
}

.sel-empty {
  padding: var(--s-6) var(--s-4);
  text-align: center;
  font-size: var(--fs-13);
  color: var(--c-text-3);
}

.field-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
}
</style>
```

### 用法(替换 `NewLibraryDialog` 和 `LibraryPage` 的原生 `<select>`)

```vue
<!-- NewLibraryDialog.vue -->
<AppSelect
  v-model="teamGroupId"
  label="归属团队"
  :options="[
    { label: '新人培训组', value: 1, description: '默认小组' },
    { label: '口腔种植组', value: 2 },
    { label: '皮肤抗衰组', value: 3 },
  ]"
  placeholder="请选择归属团队"
/>

<!-- LibraryPage.vue · 排序 -->
<AppSelect
  v-model="sort"
  size="sm"
  :options="[
    { label: '最新创建', value: 'createdAt:desc' },
    { label: '最早创建', value: 'createdAt:asc' },
    { label: '评分由高到低', value: 'rating:desc' },
    { label: '时长由长到短', value: 'duration:desc' },
  ]"
/>
```

**装完这两个瞬间像 Linear / Vercel 的下拉**。

---

## 三、AppCombobox.vue —— 可搜索下拉

当选项 > 10 条,或需要搜索过滤时用。基于 Reka UI 的 `ComboboxRoot`。

**结构**:`Trigger`(长得像 input)→ `Content`(包含 `ComboboxInput` + `ComboboxViewport`)→ `Item`。

关键点:
- `ComboboxInput` 自带 filter 能力,可以 `filter-function` 自定义
- 结果支持高亮匹配字符
- 无结果时显示 "未找到 '{query}'"

**最小骨架**(前端按 AppSelect 的套路扩展):

```vue
<script setup lang="ts">
import { ref, computed } from 'vue'
import {
  ComboboxRoot, ComboboxTrigger, ComboboxAnchor, ComboboxInput,
  ComboboxPortal, ComboboxContent, ComboboxViewport,
  ComboboxItem, ComboboxItemIndicator, ComboboxEmpty,
} from 'reka-ui'
import { Check, ChevronDown, Search } from 'lucide-vue-next'

// props / emits 同 AppSelect,额外:searchPlaceholder, filter
// 样式复用 sel-* 那一套,只是加了一个输入框和高亮
</script>
```

完整 combobox 实现留到前端基于 AppSelect 的经验扩展。第一版可以先**把 AppSelect 做到极致**,AppCombobox 等 LibrarySwitcher 或全局搜索需要时再建。

---

## 四、AppDropdownMenu.vue —— 操作菜单

用于"更多操作"、"批量操作"、用户头像下拉、右键菜单等场景。基于 Reka UI 的 `DropdownMenuRoot`。

**核心 API**:

```vue
<AppDropdownMenu>
  <template #trigger>
    <button class="btn-ghost">
      <IconMoreHorizontal :size="18" :stroke-width="1.5" />
    </button>
  </template>
  <AppDropdownMenuItem icon="edit" @select="edit">编辑</AppDropdownMenuItem>
  <AppDropdownMenuItem icon="copy" shortcut="⌘C" @select="copy">复制</AppDropdownMenuItem>
  <AppDropdownMenuSeparator />
  <AppDropdownMenuItem icon="trash" variant="danger" @select="del">删除</AppDropdownMenuItem>
</AppDropdownMenu>
```

**样式**(简化版,基于 sel-* 改):
- item 有 leading icon(16px)+ label + trailing shortcut
- `variant="danger"` → 文字 color-danger + hover bg `danger-bg`
- 分隔线 `hr` with `margin: 4px 0; border-top: 1px solid var(--c-border)`

---

## 五、AppPopover.vue —— 通用浮层容器

用于 tooltip / 工作区切换器 / 日期选择器等任意浮层。基于 Reka UI 的 `PopoverRoot`。

```vue
<AppPopover side="bottom" :offset="8">
  <template #trigger>
    <button class="btn-secondary">工作区 · 玖紫宸宇</button>
  </template>
  <div class="workspace-switcher-panel">
    <!-- 自定义内容 -->
  </div>
</AppPopover>
```

样式和 `AppSelect` 的 `sel-content` 一致:bg-surface / r-lg / sh-menu / 进入动画。

---

## 六、重构既有代码的具体指引

### 6.1 `NewLibraryDialog.vue:86` 原生 select 替换

```diff
- <select v-model.number="teamGroupId" class="input">
-   <option :value="undefined">无团队</option>
-   <option v-for="g in groups" :key="g.id" :value="g.id">{{ g.name }}</option>
- </select>
+ <AppSelect
+   v-model="teamGroupId"
+   :options="[
+     { label: '无团队', value: undefined },
+     ...groups.map(g => ({ label: g.name, value: g.id })),
+   ]"
+   placeholder="请选择归属团队"
+ />
```

### 6.2 `LibraryPage.vue:134` 排序 select 替换

```diff
- <select v-model="sort" class="input input-sm">
-   <option value="createdAt:desc">最新创建</option>
-   ...
- </select>
+ <AppSelect v-model="sort" size="sm" :options="sortOptions" />
```

### 6.3 `LoginPage.vue` 输入框升级

```diff
- <label class="field-label">邮箱</label>
- <input type="email" v-model="email" class="input" ... />
+ <AppInput
+   v-model="email"
+   type="email"
+   size="lg"
+   label="邮箱"
+   :error="emailError"
+   autocomplete="email"
+   required
+ >
+   <template #leading>
+     <IconMail :size="16" :stroke-width="1.5" />
+   </template>
+ </AppInput>
```

### 6.4 `LibrarySwitcher.vue` 自造下拉 → `AppPopover`

前端实现的 LibrarySwitcher 是"input 风触发器 + 弹出菜单 sh-3",自己手写的浮层没用 Floating UI,浮层可能被父 overflow 裁剪或定位抽风。**重构为 `AppPopover` + 内嵌自定义面板**,获得 flip/shift/scroll-tracking 等能力。

### 6.5 `GlobalHeader.vue` 用户头像下拉 → `AppDropdownMenu`

目前是自己手写的下拉菜单。替换为 `AppDropdownMenu` 以获得键盘导航 + a11y + 动画。

### 6.6 `GlobalHeader.vue` 全局搜索框 → `AppInput` + `kbd="⌘K"`

```vue
<AppInput
  v-model="q"
  type="search"
  placeholder="搜索..."
  kbd="⌘K"
  clearable
>
  <template #leading>
    <IconSearch :size="16" :stroke-width="1.5" />
  </template>
</AppInput>
```

---

## 七、完成标准

本 Tier 2 任务做完时:

- [ ] `package.json` 新增 `reka-ui` / `@floating-ui/vue` / `@vueuse/core`
- [ ] `tokens.css` 追加 form 专用 token(h-input-* / sh-inset / sh-danger-focus / sh-menu / overlay-* / kbd-*)
- [ ] `src/components/primitives/` 目录新建,含:
  - `AppInput.vue` ✅ 完整实现(本文件有完整代码)
  - `AppSelect.vue` ✅ 完整实现(本文件有完整代码)
  - `AppDropdownMenu.vue` ✅ 骨架实现
  - `AppPopover.vue` ✅ 骨架实现
  - `AppCombobox.vue` ⏸ 第一版可选,延后
- [ ] `src/components/primitives/index.ts` 统一 export
- [ ] 已有组件**全部**替换原生 `<select>` → `<AppSelect>`(grep 检查 `<select` 应 0 命中)
- [ ] `LoginPage` / `WorkspaceSelect` 所有 input → `<AppInput>`,带 leading icon
- [ ] `GlobalHeader` 搜索框 → `<AppInput kbd="⌘K">`
- [ ] `GlobalHeader` 头像下拉 → `<AppDropdownMenu>`
- [ ] `LibrarySwitcher` 浮层 → `<AppPopover>`
- [ ] `NewLibraryDialog` 中的 select → `<AppSelect>`
- [ ] `LibraryPage` 排序 → `<AppSelect size="sm">`
- [ ] 每个组件改完 `/browse` 截图对照原型 + 跑 `/design-review`
- [ ] `npm run build` 通过
- [ ] grep 自检:
  - `grep -rn '<select' src/` → 0 命中(除非是 reka-ui 内部的 SelectXxx 组件)
  - `grep -rn '<input class="input"' src/` → 0 命中(全部用 `<AppInput>`)

---

## 八、为什么这些库而不是别的

| 库 | 选 | 理由 |
|---|---|---|
| **reka-ui** | ✅ | Radix Vue 的继任者,Vue 3 原生,headless 无样式,完整 a11y,tree-shakable |
| Radix Vue(原版) | ❌ | 进入维护模式,官方推荐迁移到 Reka UI |
| Headless UI(Tailwind Labs) | ❌ | Vue 版本不如 React 完整,Combobox 能力弱 |
| NaiveUI / Element Plus / Arco | ❌ | **有自己的设计语言**,和本项目金色主题冲突,无法纯 headless 使用 |
| PrimeVue | ❌ | 同上,且体积大 |
| @floating-ui/vue | ✅ | Popper.js 继任者,事实标准,Reka UI 内部已用,独立装方便自定义浮层 |
| @vueuse/core | ✅ | Vue 生态事实标准,90+ 个 hook,tree-shakable |

---

## 九、一句话总结

**没有 headless primitive + Floating UI 的前端项目,做不出顶级质感**。本文件给出的 primitive 组件,做完后 Reels Studio 会和 Linear / Vercel / Arc 在同一质感梯队。
