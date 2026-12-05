<template>
  <div class="auth">
    <!-- ===== 品牌面板 ===== -->
    <section class="brand-pane">
      <div class="brand-glow" />
      <div class="brand-top">
        <ForgentLogo :size="34" wordmark />
      </div>

      <div class="brand-hero">
        <p class="eyebrow brand-eyebrow">Agentic Knowledge Workbench</p>
        <h1 class="brand-title">
          把知识，<br />
          <span class="brand-text">锻造成行动。</span>
        </h1>
        <p class="brand-desc">Forgent 将企业文档变成可追溯的答案，再把答案编排成可执行、可审计的多步骤任务。</p>

        <!-- 产品缩影：一次真实的推理轨迹 -->
        <div class="preview">
          <div class="preview-head">
            <span class="preview-dot" /><span class="preview-dot" /><span class="preview-dot" />
            <span class="preview-title mono">craft · cf-7a2e</span>
          </div>
          <ol class="preview-trace">
            <li v-for="(line, i) in traceLines" :key="i" :style="{ animationDelay: `${0.25 + i * 0.18}s` }">
              <span class="trace-tag mono" :class="line.kind">{{ line.tag }}</span>
              <span>{{ line.text }}</span>
            </li>
          </ol>
        </div>
      </div>

      <div class="brand-foot">
        <span v-for="f in pillars" :key="f" class="pillar">{{ f }}</span>
      </div>
    </section>

    <!-- ===== 表单 ===== -->
    <section class="form-pane">
      <div class="form-card">
        <div class="form-mobile-logo"><ForgentLogo :size="40" /></div>
        <h2 class="form-title">{{ activeTab === 'login' ? '欢迎回来' : '创建账号' }}</h2>
        <p class="form-sub">{{ activeTab === 'login' ? '登录以继续使用 Forgent' : '几秒钟即可开始' }}</p>

        <div class="segmented" role="tablist">
          <span class="seg-thumb" :class="activeTab" />
          <button role="tab" :class="{ on: activeTab === 'login' }" @click="activeTab = 'login'">登录</button>
          <button role="tab" :class="{ on: activeTab === 'register' }" @click="activeTab = 'register'">注册</button>
        </div>

        <transition name="fade" mode="out-in">
          <el-form
            v-if="activeTab === 'login'"
            key="login"
            ref="loginFormRef"
            :model="loginForm"
            :rules="loginRules"
            size="large"
            label-position="top"
            hide-required-asterisk
            @submit.prevent
          >
            <el-form-item label="用户名" prop="username">
              <el-input v-model="loginForm.username" placeholder="输入用户名" autocomplete="username" />
            </el-form-item>
            <el-form-item prop="password">
              <template #label>
                <span class="label-row">
                  密码
                  <router-link to="/forgot-password" class="text-link">忘记密码？</router-link>
                </span>
              </template>
              <el-input
                v-model="loginForm.password"
                type="password"
                placeholder="输入密码"
                autocomplete="current-password"
                show-password
                @keyup.enter="handleLogin"
              />
            </el-form-item>
            <button class="submit" type="button" :disabled="loading" @click="handleLogin">
              <span v-if="loading" class="spinner" />
              {{ loading ? '正在登录' : '登录' }}
            </button>
          </el-form>

          <el-form
            v-else
            key="register"
            ref="registerFormRef"
            :model="registerForm"
            :rules="registerRules"
            size="large"
            label-position="top"
            hide-required-asterisk
            @submit.prevent
          >
            <div class="two-col">
              <el-form-item label="用户名" prop="username">
                <el-input v-model="registerForm.username" placeholder="4–20 位字符" autocomplete="username" />
              </el-form-item>
              <el-form-item label="昵称" prop="nickname">
                <el-input v-model="registerForm.nickname" placeholder="选填" />
              </el-form-item>
            </div>
            <el-form-item label="密码" prop="password">
              <el-input
                v-model="registerForm.password"
                type="password"
                placeholder="至少 8 位"
                autocomplete="new-password"
                show-password
              />
            </el-form-item>
            <el-form-item label="确认密码" prop="confirmPassword">
              <el-input
                v-model="registerForm.confirmPassword"
                type="password"
                placeholder="再次输入密码"
                autocomplete="new-password"
                show-password
                @keyup.enter="handleRegister"
              />
            </el-form-item>
            <button class="submit" type="button" :disabled="loading" @click="handleRegister">
              <span v-if="loading" class="spinner" />
              {{ loading ? '正在创建' : '创建账号' }}
            </button>
          </el-form>
        </transition>

        <div v-if="isDemo" class="note accent">
          <el-icon size="14"><MagicStick /></el-icon>
          <span>演示模式：已预填演示账号，所有数据均为本地模拟，不连接后端。</span>
        </div>
        <div v-else class="note">
          <el-icon size="14"><Key /></el-icon>
          <span>
            首次部署时，管理员密码取自环境变量
            <code>AGENTCRAFT_ADMIN_PASSWORD</code>；未设置则生成随机密码，仅在启动日志中打印一次。
          </span>
        </div>
      </div>

      <p class="legal">© 2026 Forgent · PolyForm Strict 1.0.0 · 禁止商用</p>
    </section>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Key, MagicStick } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { userApi } from '@/api/user'
