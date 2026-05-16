# AI Slop 禁用清单(前端必读)

> LLM 在写 UI 代码时有一组条件反射模式,几乎每个都是丑的。本文件列出**禁止使用**的模式和正确替代。`/design-review` 会把这些当作硬错误。

---

## 1. 颜色类

### 1.1 Tailwind 默认灰色调色板 ❌

```vue
<!-- ❌ 禁 -->
text-gray-900  text-gray-800  text-gray-700  text-gray-600  text-gray-500
bg-gray-50     bg-gray-100    border-gray-200  border-gray-300
```

**原因**:Tailwind 灰色偏冷绿灰,和项目的暖象牙白体系(`#FAF8F3` / `#FBF9F3`)完全不同色系,视觉上永远"不对味"。

```vue
<!-- ✅ 正确 -->
text-text       (#1C1A15)
text-text-2     (#6E6654)
text-text-3     (#9C9480)
bg-bg           (#FAF8F3)
bg-surface      (#FFFFFF)
bg-surface-alt  (#FBF9F3)
border-border   (#E8E2D0)
border-border-2 (#D6CDB0)
```

或 scoped CSS:`color: var(--c-text)` / `background: var(--c-bg)` 等。

---

### 1.2 非项目金 ❌

```vue
<!-- ❌ -->
primary-500: #3b82f6   /* Tailwind 蓝,不是本项目主色 */
#4F46E5 #6366F1         /* indigo/violet,绝对不是 */
#1890FF                 /* antd 蓝,不是 */
#0071E3 / #0077ED       /* 旧苹果蓝主题残留,已废弃 */
```

```vue
<!-- ✅ -->
#D4AF37  /* 香槟金 · 品牌主色 */
#A8862B  /* 古铜金 · 链接 / 深色图标 */
#E6C558  /* 亮金 · hover */
```

---

### 1.3 纯黑 ❌

```vue
<!-- ❌ -->
color: #000
color: black
text-black
```

```vue
<!-- ✅ -->
color: var(--c-text)  /* #1C1A15 近黑带棕 */
text-text
```

正文色是近黑带棕 `#1C1A15`,避免纯黑,以契合象牙白暖背景。

---

### 1.4 随机十六进制 ❌

```vue
<!-- ❌ 凡是 style 里出现的裸 #abc 都是错 -->
style="color: #333"
style="background: #f5f5f5"
style="border-color: #ddd"
```

**必须**走 CSS 变量或 UnoCSS utility。一个 `.vue` 文件里**出现 `#` 开头的十六进制 = design-review 不通过**。

---

## 2. 阴影类

### 2.1 Tailwind / Bootstrap 默认阴影 ❌

```vue
<!-- ❌ -->
shadow-sm  shadow  shadow-md  shadow-lg  shadow-xl
box-shadow: 0 1px 3px rgba(0,0,0,0.1)   /* Tailwind sm */
box-shadow: 0 4px 6px -1px rgba(0,0,0,0.1)  /* Tailwind md */
```

**原因**:Tailwind 阴影过重且偏黑,苹果阴影是"几乎看不见的浮"(0.04~0.12 opacity)。

```vue
<!-- ✅ -->
shadow-1   (--sh-1: 0 1px 2px rgba(0,0,0,0.04))   微浮
shadow-2   (--sh-2: 0 2px 8px rgba(0,0,0,0.06))   卡片默认
shadow-3   (--sh-3: 0 4px 16px rgba(0,0,0,0.08))  hover / 主要卡片
shadow-4   (--sh-4: 0 8px 32px rgba(0,0,0,0.12))  弹窗
```

---

## 3. 圆角类

### 3.1 `rounded-md` / `rounded-lg` 歧义 ❌

Tailwind 的 `rounded-md = 6px` `rounded-lg = 8px`,和原型的 `--r-md = 10px` `--r-lg = 14px` **对不上**。直接写 `rounded-md` 会拿错值。

```vue
<!-- ❌ -->
class="rounded-md"    <!-- 不确定是 6 还是 10 -->
```

```vue
<!-- ✅ 用 design-token 对齐的 UnoCSS 配置后 -->
class="rounded-md"    <!-- 在 uno.config.ts 里重写为 10px -->
/* 或 scoped CSS */
border-radius: var(--r-md);  /* 10px,明确 */
```

