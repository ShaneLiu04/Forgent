<template>
  <div class="tts-player">
    <!-- 语音播放按钮 -->
    <el-button
      v-if="!isSpeaking"
      type="primary"
      size="small"
      circle
      class="play-btn"
      @click="speak"
      :disabled="!ttsEnabled || !text"
      :title="ttsEnabled ? '播放语音' : 'TTS 未启用'"
    >
      <el-icon><VideoPlay /></el-icon>
    </el-button>

    <!-- 播放中状态 -->
    <div v-else class="playing-controls">
      <el-button
        type="primary"
        size="small"
        circle
        class="pause-btn"
        @click="togglePause"
      >
        <el-icon><VideoPause v-if="!isPaused" /><VideoPlay v-else /></el-icon>
      </el-button>
      <el-button
        type="danger"
        size="small"
        circle
        class="stop-btn"
        @click="stop"
      >
        <el-icon><CircleClose /></el-icon>
      </el-button>
      <!-- 语音波形动画 -->
      <div class="waveform">
        <span v-for="i in 5" :key="i" :class="{ active: !isPaused }" :style="{ animationDelay: i * 0.1 + 's' }"></span>
      </div>
    </div>

    <!-- 设置面板（点击展开） -->
    <el-popover
      placement="bottom"
      trigger="click"
      width="280"
      popper-class="tts-settings-popover"
    >
      <template #reference>
        <el-button size="small" text circle class="settings-btn">
          <el-icon><Setting /></el-icon>
        </el-button>
      </template>
      <div class="tts-settings">
        <h4>语音设置</h4>
        <div class="setting-item">
          <label>语音角色</label>
          <el-select v-model="selectedVoice" size="small" placeholder="选择语音" style="width: 100%">
            <el-option-group
              v-for="group in voiceGroups"
              :key="group.label"
              :label="group.label"
            >
              <el-option
                v-for="voice in group.options"
                :key="voice.voiceId"
                :label="voice.name"
                :value="voice.voiceId"
              />
            </el-option-group>
          </el-select>
        </div>
        <div class="setting-item">
          <label>语速: {{ speed.toFixed(1) }}x</label>
          <el-slider v-model="speed" :min="0.5" :max="2.0" :step="0.1" size="small" />
        </div>
        <div class="setting-item">
          <label>音量: {{ (volume * 100).toFixed(0) }}%</label>
          <el-slider v-model="volume" :min="0" :max="1" :step="0.1" size="small" />
        </div>
        <div class="setting-item">
          <label>音调: {{ pitch }}</label>
          <el-slider v-model="pitch" :min="-20" :max="20" :step="1" size="small" />
        </div>
      </div>
    </el-popover>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onBeforeUnmount, watch } from 'vue'
import { ElMessage, ElButton, ElIcon, ElPopover, ElSelect, ElOption, ElOptionGroup, ElSlider } from 'element-plus'
import { VideoPlay, VideoPause, CircleClose, Setting } from '@element-plus/icons-vue'

// Props
interface Props {
  text: string
  voice?: string
  speed?: number
  volume?: number
  pitch?: number
  ttsEnabled?: boolean
}

const props = withDefaults(defineProps<Props>(), {
  voice: 'zh-CN-XiaoxiaoNeural',
  speed: 1.0,
  volume: 1.0,
  pitch: 0,
  ttsEnabled: false
})

// 响应式状态
const isSpeaking = ref(false)
const isPaused = ref(false)
const selectedVoice = ref(props.voice)
const speed = ref(props.speed)
const volume = ref(props.volume)
const pitch = ref(props.pitch)

// 音频上下文
let audioContext: AudioContext | null = null
let audioSource: AudioBufferSourceNode | null = null
let audioBuffer: AudioBuffer | null = null
let gainNode: GainNode | null = null

// 语音分组
const voiceGroups = [
  {
    label: '中文女声',
    options: [
      { voiceId: 'zh-CN-XiaoxiaoNeural', name: '晓晓（标准）' },
      { voiceId: 'zh-CN-XiaoyiNeural', name: '小艺（童声）' },
      { voiceId: 'zh-CN-XiaochenNeural', name: '晓晨（客服）' },
      { voiceId: 'zh-CN-liaoning-XiaobeiNeural', name: '晓北（东北话）' },
      { voiceId: 'zh-CN-shaanxi-XiaoniNeural', name: '晓妮（陕西话）' }
    ]
  },
  {
    label: '中文男声',
    options: [
      { voiceId: 'zh-CN-YunyangNeural', name: '云扬（标准）' },
      { voiceId: 'zh-CN-YunxiNeural', name: '云希（年轻）' },
      { voiceId: 'zh-CN-YunjianNeural', name: '云健（老年）' }
    ]
  }
]

