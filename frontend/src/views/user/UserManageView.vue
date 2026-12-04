<template>
  <div class="user-manage-page">
    <!-- 搜索栏 -->
    <el-card class="search-card glass-card">
      <el-row :gutter="16" align="middle">
        <el-col :span="8">
          <el-input
            v-model="keyword"
            placeholder="搜索用户名、昵称、手机号"
            :prefix-icon="Search"
            clearable
            class="glass-input"
            @change="loadUsers"
          />
        </el-col>
        <el-col :span="4">
          <el-select v-model="roleFilter" placeholder="全部角色" clearable class="glass-select" @change="loadUsers">
            <el-option label="管理员" value="admin" />
            <el-option label="普通用户" value="user" />
          </el-select>
        </el-col>
        <el-col :span="4">
          <el-button type="primary" :icon="Refresh" @click="loadUsers">刷新</el-button>
        </el-col>
        <el-col :span="8" style="text-align: right">
          <el-statistic title="用户总数" :value="total" class="glass-statistic" />
        </el-col>
      </el-row>
    </el-card>

    <!-- 用户列表 -->
    <el-card class="table-card glass-card">
      <el-table v-loading="loading" :data="users" row-key="id" style="width: 100%" class="glass-table">
        <el-table-column label="用户" min-width="180">
          <template #default="{ row }">
            <div class="user-cell">
              <el-avatar :size="36" :src="row.avatar" class="user-avatar-glow">
                {{ row.nickname?.charAt(0) }}
              </el-avatar>
              <div class="user-cell-info">
                <div class="cell-name">{{ row.nickname || row.username }}</div>
                <div class="cell-username">@{{ row.username }}</div>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="phone" label="手机号" width="140">
          <template #default="{ row }">
            {{ row.phone || '-' }}
          </template>
        </el-table-column>

        <el-table-column label="角色" width="120">
          <template #default="{ row }">
            <el-tag :type="getRoleType(row.role)" class="role-tag-glass">{{ getRoleLabel(row.role) }}</el-tag>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-switch
              :model-value="row.status === 1"
              class="glass-switch"
              @change="(val: string | number | boolean) => toggleStatus(row, val as boolean)"
            />
          </template>
        </el-table-column>

        <el-table-column prop="lastLogin" label="最后登录" width="160">
          <template #default="{ row }">
            {{ row.lastLogin ? formatDate(row.lastLogin) : '未登录' }}
          </template>
        </el-table-column>

        <el-table-column prop="createTime" label="注册时间" width="160">
          <template #default="{ row }">
            {{ formatDate(row.createTime) }}
          </template>
        </el-table-column>

        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="primary" text class="action-link" @click="openRoleDialog(row)"
              >调整角色</el-button
            >
            <el-button
              v-if="row.status === 1 && row.role !== 'admin'"
              size="small"
              type="danger"
              text
              class="action-link-danger"
              @click="disableUser(row)"
              >禁用</el-button
            >
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-wrap">
        <el-pagination
          v-model:current-page="current"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          class="glass-pagination"
          @change="loadUsers"
        />
      </div>
    </el-card>

    <!-- 调整角色弹窗 -->
    <el-dialog v-model="roleDialogVisible" title="调整用户角色" width="400px" class="glass-dialog" align-center>
      <el-form :model="roleForm" label-width="80px">
        <el-form-item label="用户">
          <span class="form-text">{{ roleForm.username }}</span>
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="roleForm.role" style="width: 100%" class="glass-select">
            <el-option label="管理员" value="admin" />
            <el-option label="普通用户" value="user" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button class="glass-btn-text" @click="roleDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveRole">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Refresh } from '@element-plus/icons-vue'
import { userApi, type UserInfo } from '@/api/user'

const loading = ref(false)
const users = ref<UserInfo[]>([])
const total = ref(0)
const current = ref(1)
const pageSize = ref(10)
const keyword = ref('')
const roleFilter = ref('')

const roleDialogVisible = ref(false)
const roleForm = reactive({ id: 0, username: '', role: '' })

const loadUsers = async () => {
  loading.value = true
  try {
    const result = await userApi.listUsers({
      current: current.value,
      size: pageSize.value,
      keyword: keyword.value || undefined,
    })
    users.value = result.records
    total.value = result.total
  } finally {
    loading.value = false
  }
}

onMounted(loadUsers)

const getRoleType = (role: string): 'danger' | 'info' => {
  return role === 'admin' ? 'danger' : 'info'
}

const getRoleLabel = (role: string) => {
  const map: Record<string, string> = { admin: '管理员', user: '用户' }
  return map[role] || role
}

