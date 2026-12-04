<template>
  <div class="auth-shell">
    <div class="auth-card">
      <router-link to="/login" class="auth-logo" aria-label="返回登录">
        <ForgentLogo :size="40" />
      </router-link>
      <h1 class="auth-title">{{ title }}</h1>
      <p v-if="subtitle" class="auth-sub">{{ subtitle }}</p>
      <slot />
    </div>
    <div class="auth-foot">
      <slot name="footer" />
    </div>
  </div>
</template>

<script setup lang="ts">
import ForgentLogo from '@/components/brand/ForgentLogo.vue'

defineProps<{ title: string; subtitle?: string }>()
</script>

<style scoped>
.auth-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 20px;
  padding: 40px 20px;
}

.auth-card {
  width: 100%;
  max-width: 420px;
  padding: 32px 32px 28px;
  border: 1px solid var(--hairline);
  border-radius: 24px;
  background: var(--bg-raised);
  box-shadow: var(--shadow-lg);
  animation: liquid-fade-in-up var(--dur-slow) var(--ease-spring) both;
}

.auth-logo {
  display: inline-flex;
  margin-bottom: 18px;
}

.auth-title {
  margin: 0;
  font-size: 24px;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}

.auth-sub {
  margin: 6px 0 24px;
  font-size: 14px;
  color: var(--text-secondary);
}

.auth-foot {
  font-size: 13px;
  color: var(--text-tertiary);
}

.auth-foot :deep(a) {
  color: var(--text-primary);
  font-weight: 550;
  text-decoration: none;
}

.auth-foot :deep(a:hover) {
  color: var(--accent);
}

/* 子页面共享的表单按钮 */
.auth-card :deep(.auth-submit) {
  width: 100%;
  height: 44px;
  margin-top: 6px;
  border-radius: 12px;
  font-size: 15px;
}
</style>