// 监听 props 变化
watch(() => props.voice, (val) => { selectedVoice.value = val })
watch(() => props.speed, (val) => { speed.value = val })
watch(() => props.volume, (val) => { volume.value = val })
watch(() => props.pitch, (val) => { pitch.value = val })

// 播放语音
const speak = async () => {
  if (!props.text || !props.ttsEnabled) return

  try {
    isSpeaking.value = true
    isPaused.value = false

    // 调用后端 TTS API
    const response = await fetch('/api/tts/synthesize', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        text: props.text,
        voice: selectedVoice.value,
        speed: speed.value,
        volume: volume.value,
        pitch: pitch.value,
        format: 'mp3',
        returnType: 'base64'
      })
    })

    const result = await response.json()
    if (result.code !== 200 || !result.data?.base64) {
      throw new Error(result.message || '语音合成失败')
    }

    // 解码并播放音频
    const base64Data = result.data.base64
    await playAudio(base64Data)

  } catch (error) {
    console.error('TTS 播放失败:', error)
    ElMessage.error('语音播放失败: ' + (error as Error).message)
    isSpeaking.value = false
  }
}

// 播放音频数据
const playAudio = async (base64Data: string) => {
  try {
    const audioData = atob(base64Data)
    const bytes = new Uint8Array(audioData.length)
    for (let i = 0; i < audioData.length; i++) {
      bytes[i] = audioData.charCodeAt(i)
    }

    // 创建 AudioContext
    if (!audioContext) {
      audioContext = new AudioContext()
    }

    // 解码音频
    audioBuffer = await audioContext.decodeAudioData(bytes.buffer)

    // 创建播放节点
    audioSource = audioContext.createBufferSource()
    audioSource.buffer = audioBuffer

    // 音量控制
    gainNode = audioContext.createGain()
    gainNode.gain.value = volume.value

    // 连接节点
    audioSource.connect(gainNode)
    gainNode.connect(audioContext.destination)

    // 播放完成回调
    audioSource.onended = () => {
      isSpeaking.value = false
      isPaused.value = false
      cleanupAudio()
    }

    // 播放速率（语速）
    audioSource.playbackRate.value = speed.value

    // 开始播放
    audioSource.start(0)

  } catch (e) {
    console.error('音频解码失败:', e)
    throw new Error('音频解码失败')
  }
}

// 暂停/继续
const togglePause = () => {
  if (!audioContext) return
  if (isPaused.value) {
    audioContext.resume()
    isPaused.value = false
  } else {
    audioContext.suspend()
    isPaused.value = true
  }
}

// 停止播放
const stop = () => {
  if (audioSource) {
    try {
      audioSource.stop()
    } catch (e) {
      // 忽略已停止的错误
    }
  }
  cleanupAudio()
  isSpeaking.value = false
  isPaused.value = false
}

// 清理音频资源
const cleanupAudio = () => {
  if (audioSource) {
    audioSource.disconnect()
    audioSource = null
  }
  if (gainNode) {
    gainNode.disconnect()
    gainNode = null
  }
  if (audioContext) {
    audioContext.close()
    audioContext = null
  }
  audioBuffer = null
}

// 生命周期
onBeforeUnmount(() => {
  stop()
})

// 暴露方法
defineExpose({
  speak,
  stop,
  isSpeaking: () => isSpeaking.value
})
</script>

<style scoped lang="scss">
.tts-player {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.play-btn,
.pause-btn,
.stop-btn,
.settings-btn {
  padding: 6px;
}

.playing-controls {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.waveform {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  margin-left: 4px;
  height: 20px;

  span {
    display: inline-block;
    width: 3px;
    height: 8px;
    background: #409eff;
    border-radius: 1px;
    animation: wave 0.8s ease-in-out infinite;

    &.active {
      animation-play-state: running;
    }

    &:not(.active) {
      animation-play-state: paused;
    }
  }
}

@keyframes wave {
  0%, 100% { transform: scaleY(1); }
  50% { transform: scaleY(2); }
}

.tts-settings {
  h4 {
    margin: 0 0 12px 0;
    font-size: 14px;
    color: #303133;
  }

  .setting-item {
    margin-bottom: 12px;

    label {
      display: block;
      font-size: 12px;
      color: #606266;
      margin-bottom: 4px;
    }
  }
}
</style>

<style>
.tts-settings-popover .el-popover__title {
  font-size: 14px;
  font-weight: 600;
}
</style>
