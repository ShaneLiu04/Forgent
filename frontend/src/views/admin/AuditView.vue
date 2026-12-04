<template>
  <div class="audit-view page-container">
    <!-- 页头 -->
    <div class="page-header">
      <div>
        <h2 class="page-h2">审计 <span class="gradient-text">中心</span></h2>
        <p class="page-desc">查询对话消息、反馈与兜底命中情况，支持 CSV / JSON 导出</p>
      </div>
      <div class="header-actions">
        <el-button type="primary" :icon="Download" size="small" @click="exportMessages('csv')"> 导出 CSV </el-button>
        <el-button :icon="Download" size="small" @click="exportMessages('json')"> 导出 JSON </el-button>
      </div>
    </div>

    <!-- 搜索栏 -->
    <div class="filter-bar glass-surface">
      <el-date-picker
        v-model="filters.dateRange"
        type="datetimerange"
        range-separator="至"
        start-placeholder="开始时间"
        end-placeholder="结束时间"
        value-format="YYYY-MM-DD HH:mm:ss"
        class="filter-date"
      />
      <el-input v-model="filters.userId" placeholder="User ID" clearable class="filter-input" />
      <el-input v-model="filters.conversationId" placeholder="Conversation ID" clearable class="filter-input" />
      <el-select v-model="filters.feedback" placeholder="反馈" clearable class="filter-select">
        <el-option value="" label="全部" />
        <el-option value="1" label="👍 点赞" />
        <el-option value="-1" label="👎 点踩" />
      </el-select>
      <el-input v-model="filters.keyword" placeholder="关键词" clearable class="filter-input">
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
      <el-checkbox v-model="filters.fallbackOnly" class="fallback-check">仅兜底</el-checkbox>
      <el-button type="primary" :icon="Search" :loading="loading" @click="handleSearch">查询</el-button>
    </div>

    <!-- 表格 -->
    <div v-loading="loading" class="table-wrap">
      <el-table :data="messages" class="glass-table" height="100%">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="conversationId" label="会话 ID" width="110" />
        <el-table-column prop="userId" label="用户 ID" width="110" />
        <el-table-column prop="role" label="角色" width="90" />
        <el-table-column prop="contentPreview" label="内容预览" min-width="220" show-overflow-tooltip />
        <el-table-column prop="sourcesCount" label="来源数" width="90" />
        <el-table-column label="兜底" width="80">
          <template #default="{ row }">
            <el-tag v-if="row.isFallback" type="warning" size="small">兜底</el-tag>
            <span v-else class="text-muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="反馈" width="90">
          <template #default="{ row }">
            <span v-if="row.feedback === 1" class="feedback-like">👍</span>
            <span v-else-if="row.feedback === -1" class="feedback-dislike">👎</span>
            <span v-else class="text-muted">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="responseTime" label="响应时间 (ms)" width="130" />
        <el-table-column prop="createTime" label="创建时间" width="170" />
      </el-table>
    </div>

    <!-- 分页 -->
    <el-pagination
      v-model:current-page="pagination.page"
      v-model:page-size="pagination.size"
      :total="pagination.total"
      :page-sizes="[20, 50, 100]"
      layout="total, sizes, prev, pager, next"
      class="pagination"
      @current-change="handleSearch"
      @size-change="handleSearch"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { Search, Download } from '@element-plus/icons-vue'
import { auditApi, type AuditMessage } from '@/api/audit'

const loading = ref(false)
const messages = ref<AuditMessage[]>([])

const filters = reactive({
  dateRange: [] as string[],
  userId: '',
  conversationId: '',
  feedback: '' as '' | '1' | '-1',
  fallbackOnly: false,
  keyword: '',
})

const pagination = reactive({
  page: 1,
  size: 20,
  total: 0,
})

const buildParams = () => {
  const params: Record<string, string | number> = {
    page: pagination.page,
    size: pagination.size,
  }
  if (filters.dateRange && filters.dateRange.length === 2) {
    params.startTime = filters.dateRange[0]!
    params.endTime = filters.dateRange[1]!
  }
  if (filters.userId) params.userId = filters.userId
  if (filters.conversationId) params.conversationId = filters.conversationId
  if (filters.feedback) params.feedback = Number(filters.feedback)
  if (filters.fallbackOnly) params.fallbackOnly = 1
  if (filters.keyword) params.keyword = filters.keyword
  return params
}

const handleSearch = async () => {
  loading.value = true
  try {
    const res = await auditApi.queryMessages(buildParams())
    messages.value = res?.records || []
    pagination.total = res?.total || 0
  } finally {
    loading.value = false
  }
}

const exportMessages = async (format: 'csv' | 'json') => {
  try {
    const blob = await auditApi.exportMessages({ format, filters: buildParams() })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `audit-messages-${format}-${Date.now()}.${format}`
    document.body.appendChild(a)
    a.click()
    document.body.removeChild(a)
    URL.revokeObjectURL(url)
    ElMessage.success('导出成功')
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '导出失败')
  }
}

onMounted(handleSearch)
</script>

<style scoped>
.audit-view {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
}

.page-h2 {
  font-size: var(--text-headline);
  font-weight: var(--weight-semibold);
  color: var(--text-primary);
  margin-bottom: 6px;
}

.page-desc {
  font-size: var(--text-caption);
  color: var(--text-tertiary);
}

.header-actions {
  display: flex;
  gap: var(--space-sm);
}

.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-md);
  border-radius: var(--radius-md);
  background: var(--glass-bg);
  border: 1px solid var(--glass-border);
  backdrop-filter: blur(20px) saturate(140%);
}

.filter-date {
  width: 360px;
}

.filter-input {
  width: 170px;
}

.filter-select {
  width: 130px;
}

.fallback-check {
  color: var(--text-secondary);
  margin-left: var(--space-sm);
}

.table-wrap {
  flex: 1;
  min-height: 200px;
  overflow: hidden;
}

.glass-table {
  background: transparent;
}

.pagination {
  justify-content: flex-end;
}

.text-muted {
  color: var(--text-quaternary);
}

.feedback-like {
  color: var(--success);
}

.feedback-dislike {
  color: var(--danger);
}
</style>
