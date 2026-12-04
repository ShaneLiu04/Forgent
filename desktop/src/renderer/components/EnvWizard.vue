<template>
  <Teleport to="body">
    <div v-if="visible" class="modal-overlay" @click.self="close">
      <div class="modal">
        <div class="modal-header">
          <h2>环境变量配置</h2>
          <button class="close-btn" @click="close">×</button>
        </div>
        <div class="modal-body">
          <p class="hint">
            首次使用请填写以下必填项，配置将保存到项目根目录的 <code>.env</code> 文件。
          </p>

          <div
            v-for="field in fields"
            :key="field.key"
            class="field"
          >
            <label :for="field.key">
              {{ field.label }}
              <span v-if="field.required" class="required">*</span>
            </label>
            <div class="input-row">
              <input
                :id="field.key"
                v-model="values[field.key]"
                :type="field.secret ? 'password' : 'text'"
                :placeholder="field.placeholder"
                class="input"
              />
              <button
                v-if="field.key === 'JWT_SECRET'"
                class="btn btn-secondary"
                type="button"
                @click="generateSecret"
              >
                生成
              </button>
            </div>
            <p v-if="field.description" class="field-desc">{{ field.description }}</p>
          </div>

          <div v-if="errorMessages.length" class="error-box">
            <p v-for="msg in errorMessages" :key="msg">{{ msg }}</p>
          </div>
        </div>
        <div class="modal-footer">
          <button class="btn btn-secondary" @click="close">取消</button>
          <button class="btn btn-primary" :disabled="saving" @click="save">保存并应用</button>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import type { EnvField, EnvValues } from '../../main/types'

const props = defineProps<{ visible: boolean }>()
const emit = defineEmits<{ (e: 'update:visible', value: boolean): void; (e: 'saved'): void }>()

const fields = ref<EnvField[]>([])
const values = ref<EnvValues>({})
const saving = ref(false)
const errorMessages = ref<string[]>([])

async function loadFields() {
  const [env, envFields] = await Promise.all([
    window.electronAPI.readEnv(),
    window.electronAPI.getEnvFields(),
  ])
  values.value = { ...env }
  fields.value = envFields
  errorMessages.value = []
}

watch(
  () => props.visible,
  (v) => {
    if (v) {
      void loadFields()
    }
  }
)

async function generateSecret() {
  values.value['JWT_SECRET'] = await window.electronAPI.generateJwtSecret()
}

async function save() {
  saving.value = true
  errorMessages.value = []
  try {
    const validation = await window.electronAPI.validateEnv(values.value)
    if (validation.length > 0) {
      errorMessages.value = validation
      return
    }
    const ok = await window.electronAPI.writeEnv(values.value)
    if (ok) {
      close()
      emit('saved')
    } else {
      errorMessages.value = ['保存 .env 失败，请检查目录权限']
    }
  } finally {
    saving.value = false
  }
}

function close() {
  emit('update:visible', false)
}
</script>

<style scoped>
.modal-overlay {
  position: fixed;
  inset: 0;
  background-color: rgba(0, 0, 0, 0.7);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1000;
}

.modal {
  width: 560px;
  max-width: 90vw;
  max-height: 90vh;
  background-color: var(--panel);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  display: flex;
  flex-direction: column;
  box-shadow: var(--shadow);
}

.modal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid var(--border);
}

.modal-header h2 {
  margin: 0;
  font-size: 16px;
}

.close-btn {
  background: none;
  border: none;
  color: var(--text-muted);
  font-size: 24px;
  cursor: pointer;
}

.modal-body {
  padding: 20px;
  overflow-y: auto;
}

.hint {
  margin: 0 0 16px;
  font-size: 13px;
  color: var(--text-muted);
}

.hint code {
  background-color: var(--bg);
  padding: 2px 6px;
  border-radius: 4px;
}

.field {
  margin-bottom: 14px;
}

.field.error .input {
  border-color: var(--danger);
}

.field label {
  display: block;
  font-size: 13px;
  margin-bottom: 6px;
}

.required {
  color: var(--danger);
}

.input-row {
  display: flex;
  gap: 8px;
}

.input {
  flex: 1;
  padding: 8px 12px;
  background-color: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  color: var(--text);
  font-size: 13px;
}

.input:focus {
  outline: none;
  border-color: var(--primary);
}

.field-desc {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--text-muted);
}

.error-box {
  background-color: rgba(239, 68, 68, 0.15);
  color: #fecaca;
  padding: 12px;
  border-radius: var(--radius);
  font-size: 13px;
}

.error-box p {
  margin: 0;
}

.error-box p + p {
  margin-top: 4px;
}

.modal-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding: 14px 20px;
  border-top: 1px solid var(--border);
}
</style>
