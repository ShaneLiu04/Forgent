<template>
  <el-select
    v-model="model"
    multiple
    collapse-tags
    collapse-tags-tooltip
    filterable
    clearable
    :loading="loading"
    :placeholder="placeholder"
    class="kb-select"
  >
    <el-option v-for="kb in options" :key="kb.id" :label="kb.name" :value="kb.id" />
  </el-select>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { knowledgeApi } from '@/api/knowledge'

withDefaults(defineProps<{ placeholder?: string }>(), { placeholder: '不选则在全部知识库中检索' })
const model = defineModel<number[]>({ default: () => [] })

const options = ref<{ id: number; name: string }[]>([])
const loading = ref(false)

onMounted(async () => {
  loading.value = true
  try {
    const res = await knowledgeApi.list({ size: 100, status: 'ready' })
    options.value = (res?.records || []).map((kb: { id: number; name: string }) => ({ id: kb.id, name: kb.name }))
  } catch {
    options.value = []
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.kb-select {
  width: 100%;
}
</style>
