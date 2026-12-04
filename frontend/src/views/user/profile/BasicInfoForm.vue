<template>
  <div class="form-section">
    <div class="section-header">
      <h3 class="section-title">基本信息</h3>
      <p class="section-desc">更新您的昵称与联系方式</p>
    </div>

    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" size="large" class="profile-form">
      <el-form-item label="用户名">
        <el-input v-model="form.username" disabled class="disabled-input" />
      </el-form-item>

      <el-form-item label="昵称" prop="nickname">
        <el-input v-model="form.nickname" placeholder="请输入昵称" maxlength="50" />
      </el-form-item>

      <el-form-item label="手机号" prop="phone">
        <div class="bind-row">
          <el-input
            v-model="form.phone"
            placeholder="请输入手机号"
            maxlength="11"
            :disabled="isPhoneVerified"
            class="bind-input"
          />
          <el-button
            v-if="!isPhoneVerified"
            type="primary"
            :disabled="!canSendPhoneCode || phoneCountdown > 0"
            :loading="sendingPhone"
            @click="sendPhoneCode"
          >
            {{ phoneCountdown > 0 ? `${phoneCountdown}s` : '发送验证码' }}
          </el-button>
          <el-tag v-else type="success" effect="light">已验证</el-tag>
        </div>
      </el-form-item>

      <el-form-item v-if="!isPhoneVerified && form.phone" label=" " class="code-item">
        <el-input v-model="form.phoneCode" placeholder="请输入6位验证码" maxlength="6">
          <template #append>
            <el-button type="primary" :loading="bindingPhone" @click="confirmBindPhone">绑定</el-button>
          </template>
        </el-input>
      </el-form-item>

      <el-form-item label="邮箱" prop="email">
        <div class="bind-row">
          <el-input v-model="form.email" placeholder="请输入邮箱" :disabled="isEmailVerified" class="bind-input" />
          <el-button
            v-if="!isEmailVerified"
            type="primary"
            :disabled="!canSendEmailCode || emailCountdown > 0"
            :loading="sendingEmail"
            @click="sendEmailCode"
          >
            {{ emailCountdown > 0 ? `${emailCountdown}s` : '发送验证码' }}
          </el-button>
          <el-tag v-else type="success" effect="light">已验证</el-tag>
        </div>
      </el-form-item>

      <el-form-item v-if="!isEmailVerified && form.email" label=" " class="code-item">
        <el-input v-model="form.emailCode" placeholder="请输入6位验证码" maxlength="6">
          <template #append>
            <el-button type="primary" :loading="bindingEmail" @click="confirmBindEmail">绑定</el-button>
          </template>
        </el-input>
      </el-form-item>

      <el-form-item class="form-actions">
        <el-button :disabled="loading" @click="resetForm">重置</el-button>
        <el-button type="primary" :loading="loading" @click="saveBasicInfo">保存修改</el-button>
      </el-form-item>
    </el-form>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, computed, watch } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { userApi, type UserInfo } from '@/api/user'

interface Props {
  userInfo: UserInfo | null
}

const props = defineProps<Props>()
const emit = defineEmits<{
  (e: 'saved'): void
  (e: 'dirty-change', dirty: boolean): void
}>()

const formRef = ref<FormInstance>()
const loading = ref(false)
const sendingPhone = ref(false)
const bindingPhone = ref(false)
const sendingEmail = ref(false)
const bindingEmail = ref(false)
const phoneCountdown = ref(0)
const emailCountdown = ref(0)

const form = reactive({
  username: '',
  nickname: '',
  phone: '',
  phoneCode: '',
  email: '',
  emailCode: '',
})

const isPhoneVerified = computed(() => props.userInfo?.phoneVerified === 1)
const isEmailVerified = computed(() => props.userInfo?.emailVerified === 1)

const canSendPhoneCode = computed(() => /^1[3-9]\d{9}$/.test(form.phone))
const canSendEmailCode = computed(() => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email))

const rules: FormRules = {
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  phone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
}

const initForm = () => {
  form.username = props.userInfo?.username || ''
  form.nickname = props.userInfo?.nickname || ''
  form.phone = props.userInfo?.phone || ''
  form.email = props.userInfo?.email || ''
  form.phoneCode = ''
  form.emailCode = ''
}

watch(() => props.userInfo, initForm, { immediate: true })

const resetForm = () => {
  formRef.value?.resetFields()
  initForm()
}

const startCountdown = (type: 'phone' | 'email') => {
  const target = type === 'phone' ? phoneCountdown : emailCountdown
  target.value = 60
  const timer = setInterval(() => {
    target.value--
    if (target.value <= 0) clearInterval(timer)
  }, 1000)
}

const sendPhoneCode = async () => {
  if (!canSendPhoneCode.value) return
  sendingPhone.value = true
  try {
    await userApi.sendBindCode(form.phone, 'phone')
    ElMessage.success('验证码已发送（请查看控制台/日志）')
    startCountdown('phone')
  } finally {
    sendingPhone.value = false
  }
}

const sendEmailCode = async () => {
  if (!canSendEmailCode.value) return
  sendingEmail.value = true
  try {
    await userApi.sendBindCode(form.email, 'email')
    ElMessage.success('验证码已发送（请查看控制台/日志）')
    startCountdown('email')
  } finally {
    sendingEmail.value = false
  }
}

const confirmBindPhone = async () => {
  if (!/^\d{6}$/.test(form.phoneCode)) {
    ElMessage.warning('请输入6位验证码')
    return
  }
  bindingPhone.value = true
  try {
    await userApi.bindPhone({ phone: form.phone, code: form.phoneCode })
    ElMessage.success('手机号绑定成功')
    emit('saved')
  } finally {
    bindingPhone.value = false
  }
}

const confirmBindEmail = async () => {
  if (!/^\d{6}$/.test(form.emailCode)) {
    ElMessage.warning('请输入6位验证码')
    return
  }
  bindingEmail.value = true
  try {
    await userApi.bindEmail({ email: form.email, code: form.emailCode })
    ElMessage.success('邮箱绑定成功')
    emit('saved')
  } finally {
    bindingEmail.value = false
  }
}

const saveBasicInfo = async () => {
  if (!formRef.value) return
  await formRef.value.validate()
  loading.value = true
  try {
    await userApi.updateUserInfo({
      nickname: form.nickname,
      phone: form.phone,
      email: form.email,
    })
    ElMessage.success('基本信息保存成功')
    emit('saved')
  } finally {
    loading.value = false
  }
}

const isDirty = computed(() => {
  return (
    form.nickname !== (props.userInfo?.nickname || '') ||
    form.phone !== (props.userInfo?.phone || '') ||
    form.email !== (props.userInfo?.email || '')
  )
})

watch(isDirty, (v) => emit('dirty-change', v))

defineExpose({ isDirty })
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

.bind-row {
  display: flex;
  gap: 12px;
  width: 100%;
}
.bind-input {
  flex: 1;
}

.code-item :deep(.el-form-item__content) {
  justify-content: flex-end;
}

.form-actions {
  margin-top: 8px;
}
.form-actions :deep(.el-form-item__content) {
  justify-content: flex-end;
  gap: 12px;
}

.disabled-input :deep(.el-input__wrapper) {
  background: var(--glass-bg) !important;
  cursor: not-allowed;
}
.disabled-input :deep(.el-input__inner) {
  color: var(--text-tertiary) !important;
}
</style>
