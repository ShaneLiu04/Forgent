<template>
  <div
    class="liquid-card"
    :class="{ 'liquid-card--elevated': elevated, 'liquid-card--thin': thin }"
    :style="customStyle"
  >
    <div class="liquid-card__content" :class="{ 'liquid-card__content--padded': padded }">
      <slot />
    </div>
  </div>
</template>

<script setup lang="ts">
interface Props {
  elevated?: boolean
  thin?: boolean
  padded?: boolean
  borderRadius?: string
  maxWidth?: string
}

const props = withDefaults(defineProps<Props>(), {
  elevated: false,
  thin: false,
  padded: true,
  borderRadius: undefined,
  maxWidth: undefined,
})

const customStyle = {
  ...(props.borderRadius ? { '--card-radius': props.borderRadius } : {}),
  ...(props.maxWidth ? { maxWidth: props.maxWidth } : {}),
}
</script>

<style scoped>
.liquid-card {
  position: relative;
  background: var(--glass-bg);
  border: 1px solid var(--glass-border);
  border-radius: var(--card-radius, var(--radius-lg));
  transition:
    border-color var(--transition-fast),
    box-shadow var(--transition-smooth);
}

.liquid-card--elevated {
  background: var(--bg-raised);
  box-shadow: var(--shadow-md);
}

.liquid-card--thin {
  border-radius: var(--card-radius, var(--radius-md));
}

.liquid-card__content--padded {
  padding: 20px;
}

.liquid-card--thin .liquid-card__content--padded {
  padding: 14px 16px;
}
</style>
