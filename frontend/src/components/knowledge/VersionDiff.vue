<template>
  <div class="version-diff">
    <!-- 工具栏 -->
    <div class="diff-toolbar">
      <el-radio-group v-model="viewMode" size="small">
        <el-radio-button label="side">并排对比</el-radio-button>
        <el-radio-button label="inline">行内对比</el-radio-button>
      </el-radio-group>
      <div class="diff-legend">
        <span class="legend-item add"><span class="dot" />新增</span>
        <span class="legend-item remove"><span class="dot" />删除</span>
        <span class="legend-item change"><span class="dot" />修改</span>
      </div>
    </div>

    <!-- 并排对比 -->
    <div v-if="viewMode === 'side'" class="diff-side">
      <div class="diff-header">
        <div class="diff-header-cell">旧版本</div>
        <div class="diff-header-cell">新版本</div>
      </div>
      <div class="diff-body">
        <div v-for="(line, idx) in diffLines" :key="idx" class="diff-row" :class="line.type">
          <div class="diff-line-no">{{ line.oldLineNo > 0 ? line.oldLineNo : '' }}</div>
          <div class="diff-content" :class="{ 'diff-empty': line.type === 'add' }">{{ line.oldContent || '' }}</div>
          <div class="diff-line-no">{{ line.newLineNo > 0 ? line.newLineNo : '' }}</div>
          <div class="diff-content" :class="{ 'diff-empty': line.type === 'remove' }">{{ line.newContent || '' }}</div>
        </div>
      </div>
    </div>

    <!-- 行内对比 -->
    <div v-else class="diff-inline">
      <div class="diff-body">
        <div v-for="(line, idx) in inlineDiffLines" :key="idx" class="diff-row" :class="line.type">
          <div class="diff-line-no">{{ line.lineNo > 0 ? line.lineNo : '' }}</div>
          <div class="diff-marker">{{ line.marker }}</div>
          <div class="diff-content">{{ line.content }}</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'

interface Props {
  oldText?: string
  newText?: string
  oldLabel?: string
  newLabel?: string
}

const props = withDefaults(defineProps<Props>(), {
  oldText: '',
  newText: '',
  oldLabel: '旧版本',
  newLabel: '新版本',
})

const viewMode = ref<'side' | 'inline'>('side')

interface DiffLineEntry {
  type: 'add' | 'remove' | 'equal' | 'change'
  oldLineNo: number
  newLineNo: number
  oldContent: string
  newContent: string
}

interface InlineDiffLine {
  type: 'add' | 'remove' | 'equal' | 'change'
  lineNo: number
  marker: string
  content: string
}

/** 简单 LCS 行级 diff */
function computeDiff(oldText: string, newText: string): DiffLineEntry[] {
  const oldLines = oldText.split('\n')
  const newLines = newText.split('\n')

  const m = oldLines.length
  const n = newLines.length

  // 动态规划表
  const dp: number[][] = Array.from({ length: m + 1 }, () => Array(n + 1).fill(0))
  for (let i = m - 1; i >= 0; i--) {
    for (let j = n - 1; j >= 0; j--) {
      if (oldLines[i] === newLines[j]) {
        dp[i]![j]! = dp[i + 1]![j + 1]! + 1
      } else {
        dp[i]![j]! = Math.max(dp[i + 1]![j]!, dp[i]![j + 1]!)
      }
    }
  }

  const result: DiffLineEntry[] = []
  let i = 0
  let j = 0
  let oldLineNo = 1
  let newLineNo = 1

  while (i < m || j < n) {
    if (i < m && j < n && oldLines[i] === newLines[j]) {
      result.push({
        type: 'equal',
        oldLineNo: oldLineNo++,
        newLineNo: newLineNo++,
        oldContent: oldLines[i]!,
        newContent: newLines[j]!,
      })
      i++
      j++
    } else if (j < n && (i >= m || dp[i]![j + 1]! >= dp[i + 1]![j]!)) {
      result.push({
        type: 'add',
        oldLineNo: 0,
        newLineNo: newLineNo++,
        oldContent: '',
        newContent: newLines[j]!,
      })
      j++
    } else if (i < m) {
      result.push({
        type: 'remove',
        oldLineNo: oldLineNo++,
        newLineNo: 0,
        oldContent: oldLines[i]!,
        newContent: '',
      })
      i++
    }
  }

  // 后处理：将相邻的 remove+add 对标记为 change（更直观）
  for (let k = 0; k < result.length - 1; k++) {
    if (result[k]!.type === 'remove' && result[k + 1]!.type === 'add') {
      result[k]!.type = 'change'
      result[k + 1]!.type = 'change'
    }
  }

  return result
}

const diffLines = computed<DiffLineEntry[]>(() => {
  return computeDiff(props.oldText, props.newText)
})

