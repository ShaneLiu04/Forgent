<template>
  <div class="profile-page">
    <el-row :gutter="24" class="profile-row">
      <!-- 左侧个人信息卡 -->
      <el-col :xs="24" :sm="24" :md="8" :lg="6" class="left-col">
        <ProfileCard
          :user-info="userInfo"
          :stats="userStats"
          class="anim-fade-in"
          @edit-avatar="avatarDialogVisible = true"
        />
      </el-col>

      <!-- 右侧编辑区 -->
      <el-col :xs="24" :sm="24" :md="16" :lg="18" class="right-col">
        <el-tabs v-model="activeTab" class="profile-tabs anim-fade-in" :style="{ animationDelay: '0.08s' }">
          <el-tab-pane label="基本信息" name="basic">
            <el-card class="glass-card">
              <BasicInfoForm
                ref="basicFormRef"
                :user-info="userInfo"
                @saved="onSaved"
                @dirty-change="dirty.basic = $event"
              />
            </el-card>
          </el-tab-pane>

          <el-tab-pane label="补充画像" name="profile">
            <el-card class="glass-card">
              <PersonaForm
                ref="personaFormRef"
                :user-info="userInfo"
                @saved="onSaved"
                @dirty-change="dirty.profile = $event"
              />
            </el-card>
          </el-tab-pane>

          <el-tab-pane label="安全设置" name="security">
            <el-card class="glass-card">
              <SecurityForm />
            </el-card>
          </el-tab-pane>
        </el-tabs>
      </el-col>
    </el-row>

    <AvatarCropper v-model="avatarDialogVisible" @uploaded="onAvatarUploaded" />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, reactive, onMounted } from 'vue'
import { useRouter, onBeforeRouteLeave } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { userApi } from '@/api/user'
import { knowledgeApi } from '@/api/knowledge'
import { chatApi } from '@/api/chat'
import { craftApi } from '@/api/craft'

import ProfileCard from './profile/ProfileCard.vue'
import BasicInfoForm from './profile/BasicInfoForm.vue'
import PersonaForm from './profile/PersonaForm.vue'
import SecurityForm from './profile/SecurityForm.vue'
import AvatarCropper from './profile/AvatarCropper.vue'

const router = useRouter()
const userStore = useUserStore()

const activeTab = ref('basic')
const avatarDialogVisible = ref(false)
const userStats = ref<{ key: string; label: string; value: number }[]>([
  { key: 'knowledge', label: '知识库', value: 0 },
  { key: 'chat', label: '会话', value: 0 },
  { key: 'craft', label: 'Craft', value: 0 },
])

const dirty = reactive({
  basic: false,
  profile: false,
})

const userInfo = computed(() => userStore.userInfo)

const loadStats = async () => {
  try {
    const [kbRes, chatRes, craftRes] = await Promise.allSettled([
      knowledgeApi.list({ current: 1, size: 1 }),
      chatApi.listConversations({ current: 1, size: 1 }),
      craftApi.getHistory(),
    ])

    if (kbRes.status === 'fulfilled' && userStats.value[0]) {
      userStats.value[0].value = kbRes.value?.total || kbRes.value?.records?.length || 0
    }
    if (chatRes.status === 'fulfilled' && userStats.value[1]) {
      userStats.value[1].value = chatRes.value?.total || chatRes.value?.records?.length || 0
    }
    if (craftRes.status === 'fulfilled' && userStats.value[2]) {
      userStats.value[2].value = craftRes.value?.length || 0
    }
  } catch (e) {
    console.warn('加载用户统计失败', e)
  }
}

const onSaved = async () => {
  await userStore.fetchUserInfo()
  dirty.basic = false
  dirty.profile = false
}

const onAvatarUploaded = async () => {
  await userStore.fetchUserInfo()
}

onMounted(() => {
  loadStats()
})

onBeforeRouteLeave(async (to, from, next) => {
  if (dirty.basic || dirty.profile) {
    try {
      await ElMessageBox.confirm('您有未保存的更改，确定要离开吗？', '提示', { type: 'warning' })
      next()
    } catch {
      next(false)
    }
  } else {
    next()
  }
})
</script>

<style scoped>
.profile-page {
  padding: var(--space-lg);
  height: 100%;
  overflow-y: auto;
  background: transparent;
  box-sizing: border-box;
}

.profile-row {
  max-width: 1400px;
  margin: 0 auto !important;
}

.left-col,
.right-col {
  margin-bottom: var(--space-lg);
}

.profile-tabs :deep(.el-tabs__header) {
  margin-bottom: var(--space-md);
}
.profile-tabs :deep(.el-tabs__item) {
  font-size: 15px;
  font-weight: 500;
  color: var(--text-tertiary);
  padding: 0 20px;
  transition: color 0.2s ease;
}
.profile-tabs :deep(.el-tabs__item.is-active) {
  color: var(--text-primary);
}
.profile-tabs :deep(.el-tabs__active-bar) {
  background: var(--accent);
  height: 3px;
  border-radius: 2px;
}

.glass-card {
  background: var(--glass-bg);
  backdrop-filter: blur(30px) saturate(160%);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  transition: all 0.3s ease;
}
.glass-card:hover {
  background: var(--glass-bg-hover);
  box-shadow: var(--shadow-md);
}

.anim-fade-in {
  animation: profile-fade-in 0.5s var(--ease-spring) forwards;
  opacity: 0;
}

@keyframes profile-fade-in {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 768px) {
  .profile-page {
    padding: var(--space-md);
  }
  .profile-tabs :deep(.el-tabs__item) {
    padding: 0 12px;
    font-size: 14px;
  }
}
</style>
