<template>
  <input
    v-if="type !== 'textarea'"
    class="liquid-input"
    :type="type"
    :value="modelValue"
    :placeholder="placeholder"
    :disabled="disabled"
    @input="$emit('update:modelValue', ($event.target as HTMLInputElement).value)"
  />
  <textarea
    v-else
    class="liquid-input liquid-input--textarea"
    :value="modelValue"
    :placeholder="placeholder"
    :disabled="disabled"
    :rows="rows"
    @input="$emit('update:modelValue', ($event.target as HTMLTextAreaElement).value)"
  />
</template>

<script setup lang="ts">
interface Props {
  modelValue: string
  type?: string
  placeholder?: string
  disabled?: boolean
  rows?: number
}

withDefaults(defineProps<Props>(), {
  type: 'text',
  placeholder: '',
  disabled: false,
  rows: 3,
})

defineEmits<{
  'update:modelValue': [value: string]
}>()
</script>

<style scoped>
.liquid-input {
  width: 100%;
  height: 38px;
  padding: 0 12px;
  font: inherit;
  font-size: 14px;
  color: var(--text-primary);
  background: var(--bg-inset);
  border: none;
  border-radius: var(--radius-sm);
  box-shadow: 0 0 0 1px var(--glass-border) inset;
  transition: box-shadow var(--transition-fast);
}

.liquid-input::placeholder {
  color: var(--text-quaternary);
}

.liquid-input:hover {
  box-shadow: 0 0 0 1px var(--glass-border-bright) inset;
}

.liquid-input:focus {
  outline: none;
  box-shadow:
    0 0 0 1px var(--accent) inset,
    0 0 0 3px var(--accent-soft);
}

.liquid-input:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.liquid-input--textarea {
  height: auto;
  padding: 10px 12px;
  line-height: 1.6;
  resize: vertical;
}
</style>