const inlineDiffLines = computed<InlineDiffLine[]>(() => {
  const lines: InlineDiffLine[] = []
  for (const entry of diffLines.value) {
    if (entry.type === 'equal') {
      lines.push({ type: 'equal', lineNo: entry.newLineNo, marker: ' ', content: entry.newContent })
    } else if (entry.type === 'remove') {
      lines.push({ type: 'remove', lineNo: entry.oldLineNo, marker: '-', content: entry.oldContent })
    } else if (entry.type === 'add') {
      lines.push({ type: 'add', lineNo: entry.newLineNo, marker: '+', content: entry.newContent })
    } else if (entry.type === 'change') {
      if (entry.oldLineNo > 0) {
        lines.push({ type: 'change', lineNo: entry.oldLineNo, marker: '-', content: entry.oldContent })
      } else {
        lines.push({ type: 'change', lineNo: entry.newLineNo, marker: '+', content: entry.newContent })
      }
    }
  }
  return lines
})
</script>

<style scoped>
.version-diff {
  display: flex;
  flex-direction: column;
  gap: 12px;
  background: var(--glass-bg);
  backdrop-filter: blur(20px) saturate(150%);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  overflow: hidden;
}

.diff-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  border-bottom: 1px solid var(--glass-border);
  background: rgba(255, 255, 255, 0.05);
}

.diff-legend {
  display: flex;
  gap: 16px;
  font-size: 12px;
  color: var(--text-secondary);
}

.legend-item {
  display: flex;
  align-items: center;
  gap: 6px;
}

.legend-item .dot {
  width: 10px;
  height: 10px;
  border-radius: 3px;
  display: inline-block;
}

.legend-item.add .dot { background: rgba(48, 209, 88, 0.35); border: 1px solid rgba(48, 209, 88, 0.6); }
.legend-item.remove .dot { background: rgba(255, 69, 58, 0.25); border: 1px solid rgba(255, 69, 58, 0.5); }
.legend-item.change .dot { background: rgba(255, 204, 0, 0.25); border: 1px solid rgba(255, 204, 0, 0.5); }

/* Side-by-side */
.diff-side {
  display: flex;
  flex-direction: column;
}

.diff-header {
  display: grid;
  grid-template-columns: 50px 1fr 50px 1fr;
  background: rgba(255, 255, 255, 0.06);
  border-bottom: 1px solid var(--glass-border);
}

.diff-header-cell {
  padding: 10px 14px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
  text-align: center;
}

.diff-body {
  max-height: 480px;
  overflow-y: auto;
  font-family: var(--font-mono, 'SF Mono', monospace);
  font-size: 13px;
  line-height: 1.6;
}

.diff-row {
  display: grid;
  grid-template-columns: 50px 1fr 50px 1fr;
  min-height: 28px;
  align-items: center;
  transition: background 0.15s ease;
}

.diff-row:hover {
  background: rgba(255, 255, 255, 0.04);
}

.diff-line-no {
  padding: 4px 8px;
  text-align: right;
  color: var(--text-quaternary);
  font-size: 11px;
  user-select: none;
  border-right: 1px solid var(--glass-border);
}

.diff-content {
  padding: 4px 12px;
  color: var(--text-primary);
  white-space: pre-wrap;
  word-break: break-all;
  border-right: 1px solid var(--glass-border);
}

.diff-content:last-child {
  border-right: none;
}

.diff-empty {
  background: repeating-linear-gradient(
    45deg,
    transparent,
    transparent 6px,
    rgba(255, 255, 255, 0.03) 6px,
    rgba(255, 255, 255, 0.03) 12px
  );
}

/* 行类型高亮 */
.diff-row.add .diff-content:nth-child(4) {
  background: rgba(48, 209, 88, 0.1);
}
.diff-row.remove .diff-content:nth-child(2) {
  background: rgba(255, 69, 58, 0.08);
}
.diff-row.change .diff-content {
  background: rgba(255, 204, 0, 0.08);
}

.diff-row.add .diff-line-no:nth-child(3) {
  color: rgba(48, 209, 88, 0.8);
}
.diff-row.remove .diff-line-no:nth-child(1) {
  color: rgba(255, 69, 58, 0.8);
}
.diff-row.change .diff-line-no {
  color: rgba(255, 204, 0, 0.8);
}

/* Inline mode */
.diff-inline .diff-row {
  display: grid;
  grid-template-columns: 50px 28px 1fr;
}

.diff-inline .diff-line-no {
  border-right: 1px solid var(--glass-border);
}

.diff-marker {
  padding: 4px 0;
  text-align: center;
  font-weight: 600;
  font-size: 11px;
  border-right: 1px solid var(--glass-border);
  user-select: none;
}

.diff-inline .diff-content {
  border-right: none;
}

.diff-inline .diff-row.add .diff-marker,
.diff-inline .diff-row.add .diff-content {
  color: rgba(48, 209, 88, 0.9);
  background: rgba(48, 209, 88, 0.08);
}

.diff-inline .diff-row.remove .diff-marker,
.diff-inline .diff-row.remove .diff-content {
  color: rgba(255, 69, 58, 0.9);
  background: rgba(255, 69, 58, 0.06);
}

.diff-inline .diff-row.change .diff-marker,
.diff-inline .diff-row.change .diff-content {
  color: rgba(255, 204, 0, 0.9);
  background: rgba(255, 204, 0, 0.06);
}

/* Scrollbar */
.diff-body::-webkit-scrollbar {
  width: 6px;
}
.diff-body::-webkit-scrollbar-track {
  background: transparent;
}
.diff-body::-webkit-scrollbar-thumb {
  background: var(--glass-border-bright);
  border-radius: 3px;
}
</style>
