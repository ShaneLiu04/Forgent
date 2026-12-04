<template>
  <section class="run-result">
    <header class="rr-head">
      <span class="eyebrow">输出</span>
      <span class="fg-meta">
        <template v-if="result.skills?.length">Skills · {{ result.skills.join('、') }} · </template>
        {{ (result.latencyMs / 1000).toFixed(1) }}s
      </span>
    </header>
    <div class="md-body rr-body" v-html="html" />

    <div v-if="result.sources?.length" class="rr-sources">
      <p class="eyebrow">引用来源</p>
      <ul>
        <li v-for="s in result.sources" :key="s.index">
          <span class="rr-idx mono">[{{ s.index }}]</span>
          <div class="rr-src">
            <strong>{{ s.sourceName || '未命名文档' }}</strong>
            <span v-if="s.chapter || s.page" class="fg-meta">
              {{ s.chapter }}<template v-if="s.page"> · p.{{ s.page }}</template>
            </span>
            <p>{{ s.snippet }}</p>
          </div>
        </li>
      </ul>
    </div>

    <footer class="rr-actions">
      <el-button size="small" :icon="CopyDocument" @click="copy">复制</el-button>
      <el-button size="small" :icon="Notebook" :loading="savingNote" @click="saveNote">存为笔记</el-button>
      <el-button size="small" :icon="Files" :loading="savingOutput" @click="saveOutput">存到输出中心</el-button>
    </footer>
  </section>
</template>

<script setup lang="ts">
import { notifySaved } from '@/utils/notify'
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { CopyDocument, Files, Notebook } from '@element-plus/icons-vue'
import { noteApi, outputApi, type StudioRunResult } from '@/api/studio'
import { renderMarkdown } from '@/utils/markdown'

const props = defineProps<{
  result: StudioRunResult
  /** 保存时使用的标题前缀 */
  title: string
  sourceType: string
  sourceId?: number
}>()

const html = computed(() => renderMarkdown(props.result.output))
const savingNote = ref(false)
const savingOutput = ref(false)

function stampedTitle() {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${props.title} · ${d.getMonth() + 1}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`.slice(
    0,
    190
  )
}

function withSources() {
  const sources = props.result.sources || []
  if (!sources.length) return props.result.output
  const refs = sources
    .map((s) => `- [${s.index}] ${s.sourceName || '未命名文档'}${s.page ? ` p.${s.page}` : ''}`)
    .join('\n')
  return `${props.result.output}\n\n---\n**引用来源**\n\n${refs}`
}

async function copy() {
  try {
    await navigator.clipboard.writeText(props.result.output)
    ElMessage.success('已复制')
  } catch {
    ElMessage.warning('浏览器不允许访问剪贴板')
  }
}

async function saveNote() {
  savingNote.value = true
  try {
    const note = await noteApi.create({ title: stampedTitle(), content: withSources() })
    notifySaved('已存为笔记', `/notes/${note.id}`)
  } finally {
    savingNote.value = false
  }
}

async function saveOutput() {
  savingOutput.value = true
  try {
    await outputApi.create({
      title: stampedTitle(),
      outputType: 'report',
      sourceType: props.sourceType,
      sourceId: props.sourceId,
      content: withSources(),
    })
    ElMessage.success('已保存到输出中心')
  } finally {
    savingOutput.value = false
  }
}
</script>

<style scoped>
.run-result {
  border: 1px solid var(--hairline);
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
  overflow: hidden;
  animation: liquid-fade-in-up var(--dur-slow) var(--ease-spring) both;
}

.rr-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 16px;
  border-bottom: 1px solid var(--hairline);
}

.rr-body {
  padding: 16px;
  max-height: 52vh;
  overflow-y: auto;
}

.rr-sources {
  padding: 12px 16px;
  border-top: 1px solid var(--hairline);
}

.rr-sources ul {
  list-style: none;
  margin: 8px 0 0;
  padding: 0;
  display: grid;
  gap: 8px;
}

.rr-sources li {
  display: flex;
  gap: 8px;
  font-size: 12.5px;
}

.rr-idx {
  color: var(--accent);
  flex-shrink: 0;
}

.rr-src strong {
  color: var(--text-primary);
  font-weight: 600;
  margin-right: 6px;
}

.rr-src p {
  margin: 2px 0 0;
  color: var(--text-tertiary);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.rr-actions {
  display: flex;
  gap: 8px;
  padding: 10px 16px;
  border-top: 1px solid var(--hairline);
  background: var(--bg-raised);
}
</style>