import ForgentLogo from '@/components/brand/ForgentLogo.vue'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const isDemo = import.meta.env.VITE_DEMO === 'true'

const activeTab = ref<'login' | 'register'>('login')
const loading = ref(false)

const loginFormRef = ref<FormInstance>()
const registerFormRef = ref<FormInstance>()

const loginForm = reactive({ username: isDemo ? 'demo' : '', password: isDemo ? 'forgent-demo' : '' })
const registerForm = reactive({ username: '', nickname: '', password: '', confirmPassword: '' })

const traceLines = [
  { tag: 'PLAN', kind: 'plan', text: '拆解目标为 5 个步骤，预算 24k tokens' },
  { tag: 'TOOL', kind: 'tool', text: 'knowledge_search · 命中 12 个切片' },
  { tag: 'ACT', kind: 'act', text: '对比 3 份方案，生成差异矩阵' },
  { tag: 'CHECK', kind: 'check', text: '自纠错通过 · 置信度 0.91' },
  { tag: 'DONE', kind: 'done', text: '输出报告 · 全部引用可追溯' },
]

const pillars = ['混合检索', '句子级溯源', 'Craft 任务引擎', 'MCP 工具', '全链路审计']

const loginRules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

const registerRules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 4, max: 20, message: '4–20 位字符', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 8, message: '至少 8 位', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请确认密码', trigger: 'blur' },
    {
      validator: (_rule: any, value: string, callback: (err?: Error) => void) => {
        if (value !== registerForm.password) callback(new Error('两次密码不一致'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
}

const handleLogin = async () => {
  const valid = await loginFormRef.value?.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    await userStore.login({ username: loginForm.username, password: loginForm.password })
    ElMessage.success('欢迎回来')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    router.push(redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/')
  } catch {
    /* 错误提示由 request 拦截器统一处理 */
  } finally {
    loading.value = false
  }
}

const handleRegister = async () => {
  const valid = await registerFormRef.value?.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    await userApi.register({
      username: registerForm.username,
      password: registerForm.password,
      nickname: registerForm.nickname || undefined,
    })
    ElMessage.success('注册成功，请登录')
    loginForm.username = registerForm.username
    loginForm.password = registerForm.password
    activeTab.value = 'login'
  } catch {
    /* 错误提示由 request 拦截器统一处理 */
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth {
  min-height: 100vh;
  display: grid;
  grid-template-columns: minmax(0, 1.08fr) minmax(420px, 1fr);
  background: var(--bg-void);
}

/* ── 品牌面板（始终深色，保证品牌调性） ── */
.brand-pane {
  position: relative;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  padding: 36px 56px;
  background: #0b0b0d;
  color: #f5f5f7;
  isolation: isolate;
}

.brand-pane::after {
  content: '';
  position: absolute;
  inset: 0;
  z-index: -1;
  background-image:
    linear-gradient(rgba(255, 255, 255, 0.035) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, 0.035) 1px, transparent 1px);
  background-size: 56px 56px;
  mask-image: radial-gradient(ellipse 80% 70% at 30% 40%, #000 30%, transparent 75%);
}

.brand-glow {
  position: absolute;
  z-index: -1;
  width: 720px;
  height: 720px;
  top: -320px;
  right: -260px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(255, 122, 69, 0.34), rgba(242, 56, 111, 0.12) 45%, transparent 70%);
  filter: blur(20px);
  animation: orb-drift 18s ease-in-out infinite alternate;
}

.brand-top :deep(.forgent-wordmark) {
  color: #f5f5f7;
}

.brand-hero {
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: center;
  max-width: 560px;
}

.brand-eyebrow {
  color: rgba(245, 245, 247, 0.5);
}

.brand-title {
  margin: 14px 0 18px;
  font-size: 52px;
  line-height: 1.08;
  font-weight: 700;
  letter-spacing: -0.035em;
}

.brand-desc {
  margin: 0 0 36px;
  max-width: 460px;
  font-size: 16px;
  line-height: 1.7;
  color: rgba(245, 245, 247, 0.62);
}

.preview {
  max-width: 480px;
  border: 1px solid rgba(255, 255, 255, 0.09);
  border-radius: 16px;
  background: rgba(22, 22, 26, 0.72);
  backdrop-filter: blur(20px);
  box-shadow:
    0 30px 60px -20px rgba(0, 0, 0, 0.6),
    inset 0 1px 0 rgba(255, 255, 255, 0.06);
  overflow: hidden;
}

.preview-head {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 11px 14px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
}

.preview-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.14);
}

.preview-title {
  margin-left: 8px;
  font-size: 11.5px;
  color: rgba(245, 245, 247, 0.45);
}

.preview-trace {
  margin: 0;
  padding: 14px 16px 16px;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.preview-trace li {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 13px;
  color: rgba(245, 245, 247, 0.78);
  animation: liquid-fade-in-up 0.6s var(--ease-spring) both;
}

.trace-tag {
  width: 52px;
  flex-shrink: 0;
  padding: 2px 0;
  border-radius: 5px;
  font-size: 10.5px;
  font-weight: 600;
  text-align: center;
  letter-spacing: 0.04em;
}

.trace-tag.plan {
  background: rgba(255, 197, 107, 0.14);
  color: #ffc56b;
}

.trace-tag.tool {
  background: rgba(100, 210, 255, 0.12);
  color: #64d2ff;
}

.trace-tag.act {
  background: rgba(255, 122, 69, 0.14);
  color: #ff7a45;
}

.trace-tag.check {
  background: rgba(191, 90, 242, 0.14);
  color: #d29cff;
}

.trace-tag.done {
  background: rgba(48, 209, 88, 0.14);
  color: #30d158;
}

.brand-foot {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.pillar {
  padding: 5px 11px;
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 999px;
  font-size: 12px;
  color: rgba(245, 245, 247, 0.55);
}

/* ── 表单 ── */
.form-pane {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 24px 24px;
}

.form-card {
  width: 100%;
  max-width: 380px;
  animation: liquid-fade-in-up var(--dur-slow) var(--ease-spring) both;
}

.form-mobile-logo {
  display: none;
  margin-bottom: 20px;
}

.form-title {
  margin: 0;
  font-size: 28px;
  font-weight: 650;
  letter-spacing: -0.025em;
  color: var(--text-primary);
}

.form-sub {
  margin: 6px 0 24px;
  color: var(--text-secondary);
  font-size: 14px;
}

.segmented {
  position: relative;
  display: grid;
  grid-template-columns: 1fr 1fr;
  padding: 3px;
  margin-bottom: 22px;
  border-radius: 10px;
  background: var(--bg-inset);
}

.segmented button {
  position: relative;
  z-index: 1;
  height: 32px;
  border: 0;
  background: transparent;
  color: var(--text-secondary);
  font: inherit;
  font-size: 13.5px;
  font-weight: 550;
  cursor: pointer;
  transition: color var(--dur-fast) var(--ease-out);
}

.segmented button.on {
  color: var(--text-primary);
}

.seg-thumb {
  position: absolute;
  top: 3px;
  bottom: 3px;
  left: 3px;
  width: calc(50% - 3px);
  border-radius: 8px;
  background: var(--bg-elevated);
  box-shadow:
    0 1px 3px rgba(0, 0, 0, 0.12),
    inset 0 0 0 1px var(--hairline);
  transition: transform var(--dur-base) var(--ease-spring);
}

.seg-thumb.register {
  transform: translateX(100%);
}

.label-row {
  display: inline-flex;
  width: 100%;
  justify-content: space-between;
}

:deep(.el-form-item__label) {
  width: 100%;
}

.text-link {
  color: var(--text-tertiary);
  font-weight: 400;
  text-decoration: none;
}

.text-link:hover {
  color: var(--accent);
}

.two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.submit {
  width: 100%;
  height: 44px;
  margin-top: 6px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  border: 0;
  border-radius: 12px;
  background: var(--solid-bg);
  color: var(--solid-fg);
  font: inherit;
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
  transition:
    transform var(--dur-fast) var(--ease-spring),
    background var(--dur-fast) var(--ease-out);
}

.submit:hover:not(:disabled) {
  background: var(--solid-bg-hover);
}

.submit:active:not(:disabled) {
  transform: scale(0.985);
}

.submit:disabled {
  opacity: 0.6;
  cursor: default;
}

.spinner {
  width: 14px;
  height: 14px;
  border: 2px solid currentColor;
  border-right-color: transparent;
  border-radius: 50%;
  animation: rotate 0.8s linear infinite;
}

.note {
  display: flex;
  gap: 8px;
  margin-top: 22px;
  padding: 11px 12px;
  border-radius: 10px;
  background: var(--bg-inset);
  color: var(--text-tertiary);
  font-size: 12.5px;
  line-height: 1.6;
}

.note .el-icon {
  margin-top: 3px;
  flex-shrink: 0;
}

.note.accent {
  background: var(--accent-soft);
  color: var(--text-secondary);
}

.note.accent .el-icon {
  color: var(--accent);
}

.note code {
  font-family: var(--font-mono);
  font-size: 11.5px;
  color: var(--text-secondary);
}

.legal {
  margin: 32px 0 0;
  font-size: 11.5px;
  color: var(--text-quaternary);
}

@media (max-width: 960px) {
  .auth {
    grid-template-columns: 1fr;
  }

  .brand-pane {
    display: none;
  }

  .form-mobile-logo {
    display: block;
  }
}
</style>