const formatDate = (dateStr: string) => {
  return new Date(dateStr).toLocaleDateString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}

const toggleStatus = async (row: UserInfo, val: boolean) => {
  try {
    await userApi.updateUserStatus(row.id, val ? 1 : 0)
    row.status = val ? 1 : 0
    ElMessage.success(`已${val ? '启用' : '禁用'}用户 ${row.username}`)
  } catch {
    // 错误已在 request.ts 中统一处理
  }
}

const disableUser = async (row: UserInfo) => {
  await ElMessageBox.confirm(`确认禁用用户 ${row.username}？`, '警告', { type: 'warning' })
  await toggleStatus(row, false)
}

const openRoleDialog = (row: UserInfo) => {
  roleForm.id = row.id
  roleForm.username = row.username
  roleForm.role = row.role
  roleDialogVisible.value = true
}

const saveRole = async () => {
  try {
    await userApi.updateUserRole(roleForm.id, roleForm.role)
    ElMessage.success('角色更新成功')
    roleDialogVisible.value = false
    loadUsers()
  } catch {
    // 错误已在 request.ts 中统一处理
  }
}
</script>

<style scoped>
/* ===== 页面布局 ===== */
.user-manage-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
  height: 100%;
  overflow-y: auto;
  padding: var(--space-lg);
  background: var(--bg-deep);
}

/* ===== 玻璃卡片 ===== */
.glass-card {
  background: var(--glass-bg) !important;
  backdrop-filter: blur(30px) saturate(160%) !important;
  -webkit-backdrop-filter: blur(30px) saturate(160%) !important;
  border: 1px solid var(--glass-border) !important;
  border-radius: var(--radius-lg) !important;
  box-shadow: var(--shadow-sm) !important;
  transition: all 0.4s var(--ease-spring);
  overflow: hidden;
  position: relative;
}

.glass-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 40%;
  border-radius: var(--radius-lg) var(--radius-lg) 0 0;
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.06) 0%, transparent 100%);
  pointer-events: none;
  z-index: 1;
}

.glass-card :deep(.el-card__body) {
  position: relative;
  z-index: 2;
  padding: var(--space-lg);
}

/* ===== 玻璃输入框 ===== */
.glass-input :deep(.el-input__wrapper) {
  background: var(--glass-bg) !important;
  backdrop-filter: blur(20px) saturate(140%) !important;
  box-shadow: 0 0 0 1px var(--glass-border) !important;
  border-radius: var(--radius-md) !important;
  padding: 4px 16px !important;
  transition: all 0.3s ease !important;
}

.glass-input :deep(.el-input__wrapper.is-focus) {
  box-shadow:
    0 0 0 2px rgba(0, 122, 255, 0.2),
    0 0 0 1px var(--brand-blue) !important;
  background: var(--glass-bg-active) !important;
}

.glass-input :deep(.el-input__inner) {
  color: var(--text-primary) !important;
}

.glass-input :deep(.el-input__inner::placeholder) {
  color: var(--text-quaternary) !important;
}

/* ===== 统计数字 ===== */
.glass-statistic :deep(.el-statistic__head) {
  color: var(--text-tertiary) !important;
  font-size: 12px;
  font-weight: 500;
}

.glass-statistic :deep(.el-statistic__number) {
  color: var(--text-primary) !important;
  font-weight: 700;
  font-size: 24px;
  letter-spacing: -0.02em;
}

.glass-statistic :deep(.el-statistic__content) {
  text-shadow: 0 0 20px rgba(10, 132, 255, 0.2);
}

/* ===== 暗色表格 ===== */
.glass-table :deep(.el-table__inner-wrapper) {
  background: transparent !important;
}

.glass-table :deep(.el-table__header-wrapper) {
  background: var(--bg-hover) !important;
  border-radius: var(--radius-sm) var(--radius-sm) 0 0;
}

.glass-table :deep(.el-table__header th) {
  background: transparent !important;
  color: var(--text-primary) !important;
  font-weight: 700;
  font-size: 12px;
  letter-spacing: 0.03em;
  border-bottom: 1px solid var(--glass-border) !important;
  padding: 14px 16px !important;
}

.glass-table :deep(.el-table__row) {
  background: transparent !important;
  transition: all 0.25s ease;
}

.glass-table :deep(.el-table__row:hover) {
  background: var(--glass-bg-hover) !important;
  box-shadow:
    inset 0 0 0 1px var(--glass-border-bright),
    0 0 20px rgba(10, 132, 255, 0.06);
  transform: translateX(2px);
}

