<template>
  <div class="profile-card">
    <div class="card-highlight"></div>
    <div class="card-content">
      <!-- 头像区 -->
      <div class="avatar-section">
        <div class="avatar-wrapper" @click="$emit('edit-avatar')">
          <el-avatar :size="110" :src="avatarSrc" class="user-avatar">
            <span class="avatar-fallback">{{ fallbackChar }}</span>
          </el-avatar>
          <div class="avatar-overlay">
            <el-icon size="20"><Camera /></el-icon>
          </div>
        </div>
        <h3 class="user-name">{{ userInfo?.nickname || userInfo?.username }}</h3>
        <div class="user-role-row">
          <el-tag :type="roleTagType" effect="plain" class="role-tag">{{ roleLabel }}</el-tag>
          <span v-if="userInfo?.phoneVerified" class="verify-badge verified">
            <el-icon><CircleCheck /></el-icon> 手机已验证
          </span>
        </div>
      </div>

      <el-divider class="card-divider" />

      <!-- 统计 -->
      <div class="stats-strip">
        <div v-for="stat in stats" :key="stat.key" class="stat-item">
          <div class="stat-value">{{ stat.value }}</div>
          <div class="stat-label">{{ stat.label }}</div>
        </div>
      </div>

      <el-divider class="card-divider" />

      <!-- 信息列表 -->
      <div class="info-list">
        <div class="info-item">
          <div class="info-icon-wrap">
            <el-icon size="16"><User /></el-icon>
          </div>
          <div class="info-body">
            <div class="info-label">用户名</div>
            <div class="info-value">{{ userInfo?.username }}</div>
          </div>
        </div>
        <div class="info-item">
          <div class="info-icon-wrap">
            <el-icon size="16"><Phone /></el-icon>
          </div>
          <div class="info-body">
            <div class="info-label">手机号</div>
            <div class="info-value">
              {{ maskedPhone }}
              <el-tag v-if="userInfo?.phoneVerified" size="small" type="success" class="bind-tag">已验证</el-tag>
              <el-tag v-else-if="userInfo?.phone" size="small" type="info" class="bind-tag">未验证</el-tag>
              <span v-else class="unbound">未绑定</span>
            </div>
          </div>
        </div>
        <div class="info-item">
          <div class="info-icon-wrap">
            <el-icon size="16"><Message /></el-icon>
          </div>
          <div class="info-body">
            <div class="info-label">邮箱</div>
            <div class="info-value">
              {{ maskedEmail || '未绑定' }}
              <el-tag v-if="userInfo?.emailVerified" size="small" type="success" class="bind-tag">已验证</el-tag>
            </div>
          </div>
        </div>
        <div class="info-item">
          <div class="info-icon-wrap">
            <el-icon size="16"><Calendar /></el-icon>
          </div>
          <div class="info-body">
            <div class="info-label">注册时间</div>
            <div class="info-value">{{ formatDate(userInfo?.createTime) }}</div>
          </div>
        </div>
        <div class="info-item">
          <div class="info-icon-wrap">
            <el-icon size="16"><Clock /></el-icon>
          </div>
          <div class="info-body">
            <div class="info-label">最后登录</div>
            <div class="info-value">{{ formatDate(userInfo?.lastLogin) }}</div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { User, Phone, Message, Calendar, Clock, Camera, CircleCheck } from '@element-plus/icons-vue'
import type { UserInfo } from '@/api/user'

interface Props {
  userInfo: UserInfo | null
  stats: { key: string; label: string; value: string | number }[]
}

const props = defineProps<Props>()
defineEmits<{
  (e: 'edit-avatar'): void
}>()

const avatarSrc = computed(() => props.userInfo?.avatar || '')
const fallbackChar = computed(() =>
  (props.userInfo?.nickname || props.userInfo?.username || 'U').charAt(0).toUpperCase()
)

const roleLabel = computed(() => {
  const role = props.userInfo?.role
  if (role === 'admin') return '管理员'
  if (role === 'user') return '普通用户'
  return role || '用户'
})

const roleTagType = computed(() => {
  const role = props.userInfo?.role
  if (role === 'admin') return 'danger'
  if (role === 'user') return 'info'
  return 'info'
})

