<template>
  <div class="form-section">
    <div class="section-header">
      <h3 class="section-title">安全设置</h3>
      <p class="section-desc">定期更换密码并查看最近的登录活动，有助于保护账号安全</p>
    </div>

    <el-form
      ref="pwdFormRef"
      :model="pwdForm"
      :rules="pwdRules"
      label-width="110px"
      size="large"
      class="profile-form"
      @submit.prevent
    >
      <el-form-item label="当前密码" prop="oldPassword">
        <el-input v-model="pwdForm.oldPassword" type="password" placeholder="请输入当前密码" show-password />
      </el-form-item>
      <el-form-item label="新密码" prop="newPassword">
        <el-input v-model="pwdForm.newPassword" type="password" placeholder="请输入新密码（6-32位）" show-password />
      </el-form-item>
      <el-form-item label="确认新密码" prop="confirmPassword">
        <el-input v-model="pwdForm.confirmPassword" type="password" placeholder="请再次输入新密码" show-password />
      </el-form-item>
      <el-form-item class="form-actions">
        <el-button :disabled="pwdLoading" @click="resetPwd">重置</el-button>
        <el-button type="primary" :loading="pwdLoading" @click="changePassword">修改密码</el-button>
      </el-form-item>
    </el-form>

    <el-divider class="section-divider" />

    <div class="logs-header">
      <h4 class="logs-title">最近登录活动</h4>
      <el-button link type="primary" :loading="logsLoading" @click="loadLoginLogs">
        <el-icon><Refresh /></el-icon> 刷新
      </el-button>
    </div>

    <div v-if="logsLoading && logs.length === 0" class="logs-empty">
      <el-skeleton :rows="3" animated />
    </div>
    <div v-else-if="logs.length === 0" class="logs-empty">
      <el-icon size="32" color="var(--text-quaternary)"><Clock /></el-icon>
      <p>暂无登录记录</p>
    </div>
    <div v-else class="logs-timeline">
      <div v-for="log in logs" :key="log.id" class="log-item">
        <div class="log-dot" :class="log.status === 1 ? 'success' : 'fail'" />
        <div class="log-body">
          <div class="log-meta">
            <span class="log-ip">{{ log.ip || '未知 IP' }}</span>
            <el-tag size="small" :type="log.status === 1 ? 'success' : 'danger'" effect="plain">
              {{ log.status === 1 ? '成功' : '失败' }}
            </el-tag>
          </div>
          <div class="log-ua" :title="log.userAgent">{{ log.userAgent || '未知设备' }}</div>
          <div class="log-time">{{ formatTime(log.loginTime) }}</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Clock, Refresh } from '@element-plus/icons-vue'
import { userApi, type LoginLog } from '@/api/user'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()

const pwdFormRef = ref<FormInstance>()
const pwdLoading = ref(false)
const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: '',
})

const pwdRules: FormRules = {
  oldPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度为6-32位', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_: any, value: string, callback: Function) => {
        if (value !== pwdForm.newPassword) callback(new Error('两次输入的密码不一致'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
}

const resetPwd = () => {
  pwdFormRef.value?.resetFields()
}

const changePassword = async () => {
  if (!pwdFormRef.value) return
  await pwdFormRef.value.validate()
  pwdLoading.value = true
  try {
    await userApi.changePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword,
    })
    ElMessage.success('密码修改成功，请重新登录')
    resetPwd()
    setTimeout(() => {
      userStore.logout()
      router.push('/login')
    }, 1500)
  } finally {
    pwdLoading.value = false
  }
}

const logs = ref<LoginLog[]>([])
const logsLoading = ref(false)

const loadLoginLogs = async () => {
  logsLoading.value = true
  try {
    const res = await userApi.listLoginLogs({ current: 1, size: 10 })
    logs.value = res.records || []
  } finally {
    logsLoading.value = false
  }
}

onMounted(loadLoginLogs)

const formatTime = (time?: string) => {
  if (!time) return '—'
  const d = new Date(time)
  if (isNaN(d.getTime())) return time
  return d.toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}
</script>

<style scoped>
.form-section {
  padding: 28px;
}

.section-header {
  margin-bottom: 24px;
}
.section-title {
  font-size: 20px;
  font-weight: 700;
  color: var(--text-primary);
  margin-bottom: 6px;
}
.section-desc {
  font-size: 13px;
  color: var(--text-tertiary);
}

.form-actions :deep(.el-form-item__content) {
  justify-content: flex-end;
  gap: 12px;
}

.section-divider {
  margin: 28px 0;
  border-color: var(--glass-border);
}

.logs-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}
.logs-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}

.logs-empty {
  padding: 24px;
  text-align: center;
  color: var(--text-tertiary);
  background: var(--glass-bg);
  border: 1px dashed var(--glass-border);
  border-radius: var(--radius-md);
}
.logs-empty p {
  margin-top: 8px;
  font-size: 13px;
}

.logs-timeline {
  display: flex;
  flex-direction: column;
  gap: 0;
}

.log-item {
  display: flex;
  gap: 14px;
  padding: 16px 0;
  position: relative;
}
.log-item:not(:last-child) {
  border-bottom: 1px solid var(--glass-border);
}

.log-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  margin-top: 6px;
  flex-shrink: 0;
  box-shadow: 0 0 8px currentColor;
}
.log-dot.success {
  background: var(--success);
  color: var(--success);
}
.log-dot.fail {
  background: var(--danger);
  color: var(--danger);
}

.log-body {
  flex: 1;
  min-width: 0;
}
.log-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 4px;
}
.log-ip {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  font-family: var(--font-mono);
}
.log-ua {
  font-size: 12px;
  color: var(--text-tertiary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  margin-bottom: 4px;
}
.log-time {
  font-size: 12px;
  color: var(--text-quaternary);
}
</style>
