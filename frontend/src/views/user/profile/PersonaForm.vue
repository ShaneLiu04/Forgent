<template>
  <div class="form-section">
    <div class="section-header">
      <h3 class="section-title">补充画像</h3>
      <p class="section-desc">补充的信息会在问答时作为上下文，让回答更贴合您的领域与偏好</p>
    </div>

    <div class="profile-tip">
      <el-icon class="tip-icon"><InfoFilled /></el-icon>
      <span>系统会综合角色、领域、关注主题和表达偏好，在检索与生成时进行个性化对齐</span>
    </div>

    <el-form ref="formRef" :model="form" label-width="90px" size="large" class="profile-form">
      <el-row :gutter="16">
        <el-col :xs="24" :sm="24" :md="12">
          <el-form-item label="角色">
            <el-input v-model="form.role" placeholder="如：产品经理、研发工程师、法务" />
          </el-form-item>
        </el-col>
        <el-col :xs="24" :sm="24" :md="12">
          <el-form-item label="所属领域">
            <el-input v-model="form.domain" placeholder="如：技术、法律、金融、教育" />
          </el-form-item>
        </el-col>
      </el-row>

      <el-form-item label="关注主题">
        <div class="tags-input">
          <el-tag
            v-for="(tag, idx) in focusTopicsList"
            :key="idx"
            closable
            type="info"
            effect="plain"
            class="topic-tag"
            @close="removeTopic(tag)"
          >
            {{ tag }}
          </el-tag>
          <el-input
            v-if="topicInputVisible"
            ref="topicInputRef"
            v-model="topicInput"
            size="small"
            class="topic-new"
            placeholder="输入后回车"
            @keyup.enter="addTopic"
            @blur="addTopic"
          />
          <el-button v-else size="small" class="topic-add" @click="showTopicInput">
            <el-icon><Plus /></el-icon> 添加主题
          </el-button>
        </div>
      </el-form-item>

      <el-form-item label="组织/团队">
        <el-input
          v-model="form.organization"
          type="textarea"
          :rows="3"
          placeholder="如：研发平台组、知识管理团队、法务合规部"
        />
      </el-form-item>

      <el-form-item label="表达偏好">
        <el-input
          v-model="form.preferences"
          type="textarea"
          :rows="3"
          placeholder="如：回答简洁、优先给步骤、保留英文术语"
        />
      </el-form-item>

      <el-form-item label="补充备注">
        <el-input v-model="form.notes" type="textarea" :rows="3" placeholder="其他需要长期保留的背景信息" />
      </el-form-item>

      <el-form-item class="form-actions">
        <el-button :disabled="loading" @click="resetForm">重置</el-button>
        <el-button type="primary" :loading="loading" @click="savePersona">保存补充画像</el-button>
      </el-form-item>
    </el-form>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, computed, watch, nextTick } from 'vue'
import { ElMessage, type FormInstance, type InputInstance } from 'element-plus'
import { InfoFilled, Plus } from '@element-plus/icons-vue'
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
const topicInputVisible = ref(false)
const topicInput = ref('')
const topicInputRef = ref<InputInstance>()

interface PersonaData {
  role: string
  domain: string
  organization: string
  focusTopics: string
  focusTopicsList: string[]
  preferences: string
  notes: string
}

const form = reactive<PersonaData>({
  role: '',
  domain: '',
  organization: '',
  focusTopics: '',
  focusTopicsList: [],
  preferences: '',
  notes: '',
})

const parsePreference = () => {
  const prefStr = props.userInfo?.preference
  if (!prefStr) {
    return {
      role: '',
      domain: '',
      organization: '',
      focusTopics: '',
      focusTopicsList: [],
      preferences: '',
      notes: '',
    }
  }
  try {
    const parsed = JSON.parse(prefStr)
    const topics = parsed.focusTopics || ''
    return {
      role: parsed.role || '',
      domain: parsed.domain || '',
      organization: parsed.organization || '',
      focusTopics: topics,
      focusTopicsList: topics
        ? topics
            .split(',')
            .map((t: string) => t.trim())
            .filter(Boolean)
        : [],
      preferences: parsed.preferences || '',
      notes: parsed.notes || '',
    }
  } catch {
    return {
      role: '',
      domain: '',
      organization: '',
      focusTopics: prefStr,
      focusTopicsList: prefStr
        .split(',')
        .map((t) => t.trim())
        .filter(Boolean),
      preferences: '',
      notes: '',
    }
  }
}

const initForm = () => {
  const parsed = parsePreference()
  form.role = parsed.role
  form.domain = parsed.domain
  form.organization = parsed.organization
  form.focusTopics = parsed.focusTopics
  form.focusTopicsList = parsed.focusTopicsList
  form.preferences = parsed.preferences
  form.notes = parsed.notes
}

watch(() => props.userInfo, initForm, { immediate: true })

const focusTopicsList = computed(() => form.focusTopicsList)

const removeTopic = (tag: string) => {
  form.focusTopicsList = form.focusTopicsList.filter((t) => t !== tag)
  form.focusTopics = form.focusTopicsList.join(', ')
}

const showTopicInput = () => {
  topicInputVisible.value = true
  nextTick(() => topicInputRef.value?.focus())
}

const addTopic = () => {
  const val = topicInput.value.trim()
  if (val && !form.focusTopicsList.includes(val)) {
    form.focusTopicsList.push(val)
    form.focusTopics = form.focusTopicsList.join(', ')
  }
  topicInputVisible.value = false
  topicInput.value = ''
}

const resetForm = () => {
  initForm()
}

const savePersona = async () => {
  loading.value = true
  try {
    const preference = JSON.stringify({
      role: form.role,
      domain: form.domain,
      organization: form.organization,
      focusTopics: form.focusTopics,
      preferences: form.preferences,
      notes: form.notes,
    })
    await userApi.updatePreferenceProfile(preference)
    ElMessage.success('补充画像保存成功')
    emit('saved')
  } finally {
    loading.value = false
  }
}

const isDirty = computed(() => {
  const original = parsePreference()
  return (
    form.role !== original.role ||
    form.domain !== original.domain ||
    form.organization !== original.organization ||
    form.focusTopics !== original.focusTopics ||
    form.preferences !== original.preferences ||
    form.notes !== original.notes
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
  margin-bottom: 20px;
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

.profile-tip {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 14px 16px;
  background: rgba(10, 132, 255, 0.06);
  border: 1px solid rgba(10, 132, 255, 0.12);
  border-radius: var(--radius-md);
  color: var(--text-secondary);
  font-size: 13px;
  margin-bottom: 24px;
}
.tip-icon {
  color: var(--brand-blue);
  margin-top: 1px;
  flex-shrink: 0;
}

.tags-input {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding: 8px 10px;
  background: var(--glass-bg);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-md);
  min-height: 48px;
}
.topic-tag {
  border-radius: var(--radius-pill);
}
.topic-new {
  width: 120px;
}
.topic-add {
  border-radius: var(--radius-pill);
  border-style: dashed;
  background: transparent;
  color: var(--text-tertiary);
}
.topic-add:hover {
  color: var(--brand-blue);
  border-color: var(--brand-blue);
}

.form-actions {
  margin-top: 8px;
}
.form-actions :deep(.el-form-item__content) {
  justify-content: flex-end;
  gap: 12px;
}
</style>