const maskedPhone = computed(() => {
  const phone = props.userInfo?.phone
  if (!phone) return ''
  if (phone.length !== 11) return phone
  return phone.replace(/(\d{3})\d{4}(\d{4})/, '$1****$2')
})

const maskedEmail = computed(() => {
  const email = props.userInfo?.email
  if (!email) return ''
  const parts = email.split('@')
  if (parts.length !== 2) return email
  const [name, domain] = parts
  if (!name || !domain) return email
  const masked = name.length > 3 ? name.slice(0, 2) + '***' + name.slice(-1) : name
  return `${masked}@${domain}`
})

const formatDate = (date?: string) => {
  if (!date) return '—'
  const d = new Date(date)
  if (isNaN(d.getTime())) return date
  return d.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}
</script>

<style scoped>
.profile-card {
  position: relative;
  background: var(--glass-bg);
  backdrop-filter: blur(40px) saturate(180%);
  -webkit-backdrop-filter: blur(40px) saturate(180%);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  overflow: hidden;
  transition: all 0.3s ease;
  height: 100%;
}
.profile-card:hover {
  background: var(--glass-bg-hover);
  box-shadow: var(--shadow-md);
}

.card-highlight {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 35%;
  background: linear-gradient(180deg, var(--accent-soft), transparent);
  pointer-events: none;
}

.card-content {
  position: relative;
  z-index: 1;
  padding: 28px;
}

.avatar-section {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  margin-bottom: 20px;
}

.avatar-wrapper {
  position: relative;
  cursor: pointer;
  border-radius: 50%;
  padding: 4px;
  background: var(--brand-gradient);
  transition: transform 0.3s ease;
}
.avatar-wrapper:hover {
  transform: scale(1.03);
}

.user-avatar {
  border: 3px solid var(--bg-void);
  background: var(--bg-surface);
  font-size: 40px;
  font-weight: 600;
  color: var(--text-primary);
}

.avatar-fallback {
  background: var(--brand-gradient);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
}

.avatar-overlay {
  position: absolute;
  inset: 4px;
  border-radius: 50%;
  background: rgba(0, 0, 0, 0.4);
  display: flex;
  align-items: center;
  justify-content: center;
  color: white;
  opacity: 0;
  transition: opacity 0.2s ease;
}
.avatar-wrapper:hover .avatar-overlay {
  opacity: 1;
}

.user-name {
  font-size: 20px;
  font-weight: 700;
  color: var(--text-primary);
  margin-top: 16px;
  letter-spacing: -0.01em;
}

.user-role-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
  flex-wrap: wrap;
  justify-content: center;
}

.role-tag {
  border-radius: var(--radius-pill);
}

.verify-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  color: var(--success);
  background: rgba(48, 209, 88, 0.08);
  border: 1px solid rgba(48, 209, 88, 0.15);
  padding: 2px 8px;
  border-radius: var(--radius-pill);
}

.card-divider {
  margin: 18px 0;
  border-color: var(--glass-border);
}

.stats-strip {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.stat-item {
  text-align: center;
  padding: 12px 6px;
  background: var(--glass-bg-hover);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-md);
  transition: all 0.2s ease;
}
.stat-item:hover {
  background: var(--glass-bg-active);
  transform: translateY(-2px);
}

.stat-value {
  font-size: 18px;
  font-weight: 700;
  color: var(--brand-blue);
  font-family: var(--font-mono);
}

.stat-label {
  font-size: 11px;
  color: var(--text-tertiary);
  margin-top: 4px;
}

.info-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.info-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.info-icon-wrap {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  background: var(--glass-bg-hover);
  border: 1px solid var(--glass-border);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--text-secondary);
  flex-shrink: 0;
}

.info-body {
  flex: 1;
  min-width: 0;
}

.info-label {
  font-size: 12px;
  color: var(--text-tertiary);
  margin-bottom: 2px;
}

.info-value {
  font-size: 14px;
  color: var(--text-primary);
  font-weight: 500;
  word-break: break-all;
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.bind-tag {
  transform: scale(0.9);
  transform-origin: left center;
}

.unbound {
  color: var(--text-tertiary);
  font-size: 13px;
}
</style>
