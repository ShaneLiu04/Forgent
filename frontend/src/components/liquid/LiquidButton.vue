<template>
  <button
    class="liquid-btn"
    type="button"
    :class="[`liquid-btn--${variant}`, { 'liquid-btn--loading': loading, 'liquid-btn--block': block }]"
    :disabled="disabled || loading"
    @click="$emit('click', $event)"
  >
    <span v-if="loading" class="liquid-btn__spinner"></span>
    <span class="liquid-btn__text" :class="{ 'liquid-btn__text--hidden': loading }">
      <slot />
    </span>
  </button>
</template>

<script setup lang="ts">
interface Props {
  variant?: 'primary' | 'glass' | 'ghost' | 'danger'
  loading?: boolean
  disabled?: boolean
  block?: boolean
}

withDefaults(defineProps<Props>(), {
  variant: 'primary',
  loading: false,
  disabled: false,
  block: false,
})

defineEmits<{
  click: [event: MouseEvent]
}>()
</script>

<style scoped>
.liquid-btn {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 36px;
  padding: 0 16px;
  border-radius: var(--radius-sm);
  border: 1px solid transparent;
  font: inherit;
  font-size: 14px;
  font-weight: 600;
  letter-spacing: -0.005em;
  cursor: pointer;
  white-space: nowrap;
  transition:
    background-color var(--transition-fast),
    border-color var(--transition-fast),
    transform 0.12s var(--ease-out);
}

.liquid-btn:active:not(:disabled) {
  transform: scale(0.97);
}

.liquid-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.liquid-btn--block {
  width: 100%;
}

.liquid-btn--primary {
  background: var(--solid-bg);
  color: var(--solid-text);
}
.liquid-btn--primary:hover:not(:disabled) {
  background: var(--solid-bg-hover);
}

.liquid-btn--glass {
  background: var(--glass-bg);
  border-color: var(--glass-border);
  color: var(--text-primary);
}
.liquid-btn--glass:hover:not(:disabled) {
  background: var(--glass-bg-hover);
  border-color: var(--glass-border-bright);
}

.liquid-btn--ghost {
  background: transparent;
  color: var(--text-secondary);
}
.liquid-btn--ghost:hover:not(:disabled) {
  background: var(--bg-hover);
  color: var(--text-primary);
}

.liquid-btn--danger {
  background: var(--danger-soft);
  color: var(--danger);
}
.liquid-btn--danger:hover:not(:disabled) {
  background: var(--danger);
  color: #fff;
}

.liquid-btn__text--hidden {
  visibility: hidden;
}

.liquid-btn__spinner {
  position: absolute;
  width: 15px;
  height: 15px;
  border: 2px solid currentColor;
  border-right-color: transparent;
  border-radius: 50%;
  animation: rotate 0.7s linear infinite;
}
</style>
