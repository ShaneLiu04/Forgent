<template>
  <div class="watermark-badge" v-if="watermarkEnabled">
    <!-- 徽章触发器 -->
    <el-popover
      placement="top-start"
      trigger="hover"
      width="320"
      popper-class="watermark-popover"
    >
      <template #reference>
        <div class="badge-trigger" :class="{ 'verified': verifyResult === true, 'unverified': verifyResult === false }">
          <el-icon size="14"><Stamp /></el-icon>
          <span class="badge-text">AI 生成</span>
          <el-icon v-if="verifyResult === true" size="12" class="verify-icon"><CircleCheck /></el-icon>
          <el-icon v-else-if="verifyResult === false" size="12" class="verify-icon"><CircleClose /></el-icon>
        </div>
      </template>

      <!-- 详细内容面板 -->
      <div class="watermark-detail">
        <div class="detail-header">
          <el-icon size="20" class="header-icon"><Stamp /></el-icon>
          <div>
            <h4>内容溯源信息</h4>
            <el-tag v-if="verifyResult === true" type="success" size="small">已验证</el-tag>
            <el-tag v-else-if="verifyResult === false" type="danger" size="small">验证失败</el-tag>
            <el-tag v-else type="info" size="small">未验证</el-tag>
          </div>
        </div>

        <el-divider />

        <div class="detail-body">
          <div class="info-row">
            <span class="info-label">生成模型</span>
            <span class="info-value">{{ model || '未知' }}</span>
          </div>
          <div class="info-row">
            <span class="info-label">生成时间</span>
            <span class="info-value">{{ generationTime || '未知' }}</span>
          </div>
          <div class="info-row">
            <span class="info-label">用户</span>
            <span class="info-value">{{ userName || '未知' }}</span>
          </div>
          <div class="info-row">
            <span class="info-label">水印类型</span>
            <span class="info-value">{{ watermarkType || 'C2PA' }}</span>
          </div>
          <div v-if="c2paVersion" class="info-row">
            <span class="info-label">C2PA 版本</span>
            <span class="info-value">{{ c2paVersion }}</span>
          </div>
        </div>

        <el-divider />

        <div class="detail-footer">
          <el-button size="small" type="primary" plain @click="verifyContent">
            <el-icon size="12"><Check /></el-icon>
            验证内容
          </el-button>
          <el-button size="small" type="info" plain @click="showDetails = true">
            查看详情
          </el-button>
        </div>
      </div>
    </el-popover>

    <!-- 详情弹窗 -->
    <el-dialog
      v-model="showDetails"
      title="内容溯源详情"
      width="500"
      align-center
    >
      <div class="details-content">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="生成模型">{{ model || '未知' }}</el-descriptions-item>
          <el-descriptions-item label="生成时间">{{ generationTime || '未知' }}</el-descriptions-item>
          <el-descriptions-item label="用户 ID">{{ userId || '未知' }}</el-descriptions-item>
          <el-descriptions-item label="租户 ID">{{ tenantId || '默认' }}</el-descriptions-item>
          <el-descriptions-item label="C2PA 版本">{{ c2paVersion || '未启用' }}</el-descriptions-item>
          <el-descriptions-item label="水印类型">{{ watermarkType || '无' }}</el-descriptions-item>
          <el-descriptions-item label="内容哈希">{{ contentHash ? contentHash.substring(0, 32) + '...' : '无' }}</el-descriptions-item>
        </el-descriptions>

        <div class="details-notice">
          <el-alert
            title="关于 C2PA 内容凭证"
            type="info"
            :closable="false"
            description="此内容包含 C2PA（内容来源与真实性联盟）数字凭证，记录了内容的生成来源和修改历史，可用于验证内容是否被篡改。"
          />
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage, ElPopover, ElTag, ElDivider, ElButton, ElIcon, ElDialog, ElDescriptions, ElDescriptionsItem, ElAlert } from 'element-plus'
import { Stamp, CircleCheck, CircleClose, Check } from '@element-plus/icons-vue'

// Props
interface Props {
  model?: string
  generationTime?: string
  userId?: string
  userName?: string
  tenantId?: string
  c2paVersion?: string
  watermarkType?: string
  contentHash?: string
  watermarkEnabled?: boolean
  verifyUrl?: string
}

const props = withDefaults(defineProps<Props>(), {
  watermarkEnabled: false
})

// 响应式状态
const verifyResult = ref<boolean | null>(null)
const showDetails = ref(false)

// 验证内容
const verifyContent = async () => {
  if (!props.verifyUrl) {
    ElMessage.warning('未配置验证接口')
    return
  }

  try {
    const response = await fetch(props.verifyUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        contentBase64: props.contentHash || ''
      })
    })

    const result = await response.json()
    if (result.code === 200) {
      verifyResult.value = result.data?.valid === true
      ElMessage.success(verifyResult.value ? '内容验证通过' : '内容验证失败')
    } else {
      ElMessage.error(result.message || '验证失败')
    }
  } catch (error) {
    console.error('验证失败:', error)
    ElMessage.error('验证请求失败')
  }
}

// 生命周期
onMounted(() => {
  // 如果有内容哈希，自动尝试验证
  if (props.contentHash && props.verifyUrl) {
    verifyContent()
  }
})
</script>

<style scoped lang="scss">
.watermark-badge {
  display: inline-block;
}

.badge-trigger {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 10px;
  background: rgba(255, 255, 255, 0.9);
  border: 1px solid #e4e7ed;
  border-radius: 12px;
  cursor: pointer;
  font-size: 12px;
  color: #606266;
  transition: all 0.2s ease;
  backdrop-filter: blur(4px);
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);

  &:hover {
    background: #fff;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
  }

  &.verified {
    border-color: #67c23a;
    color: #67c23a;
  }

  &.unverified {
    border-color: #f56c6c;
    color: #f56c6c;
  }
}

.badge-text {
  font-weight: 500;
}

.verify-icon {
  margin-left: 2px;
}

.watermark-detail {
  .detail-header {
    display: flex;
    align-items: center;
    gap: 12px;

    .header-icon {
      color: #409eff;
    }

    h4 {
      margin: 0 0 4px 0;
      font-size: 15px;
    }
  }

  .detail-body {
    .info-row {
      display: flex;
      justify-content: space-between;
      padding: 8px 0;
      border-bottom: 1px solid #f0f0f0;

      &:last-child {
        border-bottom: none;
      }
    }

    .info-label {
      font-size: 13px;
      color: #909399;
    }

    .info-value {
      font-size: 13px;
      color: #303133;
      font-weight: 500;
    }
  }

  .detail-footer {
    display: flex;
    gap: 8px;
    justify-content: flex-end;
  }
}

.details-content {
  .details-notice {
    margin-top: 16px;
  }
}
</style>

<style>
.watermark-popover {
  padding: 12px;
}
</style>
