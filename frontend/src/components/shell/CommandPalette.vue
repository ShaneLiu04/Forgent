<template>
  <Teleport to="body">
    <transition name="palette">
      <div v-if="open" class="palette-overlay" @mousedown.self="close">
        <div class="palette" role="dialog" aria-modal="true" aria-label="命令面板">
          <div class="palette-search">
            <el-icon class="palette-search-icon"><Search /></el-icon>
            <input
              ref="inputRef"
              v-model="query"
              class="palette-input"
              placeholder="搜索页面或执行命令…"
              @keydown.down.prevent="move(1)"
              @keydown.up.prevent="move(-1)"
              @keydown.enter.prevent="run(filtered[activeIndex])"
              @keydown.esc.prevent="close"
            />
            <span class="kbd">Esc</span>
          </div>

          <div ref="listRef" class="palette-list">
            <template v-for="(section, si) in sections" :key="section.label">
              <div class="palette-section">{{ section.label }}</div>
              <button
                v-for="item in section.items"
                :key="item.id"
                class="palette-item"
                :class="{ active: filtered[activeIndex]?.id === item.id }"
                :data-index="indexOf(item)"
                @mousemove="activeIndex = indexOf(item)"
                @click="run(item)"
              >
                <span class="palette-item-icon">
                  <el-icon size="15"><component :is="item.icon" /></el-icon>
                </span>
                <span class="palette-item-label">{{ item.label }}</span>
                <span v-if="item.hint" class="palette-item-hint">{{ item.hint }}</span>
              </button>
              <div v-if="si < sections.length - 1" class="palette-divider"></div>
            </template>
            <div v-if="!filtered.length" class="palette-empty">没有匹配“{{ query }}”的结果</div>
          </div>

          <div class="palette-footer">
            <span><span class="kbd">↑</span><span class="kbd">↓</span> 选择</span>
            <span><span class="kbd">↵</span> 打开</span>
            <span class="palette-footer-brand"><ForgentLogo :size="14" variant="glyph" /> Forgent</span>
          </div>
        </div>
      </div>
    </transition>
  </Teleport>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import ForgentLogo from '@/components/brand/ForgentLogo.vue'

export interface PaletteItem {
  id: string
  label: string
  icon: string
  section: string
  hint?: string
  keywords?: string
  action: () => void
}

const props = defineProps<{ items: PaletteItem[] }>()
const open = defineModel<boolean>('open', { default: false })

const query = ref('')
const activeIndex = ref(0)
const inputRef = ref<HTMLInputElement>()
const listRef = ref<HTMLElement>()

const filtered = computed(() => {
  const q = query.value.trim().toLowerCase()
  if (!q) return props.items
  return props.items.filter((item) => `${item.label} ${item.keywords || ''} ${item.section}`.toLowerCase().includes(q))
})

const sections = computed(() => {
  const map = new Map<string, PaletteItem[]>()
  for (const item of filtered.value) {
    if (!map.has(item.section)) map.set(item.section, [])
    map.get(item.section)!.push(item)
  }
  return [...map.entries()].map(([label, items]) => ({ label, items }))
})

const indexOf = (item: PaletteItem) => filtered.value.findIndex((i) => i.id === item.id)

function move(delta: number) {
  const n = filtered.value.length
  if (!n) return
  activeIndex.value = (activeIndex.value + delta + n) % n
  nextTick(() => {
    listRef.value
      ?.querySelector<HTMLElement>(`[data-index="${activeIndex.value}"]`)
      ?.scrollIntoView({ block: 'nearest' })
  })
}

function run(item?: PaletteItem) {
  if (!item) return
  close()
  item.action()
}

function close() {
  open.value = false
}

watch(query, () => (activeIndex.value = 0))
watch(open, (value) => {
  if (value) {
    query.value = ''
    activeIndex.value = 0
    nextTick(() => inputRef.value?.focus())
  }
})
</script>

<style scoped>
.palette-overlay {
  position: fixed;
  inset: 0;
  z-index: 4000;
  display: flex;
  justify-content: center;
  padding-top: 14vh;
  background: rgba(0, 0, 0, 0.32);
  -webkit-backdrop-filter: blur(4px);
  backdrop-filter: blur(4px);
}

.palette {
  width: min(620px, calc(100vw - 32px));
  max-height: 64vh;
  display: flex;
  flex-direction: column;
  background: var(--bg-elevated);
  -webkit-backdrop-filter: var(--material-blur);
  backdrop-filter: var(--material-blur);
  border: 1px solid var(--glass-border-bright);
  border-radius: var(--radius-xl);
  box-shadow: var(--shadow-lg);
  overflow: hidden;
}

.palette-search {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 16px;
  height: 54px;
  border-bottom: 1px solid var(--hairline);
}

.palette-search-icon {
  color: var(--text-tertiary);
  font-size: 17px;
}

.palette-input {
  flex: 1;
  height: 100%;
  border: none;
  background: transparent;
  font: inherit;
  font-size: 16px;
  color: var(--text-primary);
}

.palette-input::placeholder {
  color: var(--text-quaternary);
}

.palette-list {
  flex: 1;
  overflow-y: auto;
  padding: 6px;
}

.palette-section {
  padding: 10px 10px 4px;
  font-size: 11.5px;
  font-weight: 500;
  color: var(--text-tertiary);
}

.palette-divider {
  height: 1px;
  margin: 6px 8px;
  background: var(--hairline);
}

.palette-item {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 10px;
  height: 38px;
  padding: 0 10px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-secondary);
  font: inherit;
  font-size: 14px;
  text-align: left;
  cursor: pointer;
}

.palette-item.active {
  background: var(--glass-bg-active);
  color: var(--text-primary);
}

.palette-item-icon {
  width: 24px;
  height: 24px;
  display: grid;
  place-items: center;
  border-radius: 6px;
  background: var(--glass-bg-active);
  border: 1px solid var(--hairline);
  color: var(--text-secondary);
}

.palette-item.active .palette-item-icon {
  color: var(--accent);
  border-color: var(--accent-soft-strong);
  background: var(--accent-soft);
}

.palette-item-label {
  flex: 1;
}

.palette-item-hint {
  font-family: var(--font-mono);
  font-size: 11.5px;
  color: var(--text-quaternary);
}

.palette-empty {
  padding: 28px;
  text-align: center;
  color: var(--text-tertiary);
}

.palette-footer {
  display: flex;
  align-items: center;
  gap: 16px;
  height: 38px;
  padding: 0 14px;
  border-top: 1px solid var(--hairline);
  font-size: 12px;
  color: var(--text-tertiary);
}

.palette-footer > span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.palette-footer-brand {
  margin-left: auto;
  font-weight: 600;
}

.palette-enter-active,
.palette-leave-active {
  transition: opacity 0.18s var(--ease-out);
}
.palette-enter-active .palette,
.palette-leave-active .palette {
  transition:
    transform 0.24s var(--ease-spring),
    opacity 0.18s var(--ease-out);
}
.palette-enter-from,
.palette-leave-to {
  opacity: 0;
}
.palette-enter-from .palette,
.palette-leave-to .palette {
  transform: scale(0.97) translateY(-6px);
  opacity: 0;
}
</style>
