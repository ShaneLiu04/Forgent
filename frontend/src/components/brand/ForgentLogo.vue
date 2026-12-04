<template>
  <span class="forgent-logo" :class="{ 'has-wordmark': wordmark }" :aria-label="ariaLabel" role="img">
    <svg
      :width="size"
      :height="size"
      viewBox="0 0 128 128"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
      focusable="false"
    >
      <defs>
        <linearGradient :id="ids.bg" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stop-color="#2A2A30" />
          <stop offset="1" stop-color="#0C0C0F" />
        </linearGradient>
        <radialGradient :id="ids.glow" cx="0.78" cy="0.18" r="0.75">
          <stop offset="0" stop-color="#FF7A45" stop-opacity="0.32" />
          <stop offset="0.55" stop-color="#FF7A45" stop-opacity="0.04" />
          <stop offset="1" stop-color="#FF7A45" stop-opacity="0" />
        </radialGradient>
        <linearGradient :id="ids.ember" x1="0.15" y1="0" x2="0.85" y2="1">
          <stop offset="0" stop-color="#FFC56B" />
          <stop offset="0.48" stop-color="#FF7A45" />
          <stop offset="1" stop-color="#F2386F" />
        </linearGradient>
        <linearGradient :id="ids.rim" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stop-color="#FFFFFF" stop-opacity="0.22" />
          <stop offset="1" stop-color="#FFFFFF" stop-opacity="0.04" />
        </linearGradient>
      </defs>
      <template v-if="variant === 'app'">
        <rect width="128" height="128" rx="29" :fill="`url(#${ids.bg})`" />
        <rect width="128" height="128" rx="29" :fill="`url(#${ids.glow})`" />
        <rect
          x="0.75"
          y="0.75"
          width="126.5"
          height="126.5"
          rx="28.25"
          fill="none"
          :stroke="`url(#${ids.rim})`"
          stroke-width="1.5"
        />
      </template>
      <g
        :fill="`url(#${ids.ember})`"
        :transform="
          variant === 'app'
            ? 'translate(64 64) scale(1.1) translate(-70 -60)'
            : 'translate(64 64) scale(1.55) translate(-70 -57)'
        "
      >
        <rect x="34" y="32" width="14" height="64" rx="7" />
        <path d="M41 32H88L80 46H34V39A7 7 0 0 1 41 32Z" />
        <path d="M34 57H70L63 70H34Z" />
        <circle cx="80" cy="63.5" r="6.5" />
        <path d="M98 14C99 20.6 101.4 23 108 24C101.4 25 99 27.4 98 34C97 27.4 94.6 25 88 24C94.6 23 97 20.6 98 14Z" />
      </g>
    </svg>
    <span v-if="wordmark" class="forgent-wordmark" :style="{ fontSize: wordmarkSize }">Forgent</span>
  </span>
</template>

<script setup lang="ts">
import { computed, useId } from 'vue'

const props = withDefaults(
  defineProps<{
    size?: number
    /** app：带圆角底板的应用图标；glyph：只有字形，适合嵌入文字行 */
    variant?: 'app' | 'glyph'
    wordmark?: boolean
    ariaLabel?: string
  }>(),
  { size: 32, variant: 'app', wordmark: false, ariaLabel: 'Forgent' }
)

// 同一页面会渲染多个 logo，渐变 id 必须唯一，否则后渲染的实例会引用到被隐藏实例的渐变
const uid = useId()
const ids = {
  bg: `fg-bg-${uid}`,
  glow: `fg-glow-${uid}`,
  ember: `fg-ember-${uid}`,
  rim: `fg-rim-${uid}`,
}

const wordmarkSize = computed(() => `${Math.round(props.size * 0.62)}px`)
</script>

<style scoped>
.forgent-logo {
  display: inline-flex;
  align-items: center;
  gap: 0.5em;
  line-height: 1;
  flex-shrink: 0;
}

.forgent-logo svg {
  display: block;
  flex-shrink: 0;
}

.forgent-wordmark {
  font-weight: 650;
  letter-spacing: -0.025em;
  color: var(--fg-text, currentColor);
  white-space: nowrap;
}
</style>
