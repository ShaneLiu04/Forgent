<template>
  <el-dialog
    v-model="visible"
    title="更换头像"
    width="420px"
    align-center
    destroy-on-close
    class="avatar-cropper-dialog"
    @close="onClose"
  >
    <div class="cropper-body">
      <div v-if="!previewUrl" class="upload-zone" @click="triggerSelect" @drop.prevent="onDrop" @dragover.prevent>
        <el-icon size="40" color="var(--text-tertiary)"><Upload /></el-icon>
        <p>点击或拖拽图片到此处</p>
        <span>支持 JPG、PNG、WebP、GIF，最大 5MB</span>
        <input
          ref="fileInput"
          type="file"
          accept="image/jpeg,image/png,image/webp,image/gif"
          style="display: none"
          @change="onFileChange"
        />
      </div>

      <div v-else class="preview-zone">
        <div class="preview-mask">
          <img :src="previewUrl" alt="avatar preview" />
        </div>
        <p class="preview-tip">头像将裁剪为圆形中心区域</p>
      </div>
    </div>

    <template #footer>
      <div class="dialog-footer">
        <el-button @click="visible = false">取消</el-button>
        <el-button v-if="previewUrl" @click="reselect">重新选择</el-button>
        <el-button type="primary" :loading="uploading" :disabled="!selectedFile" @click="upload">确认上传</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, watch, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { Upload } from '@element-plus/icons-vue'
import { userApi } from '@/api/user'

interface Props {
  modelValue: boolean
}

const props = defineProps<Props>()
const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void
  (e: 'uploaded'): void
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v),
})

const fileInput = ref<HTMLInputElement>()
const previewUrl = ref('')
const selectedFile = ref<File | null>(null)
const uploading = ref(false)

const triggerSelect = () => {
  fileInput.value?.click()
}

const onDrop = (e: DragEvent) => {
  const file = e.dataTransfer?.files?.[0]
  if (file) handleFile(file)
}

const onFileChange = (e: Event) => {
  const file = (e.target as HTMLInputElement).files?.[0]
  if (file) handleFile(file)
}

const handleFile = (file: File) => {
  if (!file.type.startsWith('image/')) {
    ElMessage.warning('请上传图片文件')
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.warning('图片大小不能超过 5MB')
    return
  }
  selectedFile.value = file
  previewUrl.value = URL.createObjectURL(file)
}

const reselect = () => {
  previewUrl.value = ''
  selectedFile.value = null
  if (fileInput.value) fileInput.value.value = ''
}

const onClose = () => {
  reselect()
}

const upload = async () => {
  if (!selectedFile.value) return
  uploading.value = true
  try {
    await userApi.uploadAvatar(selectedFile.value)
    ElMessage.success('头像更新成功')
    visible.value = false
    emit('uploaded')
  } finally {
    uploading.value = false
  }
}

watch(
  () => props.modelValue,
  (v) => {
    if (!v) reselect()
  }
)
</script>

<style scoped>
.upload-zone {
  border: 2px dashed var(--glass-border);
  border-radius: var(--radius-lg);
  padding: 40px 24px;
  text-align: center;
  cursor: pointer;
  transition: all 0.2s ease;
  background: var(--glass-bg);
}
.upload-zone:hover {
  border-color: var(--brand-blue);
  background: var(--glass-bg-hover);
}
.upload-zone p {
  margin-top: 12px;
  font-size: 15px;
  color: var(--text-primary);
  font-weight: 500;
}
.upload-zone span {
  display: block;
  margin-top: 6px;
  font-size: 12px;
  color: var(--text-tertiary);
}

.preview-zone {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
}
.preview-mask {
  width: 200px;
  height: 200px;
  border-radius: 50%;
  overflow: hidden;
  border: 3px solid var(--glass-border);
  box-shadow: var(--shadow-md);
}
.preview-mask img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.preview-tip {
  font-size: 12px;
  color: var(--text-tertiary);
}

.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
</style>