### 3.2 `rounded-full` ❌

```vue
<!-- ❌ 按钮 / 卡片 rounded-full 是绝对错的 -->
<button class="rounded-full">登录</button>
```

`rounded-full` 只在真的是圆的时候用(头像、status dot、图标容器)。按钮用 `rounded-md`,卡片用 `rounded-lg` / `rounded-xl`。

---

## 4. 间距类

### 4.1 随机 Tailwind 间距 ❌

```vue
<!-- ❌ -->
p-3  p-5  p-7   px-3 py-2  mt-5  mb-7  gap-3.5
```

**原因**:Tailwind 的间距 step 是 4px,但原型的 step 也是 4 但用法不同 —— 原型只用特定值 4/8/12/16/20/24/32/40/48,跳过 28/36/44/52。LLM 会随机选 p-3 / p-5 / p-7,结果一个页面里出现 12/20/28 三种间距**没有规律**。

```vue
<!-- ✅ -->
padding: var(--s-3);  /* 12 */
padding: var(--s-4);  /* 16 */
padding: var(--s-6);  /* 24 */
padding: var(--s-8);  /* 32 */
/* 绝对不用 20 和 24 混杂 */
```

**规则**:一个组件的 padding 必须对齐到 `s-1..s-12` 之一。不允许魔法值。

---

## 5. 交互类

### 5.1 无焦点光晕 ❌

```vue
<!-- ❌ -->
focus:outline-none focus:border-primary-500
focus:ring-2 focus:ring-primary-400 focus:ring-offset-2  <!-- Tailwind ring -->
```

**原因**:Tailwind `ring` 是硬彩色外圈,苹果是软羽化的阴影光晕。

```vue
<!-- ✅ -->
focus:outline-none focus:border-primary focus:shadow-focus
/* 或 CSS */
&:focus {
  outline: none;
  border-color: var(--c-primary);
  box-shadow: 0 0 0 3px rgba(212,175,55,0.22);  /* 金色签名光晕 */
}
```

### 5.2 无 hover 微动效 ❌

```vue
<!-- ❌ 只改颜色,没有浮起 -->
<button class="bg-blue-500 hover:bg-blue-600">登录</button>
```

```vue
<!-- ✅ 色 + 阴影 + translateY 三位一体 -->
<button class="btn-primary">登录</button>

/* btn-primary 定义在 uno.config.ts 或 scoped CSS */
.btn-primary:hover:not(:disabled) {
  background: var(--c-primary-hover);
  box-shadow: var(--sh-primary-glow);  /* 主色辉光 */
  transform: translateY(-1px);          /* 浮起 1px */
}
```

### 5.3 缺 disabled / active 态 ❌

```vue
<!-- ❌ 只有 default + hover -->
```

```vue
<!-- ✅ 四态齐全 -->
.btn-primary                             /* default */
.btn-primary:hover:not(:disabled)        /* hover */
.btn-primary:active                       /* 按下(transform: translateY(0)) */
.btn-primary:disabled                    /* 禁用(灰 + cursor + 无 transform) */
```

---

## 6. 排版类

### 6.1 没有字号层级 ❌

```vue
<!-- ❌ 一个页面内字号全是 14/16,没层级 -->
<h1 class="text-base font-semibold">页面标题</h1>
```

```vue
<!-- ✅ 大就非常大 -->
<h1 class="text-34 font-bold" style="letter-spacing: -0.02em">页面标题</h1>
<!-- 或 -->
.page-title { font-size: var(--fs-28); font-weight: 700; letter-spacing: -0.02em; }
```

苹果风要求字号**宽级差**:正文 14 → 小标题 17 → 中标题 22 → 大标题 28 → hero 34。

### 6.2 无 letter-spacing 负字距 ❌

```vue
<!-- ❌ 默认字距 -->
<h1 class="text-3xl font-bold">Reels Studio</h1>
```

```vue
<!-- ✅ 苹果签名负字距 -->
<h1 class="text-34 font-bold tracking-[-0.02em]">Reels Studio</h1>
/* tokens.css 已在全局 h1-h3 默认加了 letter-spacing: -0.02em */
```

### 6.3 无字重克制 ❌

```vue
<!-- ❌ 堆砌字重 -->
font-weight: 300, 350, 450, 650, 750, 900
```

