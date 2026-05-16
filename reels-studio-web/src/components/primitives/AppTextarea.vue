<script setup lang="ts">
import { ref, useId } from 'vue'

interface Props {
  modelValue?: string
  placeholder?: string
  label?: string
  hint?: string
  error?: string
  disabled?: boolean
  readonly?: boolean
  required?: boolean
  maxlength?: number
  autofocus?: boolean
  name?: string
  rows?: number
  resize?: 'none' | 'vertical' | 'horizontal' | 'both'
}

const props = withDefaults(defineProps<Props>(), {
  rows: 4,
  resize: 'vertical',
})

const emit = defineEmits<{
  'update:modelValue': [value: string]
  focus: []
  blur: []
}>()

const taRef = ref<HTMLTextAreaElement>()
const id = useId()

function onInput(e: Event) {
  emit('update:modelValue', (e.target as HTMLTextAreaElement).value)
}

function focus() {
  taRef.value?.focus()
}

defineExpose({ focus, taRef })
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

    <div class="ta-shell">
      <textarea
        :id="id"
        ref="taRef"
        :value="modelValue"
        :placeholder="placeholder"
        :disabled="disabled"
        :readonly="readonly"
        :maxlength="maxlength"
        :autofocus="autofocus"
        :name="name"
        :rows="rows"
        class="ta-el"
        :style="{ resize }"
        @input="onInput"
        @focus="emit('focus')"
        @blur="emit('blur')"
      />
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

.ta-shell {
  display: flex;
  background: var(--c-surface);
  border: 1px solid var(--c-border-2);
  border-radius: var(--r-md);
  box-shadow: var(--sh-inset);
  transition:
    border-color var(--dur-default) var(--ease-default),
    box-shadow var(--dur-default) var(--ease-default),
    background var(--dur-default) var(--ease-default);
}

.ta-shell:hover {
  border-color: var(--c-text-3);
  box-shadow: var(--sh-inset-hover);
}

.ta-shell:focus-within {
  border-color: var(--c-primary);
  box-shadow: var(--sh-inset), var(--sh-focus);
  background: var(--c-surface);
}

.field--error .ta-shell {
  border-color: var(--c-danger);
}
.field--error .ta-shell:focus-within {
  box-shadow: var(--sh-inset), var(--sh-danger-focus);
}

.field--disabled .ta-shell {
  background: var(--c-surface-2);
  cursor: not-allowed;
  box-shadow: none;
  border-color: var(--c-border);
}
.field--disabled .ta-el {
  color: var(--c-text-3);
  cursor: not-allowed;
}

.ta-el {
  flex: 1;
  width: 100%;
  min-width: 0;
  padding: var(--s-3) var(--s-4);
  background: transparent;
  border: none;
  outline: none;
  color: var(--c-text);
  font-size: var(--fs-14);
  font-family: inherit;
  line-height: 1.55;
}

.ta-el::placeholder {
  color: var(--c-text-3);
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
