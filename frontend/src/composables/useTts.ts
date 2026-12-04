import { ref } from 'vue'

/**
 * TTS Composable - 语音合成组合式函数
 * 提供 speak / stop / isSpeaking 等控制能力
 */
export interface TtsOptions {
  text: string
  voice?: string
  speed?: number
  volume?: number
  pitch?: number
}

export interface TtsState {
  isSpeaking: boolean
  isPaused: boolean
  currentText: string
  error: string | null
}

const globalState = ref<TtsState>({
  isSpeaking: false,
  isPaused: false,
  currentText: '',
  error: null
})

// 音频上下文管理
let audioContext: AudioContext | null = null
let audioSource: AudioBufferSourceNode | null = null
let gainNode: GainNode | null = null
let audioBuffer: AudioBuffer | null = null

/**
 * 使用 TTS Composable
 * @returns TTS 控制方法和状态
 */
export function useTts() {
  /**
   * 播放文本
   */
  const speak = async (options: TtsOptions): Promise<void> => {
    const { text, voice = 'zh-CN-XiaoxiaoNeural', speed = 1.0, volume = 1.0, pitch = 0 } = options

    if (!text || text.trim().length === 0) {
      throw new Error('文本不能为空')
    }

    // 如果正在播放，先停止
    if (globalState.value.isSpeaking) {
      stop()
    }

    try {
      globalState.value.isSpeaking = true
      globalState.value.isPaused = false
      globalState.value.currentText = text
      globalState.value.error = null

      // 调用后端 TTS API
      const response = await fetch('/api/tts/synthesize', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          text,
          voice,
          speed,
          volume,
          pitch,
          format: 'mp3',
          returnType: 'base64'
        })
      })

      const result = await response.json()
      if (result.code !== 200 || !result.data?.base64) {
        throw new Error(result.message || '语音合成失败')
      }

      await playAudioData(result.data.base64, speed, volume)

    } catch (error) {
      globalState.value.error = (error as Error).message
      globalState.value.isSpeaking = false
      throw error
    }
  }

  /**
   * 停止播放
   */
  const stop = (): void => {
    if (audioSource) {
      try {
        audioSource.stop()
      } catch (e) {
        // 忽略已停止的错误
      }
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

    globalState.value.isSpeaking = false
    globalState.value.isPaused = false
    globalState.value.currentText = ''
  }

  /**
   * 暂停/继续播放
   */
  const togglePause = (): void => {
    if (!audioContext) return
    if (globalState.value.isPaused) {
      audioContext.resume()
      globalState.value.isPaused = false
    } else {
      audioContext.suspend()
      globalState.value.isPaused = true
    }
  }

  /**
   * 是否正在播放
   */
  const isSpeaking = (): boolean => {
    return globalState.value.isSpeaking
  }

  /**
   * 获取当前状态
   */
  const getState = (): TtsState => {
    return { ...globalState.value }
  }

  /**
   * 获取可用语音列表
   */
  const getVoices = async (): Promise<Array<{ voiceId: string; name: string; locale: string; gender: string }>> => {
    const response = await fetch('/api/tts/voices')
    const result = await response.json()
    if (result.code === 200) {
      return result.data || []
    }
    return []
  }

  /**
   * 流式播放
   */
  const streamSpeak = async (options: TtsOptions): Promise<void> => {
    const { text, voice = 'zh-CN-XiaoxiaoNeural', speed = 1.0 } = options
    const params = new URLSearchParams({ text, voice, speed: String(speed) })

    try {
      globalState.value.isSpeaking = true
      globalState.value.currentText = text
      globalState.value.error = null

      const eventSource = new EventSource(`/api/tts/stream?${params.toString()}`)
      const chunks: Uint8Array[] = []

      eventSource.onmessage = (event) => {
        const data = JSON.parse(event.data)
        if (data.chunk) {
          const bytes = atob(data.chunk)
          const uint8 = new Uint8Array(bytes.length)
          for (let i = 0; i < bytes.length; i++) {
            uint8[i] = bytes.charCodeAt(i)
          }
          chunks.push(uint8)
        }
        if (data.isLast) {
          eventSource.close()
          // 合并并播放
          const totalLength = chunks.reduce((sum, chunk) => sum + chunk.length, 0)
          const merged = new Uint8Array(totalLength)
          let offset = 0
          for (const chunk of chunks) {
            merged.set(chunk, offset)
            offset += chunk.length
          }
          playAudioData(btoa(String.fromCharCode(...merged)), speed, 1.0)
        }
      }

      eventSource.onerror = (error) => {
        console.error('SSE 错误:', error)
        eventSource.close()
        globalState.value.error = '流式播放失败'
        globalState.value.isSpeaking = false
      }

    } catch (error) {
      globalState.value.error = (error as Error).message
      globalState.value.isSpeaking = false
      throw error
    }
  }

  // 内部方法：播放音频数据
  async function playAudioData(base64Data: string, speed: number, volume: number): Promise<void> {
    const audioData = atob(base64Data)
    const bytes = new Uint8Array(audioData.length)
    for (let i = 0; i < audioData.length; i++) {
      bytes[i] = audioData.charCodeAt(i)
    }

    if (!audioContext) {
      audioContext = new AudioContext()
    }

    audioBuffer = await audioContext.decodeAudioData(bytes.buffer)

    audioSource = audioContext.createBufferSource()
    audioSource.buffer = audioBuffer

    gainNode = audioContext.createGain()
    gainNode.gain.value = volume

    audioSource.connect(gainNode)
    gainNode.connect(audioContext.destination)

    audioSource.onended = () => {
      globalState.value.isSpeaking = false
      globalState.value.isPaused = false
      cleanup()
    }

    audioSource.playbackRate.value = speed
    audioSource.start(0)
  }

  function cleanup(): void {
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

  return {
    speak,
    stop,
    togglePause,
    isSpeaking,
    getState,
    getVoices,
    streamSpeak
  }
}

/**
 * 全局 TTS 单例（用于跨组件共享状态）
 */
export const ttsGlobal = {
  state: globalState,
  useTts
}

export default useTts