只用 **400 / 500 / 600 / 700** 四档。

---

## 7. 图标类

### 7.1 图标描边过粗 ❌

```vue
<!-- ❌ Tailwind / Heroicons 默认 stroke 是 2 -->
<svg stroke-width="2">...</svg>
```

```vue
<!-- ✅ 苹果 SF Symbols 风格 stroke-width 1.5,更纤细 -->
<svg stroke-width="1.5">...</svg>
/* 用 lucide 时设 :stroke-width="1.5" */
<IconSearch :size="18" :stroke-width="1.5" />
```

### 7.2 图标彩色填充 ❌

```vue
<!-- ❌ 把图标涂成主色 -->
<IconUser class="text-primary" />
```

除非是状态指示(如 success icon 用 green),否则图标**默认跟随父元素颜色**(`currentColor`),不主动染色。灰阶即可(`text-text-2` / `text-text-3`)。

---

## 8. 布局类

### 8.1 没有足够留白 ❌

```vue
<!-- ❌ 挤在一起 -->
<div class="p-2">
  <h3 class="mb-1">标题</h3>
  <p class="mb-1">内容</p>
  <button class="mt-2">操作</button>
</div>
```

```vue
<!-- ✅ 苹果风的呼吸感 -->
<div class="p-s8">               <!-- 32px -->
  <h3 class="mb-s4">标题</h3>     <!-- 16px -->
  <p class="mb-s6">内容</p>       <!-- 24px -->
  <button class="mt-s6">操作</button>
</div>
```

**规则**:卡片默认 padding 24 或 32,不要 12 或 16。段落之间默认 16 或 24,不要 4 或 8。

### 8.2 边框到处都是 ❌

```vue
<!-- ❌ 每个 div 都加 border -->
<div class="border border-gray-200 rounded">
  <div class="border-b border-gray-200">header</div>
  <div class="border-b border-gray-200">body</div>
  <div>footer</div>
</div>
```

```vue
<!-- ✅ 用 shadow 替代大部分 border,只在真正需要分隔的地方用 border -->
<div class="card">   <!-- shadow-2,无 border -->
  <div class="pb-s4 mb-s4 border-b border-border">header</div>
  <div>body</div>
</div>
```

苹果风**优先用 shadow 而非 border** 做"浮"的感觉。border 只用于强分隔(input、divider、卡片分段)。

---

## 9. 动画类

### 9.1 过度动画 ❌

```vue
<!-- ❌ 500ms linear 反弹 -->
transition: all 0.5s linear;
animation: bounce 1s infinite;
```

```vue
<!-- ✅ 150/200ms 柔和缓动 -->
transition: all 0.2s cubic-bezier(0.4, 0, 0.2, 1);
/* 或 */
transition: all var(--dur-default) var(--ease-default);
```

### 9.2 无动画 ❌

```vue
<!-- ❌ 直接跳,没过渡 -->
<div @click="open = !open">...</div>
```

所有状态切换(hover / focus / click / open)必须有 150-300ms 过渡。

---

## 10. 复合模式 ❌

### 10.1 "通用卡片" AI slop

```vue
<!-- ❌ LLM 最爱写的 slop 卡片 -->
<div class="bg-white rounded-lg shadow-sm border border-gray-200 p-4">
  <h3 class="text-lg font-medium text-gray-900">标题</h3>
  <p class="mt-1 text-sm text-gray-500">描述</p>
</div>
```

这段代码**所有元素都是错的**:
- `bg-white` → `bg-surface`
- `rounded-lg` → 确认是 14px 再用(UnoCSS 配置后对)
- `shadow-sm` → `shadow-2`
- `border border-gray-200` → **删掉**,shadow 已经够
- `p-4` → `p-s6` (24px) 或 `p-s8` (32px)
- `text-lg font-medium` → `text-17 font-semibold` 或 `text-22 font-semibold`
- `text-gray-900` → `text-text`
- `text-sm` → `text-13` 或 `text-14`
- `text-gray-500` → `text-text-2`

```vue
<!-- ✅ -->
<div class="card">
  <h3 class="text-22 font-semibold text-text">标题</h3>
  <p class="mt-s2 text-14 text-text-2">描述</p>
</div>
```

---

## 11. 违规检测

`/design-review` 会在提交前扫描以下模式,出现任何一个都**打回**:

