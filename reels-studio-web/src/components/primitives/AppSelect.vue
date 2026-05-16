<script setup lang="ts" generic="T extends string | number | undefined | null">
import { computed } from 'vue'
import {
  SelectContent,
  SelectGroup,
  SelectIcon,
  SelectItem,
  SelectItemIndicator,
  SelectItemText,
  SelectLabel,
  SelectPortal,
  SelectRoot,
  SelectTrigger,
  SelectValue,
  SelectViewport,
} from 'reka-ui'
import { Check as IconCheck, ChevronDown as IconChevron } from 'lucide-vue-next'

interface Option {
  label: string
  value: T
  disabled?: boolean
  group?: string
  description?: string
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

// reka-ui Select 内部以字符串比对 value,这里双向序列化
function serialize(v: T | undefined | null): string {
  if (v === undefined || v === null) return '__null__'
  return String(v)
}
function deserialize(s: string): T {
  if (s === '__null__') return null as T
  // 尝试还原原始类型(根据 options 里对应项)
  const hit = props.options.find((o) => serialize(o.value) === s)
  return (hit ? hit.value : (s as unknown as T))
}

const model = computed<string>({
  get: () => serialize(props.modelValue),
  set: (v) => emit('update:modelValue', deserialize(v)),
})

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
  () =>
    props.options.find((o) => serialize(o.value) === model.value)?.label ?? ''
)
</script>

<template>
  <div
    class="field"
    :class="{ 'field--error': error, 'field--disabled': disabled }"
  >
    <label v-if="label" class="field-label">{{ label }}</label>

    <SelectRoot v-model="model" :disabled="disabled">
      <SelectTrigger
        class="sel-trigger"
        :class="`sel-trigger--${size}`"
      >
        <SelectValue class="sel-value" :placeholder="placeholder">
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
              <SelectLabel v-if="groupKey" class="sel-group-label">
                {{ groupKey }}
              </SelectLabel>
              <SelectGroup>
                <SelectItem
                  v-for="opt in opts"
                  :key="serialize(opt.value)"
                  :value="serialize(opt.value)"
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

            <div v-if="options.length === 0" class="sel-empty">暂无选项</div>
          </SelectViewport>
        </SelectContent>
      </SelectPortal>
    </SelectRoot>

    <p v-if="error" class="field-error">{{ error }}</p>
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

.sel-trigger {
  display: inline-flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-3);
  width: 100%;
  padding: var(--s-2) var(--s-4);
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
.sel-trigger--sm {
  min-height: var(--h-input-sm);
}
.sel-trigger--md {
  min-height: var(--h-input-md);
}
.sel-trigger--lg {
  min-height: var(--h-input-lg);
  padding: var(--s-2) var(--s-5);
  font-size: var(--fs-15);
}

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
.sel-trigger[data-placeholder] {
  color: var(--c-text-3);
}
.sel-trigger:disabled {
  background: var(--c-surface-2);
  color: var(--c-text-3);
  cursor: not-allowed;
  box-shadow: none;
}

.field--error .sel-trigger {
  border-color: var(--c-danger);
}

/* 选中值：撑满剩余宽度，长标题自动换行完整显示 */
.sel-value {
  flex: 1;
  min-width: 0;
  line-height: 1.45;
  word-break: break-word;
}

.sel-chevron {
  color: var(--c-text-3);
  display: inline-flex;
  flex-shrink: 0;
  transition: transform var(--dur-default) var(--ease-default);
}
.sel-trigger[data-state='open'] .sel-chevron {
  transform: rotate(180deg);
  color: var(--c-primary);
}

/* .sel-content / .sel-viewport / .sel-group-label / .sel-item* / .sel-empty
   在 portal 之内,样式在全局 src/assets/primitives.css。 */

.field-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
}
</style>
