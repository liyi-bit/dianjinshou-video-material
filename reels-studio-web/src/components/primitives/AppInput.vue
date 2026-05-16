<script setup lang="ts" generic="T extends string | number">
import { computed, ref, useId } from 'vue'
import { X as IconClear } from 'lucide-vue-next'

interface Props {
  modelValue?: T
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
  kbd?: string
  required?: boolean
  maxlength?: number
  autofocus?: boolean
  name?: string
}

const props = withDefaults(defineProps<Props>(), {
  type: 'text',
  size: 'md',
  clearable: false,
})

const emit = defineEmits<{
  'update:modelValue': [value: T]
  enter: [value: T]
  focus: []
  blur: []
  clear: []
}>()

const inputRef = ref<HTMLInputElement>()
const id = useId()

const hasValue = computed(
  () => props.modelValue !== '' && props.modelValue != null
)
const showClear = computed(
  () =>
    props.clearable && hasValue.value && !props.disabled && !props.readonly
)

function onInput(e: Event) {
  const el = e.target as HTMLInputElement
  const v = props.type === 'number' ? Number(el.value) : el.value
  emit('update:modelValue', v as T)
}

function onEnter() {
  emit('enter', (props.modelValue ?? ('' as unknown)) as T)
}

function clear() {
  emit('update:modelValue', '' as T)
  emit('clear')
  inputRef.value?.focus()
}

function focus() {
  inputRef.value?.focus()
}

defineExpose({ focus, inputRef })
</script>

<template>
  <div
    class="field"
    :class="{ 'field--error': error, 'field--disabled': disabled }"
  >
    <label v-if="label" :for="id" class="field-label">
      {{ label }}
      <span v-if="required" class="field-req">*</span>
    </label>

    <div class="input-shell" :class="`input-shell--${size}`">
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
        :name="name"
        class="input-el"
        @input="onInput"
        @keydown.enter="onEnter"
        @focus="emit('focus')"
        @blur="emit('blur')"
      />

      <span class="input-trailing">
        <span v-if="loading" class="input-spinner" aria-hidden="true" />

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

        <kbd v-if="kbd && !hasValue" class="input-kbd">{{ kbd }}</kbd>

        <slot name="trailing" />
      </span>
    </div>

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
  transition:
    border-color var(--dur-default) var(--ease-default),
    box-shadow var(--dur-default) var(--ease-default),
    background var(--dur-default) var(--ease-default);
}

.input-shell--sm {
  height: var(--h-input-sm);
}
.input-shell--md {
  height: var(--h-input-md);
}
.input-shell--lg {
  height: var(--h-input-lg);
  padding: 0 var(--s-5);
}

.input-shell:hover {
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
  background: var(--c-surface-2);
  cursor: not-allowed;
  box-shadow: none;
  border-color: var(--c-border);
}
.field--disabled .input-shell:hover {
  border-color: var(--c-border);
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
.input-shell--lg .input-el {
  font-size: var(--fs-15);
}

.input-el::placeholder {
  color: var(--c-text-3);
}
.input-el::-webkit-search-cancel-button {
  display: none;
}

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
}
.input-shell:hover .input-clear,
.input-shell:focus-within .input-clear {
  opacity: 1;
}
.input-clear:hover {
  background: var(--c-overlay-medium);
  color: var(--c-text);
}

.input-spinner {
  width: 14px;
  height: 14px;
  border: 2px solid var(--c-border-2);
  border-top-color: var(--c-primary);
  border-radius: 50%;
  animation: spin 0.6s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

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