```regex
# 颜色违规
text-gray-[0-9]+
bg-gray-[0-9]+
border-gray-[0-9]+
#[0-9a-fA-F]{3,8}\b          # 裸十六进制
rgba?\(                       # 裸 rgba(除非在 tokens.css 内)

# 阴影违规
shadow-sm|shadow-md|shadow-lg(?!-)  # 非 shadow-1/2/3/4

# 圆角违规
rounded-(xs|2xl|3xl|full)(?! rounded-full 在 avatar)

# Tailwind 默认色违规
text-(red|blue|green|yellow|indigo|violet|pink|teal)-[0-9]+
bg-(red|blue|green|yellow|indigo|violet|pink|teal)-[0-9]+

# 间距违规(非对齐)
[mp][xylrtb]?-(0.5|1.5|2.5|3.5|4.5|5.5|6.5|7|9|11|13)(?!\d)
```

---

## 12. 表单控件 slop(Tier 2,看 form-primitives.md 配合)

### 12.1 原生 `<select>` ❌❌❌

```vue
<!-- ❌ 禁用,不可讨论 -->
<select v-model="x" class="input">
  <option value="1">A</option>
</select>
```

**原因**:Windows 系统 chrome 渲染,箭头和下拉列表无法 CSS 定制,永远是 90 年代 Windows 风。

```vue
<!-- ✅ -->
<AppSelect v-model="x" :options="[{label:'A', value:1}]" />
```

### 12.2 自造的浮层 / 下拉 ❌

```vue
<!-- ❌ 自己用 position: absolute 做的下拉,会被父 overflow 裁剪 -->
<div class="relative">
  <button @click="open = !open">切换</button>
  <div v-if="open" class="absolute top-full left-0 ...">...</div>
</div>
```

**原因**:没有 flip(边缘翻转)、shift(避开屏幕边)、scroll tracking(滚动跟随)、a11y(`role=listbox`)、键盘导航。

```vue
<!-- ✅ -->
<AppPopover>
  <template #trigger>...</template>
  <div class="panel">...</div>
</AppPopover>
```

### 12.3 无 leading icon 的邮箱/密码/搜索框 ❌

```vue
<!-- ❌ -->
<input type="email" class="input" placeholder="邮箱" />
```

```vue
<!-- ✅ -->
<AppInput v-model="email" type="email" label="邮箱">
  <template #leading>
    <IconMail :size="16" :stroke-width="1.5" />
  </template>
</AppInput>
```

### 12.4 搜索框没有 ⌘K kbd hint ❌

```vue
<!-- ❌ 全局搜索框裸着 -->
<input type="search" placeholder="搜索..." class="input" />
```

```vue
<!-- ✅ -->
<AppInput v-model="q" type="search" placeholder="搜索..." kbd="⌘K" clearable>
  <template #leading>
    <IconSearch :size="16" :stroke-width="1.5" />
  </template>
</AppInput>
```

### 12.5 输入框没有 inset 微高光 ❌

```vue
<!-- ❌ 纯边框,平的,没物理感 -->
.input { background: #fff; border: 1px solid #ddd; }
```

```vue
<!-- ✅ 苹果风凹陷高光 -->
.input-shell {
  box-shadow: var(--sh-inset);   /* inset 0 1px 0 rgba(255,255,255,0.6), 0 1px 2px rgba(0,0,0,0.03) */
}
```

### 12.6 没有 clear button 的 search / clearable input ❌

用户输入后无法一键清空,要全选 + 删除,体验差。

### 12.7 错误态只变颜色,没有 shake / 错误文本动画 ❌

```vue
<!-- ❌ 只改 border-color -->
```

```vue
<!-- ✅ border 变色 + 焦点光晕切成 danger 版 + 下方错误文本 translateY 淡入 -->
```

### 12.8 下拉项没有 Check 图标 ❌

```vue
<!-- ❌ 选中项只变色 -->
```

```vue
<!-- ✅ 选中项右侧有主色 Check 图标 + 变色 + 字重 500 -->
```

---

## 13. 一句话记住

> **所有值都必须来自 tokens.css / DESIGN.md / form-primitives.md。任何魔法数字(颜色、间距、圆角、阴影、字号)都是 bug。任何原生 `<select>` 都是 bug**。