.glass-table :deep(.el-table__cell) {
  background: transparent !important;
  color: var(--text-primary) !important;
  border-bottom: 1px solid var(--glass-border) !important;
  padding: 14px 16px !important;
  font-size: 13px;
  font-weight: 500;
}

.glass-table :deep(.el-table__row:hover .el-table__cell) {
  color: var(--text-primary) !important;
}

/* ===== 用户单元格 ===== */
.user-cell {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
}

.user-avatar-glow {
  background: var(--brand-gradient);
  box-shadow: 0 2px 12px var(--accent-soft);
  font-weight: 600;
  color: var(--text-primary);
  border: 1.5px solid var(--glass-border-bright);
}

.cell-name {
  font-weight: 600;
  font-size: 14px;
  color: var(--text-primary);
  letter-spacing: -0.01em;
}

.cell-username {
  font-size: 12px;
  color: var(--text-tertiary);
  font-family: var(--font-mono);
  letter-spacing: 0.02em;
}

/* ===== 角色标签 ===== */
.role-tag-glass {
  border-radius: var(--radius-pill);
  font-weight: 500;
  font-size: 12px;
  padding: 2px 10px;
  backdrop-filter: blur(8px) saturate(140%);
  transition: all 0.2s ease;
}

.role-tag-glass:hover {
  transform: scale(1.05);
}

/* ===== 操作链接 ===== */
.action-link {
  color: var(--brand-blue) !important;
  font-weight: 500;
  transition: all 0.2s ease;
}

.action-link:hover {
  color: var(--brand-teal) !important;
  transform: translateY(-1px);
}

.action-link-danger {
  color: var(--danger) !important;
  font-weight: 500;
  transition: all 0.2s ease;
}

.action-link-danger:hover {
  color: #ff6b6b !important;
  transform: translateY(-1px);
}

/* ===== 分页 ===== */
.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--space-md);
  padding-top: var(--space-md);
  border-top: 1px solid var(--glass-border);
}

.glass-pagination :deep(.btn-prev),
.glass-pagination :deep(.btn-next),
.glass-pagination :deep(.number) {
  background: var(--glass-bg) !important;
  border: 1px solid var(--glass-border) !important;
  color: var(--text-secondary) !important;
  border-radius: var(--radius-sm) !important;
  transition: all 0.2s ease;
}

.glass-pagination :deep(.number:hover),
.glass-pagination :deep(.btn-prev:hover),
.glass-pagination :deep(.btn-next:hover) {
  background: var(--glass-bg-hover) !important;
  color: var(--text-primary) !important;
  border-color: var(--glass-border-bright) !important;
  transform: translateY(-1px);
}

.glass-pagination :deep(.number.is-active) {
  background: var(--brand-blue) !important;
  border-color: var(--brand-blue) !important;
  color: white !important;
  box-shadow: 0 4px 16px rgba(10, 132, 255, 0.35);
}

.glass-pagination :deep(.el-pagination__sizes .el-input__wrapper) {
  background: var(--glass-bg) !important;
  border: 1px solid var(--glass-border) !important;
  border-radius: var(--radius-sm) !important;
}

.glass-pagination :deep(.el-pagination__total) {
  color: var(--text-tertiary) !important;
}

/* ===== 玻璃弹窗 ===== */
.glass-dialog :deep(.el-dialog) {
  background: var(--bg-elevated) !important;
  backdrop-filter: blur(60px) saturate(200%) !important;
  border: 1px solid var(--glass-border) !important;
  border-radius: var(--radius-xl) !important;
  box-shadow: var(--shadow-lg) !important;
}

.glass-dialog :deep(.el-dialog__header) {
  color: var(--text-primary) !important;
  font-weight: 600;
  font-size: 16px;
  padding-bottom: var(--space-md);
  border-bottom: 1px solid var(--glass-border);
  margin-right: 0;
}

.glass-dialog :deep(.el-dialog__body) {
  color: var(--text-secondary) !important;
  padding: var(--space-lg) var(--space-xl);
}

.glass-dialog :deep(.el-dialog__footer) {
  border-top: 1px solid var(--glass-border);
  padding: var(--space-md) var(--space-xl);
}

.form-text {
  color: var(--text-primary);
  font-weight: 500;
  font-size: 14px;
}

.glass-btn-text {
  color: var(--text-secondary) !important;
  border-radius: var(--radius-pill) !important;
  transition: all 0.2s ease;
}

.glass-btn-text:hover {
  color: var(--text-primary) !important;
  background: var(--glass-bg-hover) !important;
}

</style>
