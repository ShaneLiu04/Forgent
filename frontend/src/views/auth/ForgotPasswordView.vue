<template>
  <AuthShell title="找回密码" subtitle="通过用户名接收验证码并重置密码">
    <el-steps :active="step" finish-status="success" simple class="forgot-steps">
      <el-step title="验证" />
      <el-step title="重置" />
      <el-step title="完成" />
    </el-steps>

    <el-form
      v-if="step === 0"
      ref="step1Ref"
      :model="form"
      :rules="step1Rules"
      size="large"
      label-position="top"
      hide-required-asterisk
    >
      <el-form-item label="用户名" prop="username">
        <el-input v-model="form.username" placeholder="注册时的用户名" autocomplete="username" />
      </el-form-item>
      <el-form-item label="验证码" prop="code">
        <div class="code-row">
          <el-input v-model="form.code" placeholder="6 位验证码" maxlength="6" />
          <el-button :disabled="!!countdown || !form.username" :loading="sendingCode" @click="sendCode">
            {{ countdown > 0 ? `${countdown}s` : '发送验证码' }}
          </el-button>
        </div>
      </el-form-item>
      <el-button class="auth-submit" type="primary" :loading="loading" @click="verifyCode">下一步</el-button>
    </el-form>

    <el-form
      v-else-if="step === 1"
      ref="step2Ref"
      :model="form"
      :rules="step2Rules"
      size="large"
      label-position="top"
      hide-required-asterisk
    >
      <el-form-item label="新密码" prop="newPassword">
        <el-input
          v-model="form.newPassword"
          type="password"
          placeholder="至少 6 位"
          autocomplete="new-password"
          show-password
        />
      </el-form-item>
      <el-form-item label="确认新密码" prop="confirmPassword">
        <el-input
          v-model="form.confirmPassword"
          type="password"
          placeholder="再次输入新密码"
          autocomplete="new-password"
          show-password
        />
      </el-form-item>
      <el-button class="auth-submit" type="primary" :loading="loading" @click="resetPassword">重置密码</el-button>
    </el-form>

    <div v-else class="done">
      <el-icon size="44" class="done-icon"><CircleCheck /></el-icon>
      <h3>密码已重置</h3>
      <p>所有旧会话已失效，请使用新密码登录。</p>
      <el-button class="auth-submit" type="primary" @click="router.push('/login')">前往登录</el-button>
    </div>

    <template #footer><router-link to="/login">← 返回登录</router-link></template>
  </AuthShell>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { CircleCheck } from '@element-plus/icons-vue'
import { userApi } from '@/api/user'
import AuthShell from '@/components/shell/AuthShell.vue'

const router = useRouter()
const step = ref(0)
const loading = ref(false)
const sendingCode = ref(false)
const countdown = ref(0)

const step1Ref = ref<FormInstance>()
const step2Ref = ref<FormInstance>()

const form = reactive({ username: '', code: '', newPassword: '', confirmPassword: '' })

const step1Rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 20, message: '用户名长度3-20位', trigger: 'blur' },
  ],
  code: [
    { required: true, message: '请输入验证码', trigger: 'blur' },
    { len: 6, message: '验证码为6位', trigger: 'blur' },
  ],
}
const step2Rules: FormRules = {
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, message: '至少6位', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请确认密码', trigger: 'blur' },
    {
      validator: (_: any, v: string, cb: Function) => (v !== form.newPassword ? cb(new Error('两次密码不一致')) : cb()),
      trigger: 'blur',
    },
  ],
}

const sendCode = async () => {
  if (!form.username || form.username.length < 3) {
    ElMessage.warning('请先输入正确的用户名')
    return
  }
  sendingCode.value = true
  try {
    await userApi.sendResetCode(form.username)
    ElMessage.success('验证码已发送')
    countdown.value = 60
    const timer = setInterval(() => {
      countdown.value--
      if (countdown.value <= 0) clearInterval(timer)
    }, 1000)
  } catch {
    /* handled */
  } finally {
    sendingCode.value = false
  }
}

const verifyCode = async () => {
  const valid = await step1Ref.value?.validate().catch(() => false)
  if (!valid) return
  step.value = 1
}

const resetPassword = async () => {
  const valid = await step2Ref.value?.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    await userApi.resetPassword({ username: form.username, code: form.code, newPassword: form.newPassword })
    step.value = 2
  } catch {
    /* handled */
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.forgot-steps {
  margin-bottom: 22px;
}

.code-row {
  width: 100%;
  display: flex;
  gap: 8px;
}

.code-row .el-button {
  width: 112px;
  flex-shrink: 0;
}

.done {
  text-align: center;
  padding: 8px 0 0;
}

.done-icon {
  color: var(--success);
}

.done h3 {
  margin: 12px 0 6px;
  font-size: 18px;
  color: var(--text-primary);
}

.done p {
  margin: 0 0 22px;
  font-size: 14px;
  color: var(--text-secondary);
}
</style>
