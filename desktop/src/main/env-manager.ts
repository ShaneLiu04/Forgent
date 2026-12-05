import { randomBytes } from 'node:crypto'
import fs from 'node:fs/promises'
import path from 'node:path'
import { app } from 'electron'
import type { EnvField, EnvValues } from './types'

export const ENV_FIELDS: EnvField[] = [
  {
    key: 'BAILIAN_API_KEY',
    label: '阿里云百炼 API Key',
    required: true,
    secret: true,
    placeholder: 'sk-...',
    description: '用于 LLM / Embedding / Rerank，必填',
  },
  {
    key: 'JWT_SECRET',
    label: 'JWT 签名密钥',
    required: true,
    secret: true,
    placeholder: '至少 32 字节的随机字符串',
    description: '建议使用右侧按钮自动生成',
  },
  {
    key: 'MYSQL_ROOT_PASSWORD',
    label: 'MySQL root 密码',
    required: true,
    placeholder: 'agentcraft_root',
  },
  {
    key: 'MINIO_ROOT_PASSWORD',
    label: 'MinIO 管理员密码',
    required: false,
    placeholder: 'minioadmin',
  },
  {
    key: 'CORS_ALLOWED_ORIGINS',
    label: '前端访问域名',
    required: false,
    placeholder: 'http://localhost',
  },
]

function getProjectRoot(): string {
  if (app.isPackaged) {
    return path.dirname(app.getAppPath())
  }
  return path.join(app.getAppPath(), '..')
}

export function getEnvPath(): string {
  return path.join(getProjectRoot(), '.env')
}

export async function readEnv(): Promise<EnvValues> {
  const envPath = getEnvPath()
  const values: EnvValues = {}
  try {
    const content = await fs.readFile(envPath, 'utf-8')
    const lines = content.split('\n')
    for (const line of lines) {
      const trimmed = line.trim()
      if (!trimmed || trimmed.startsWith('#')) continue
      const idx = trimmed.indexOf('=')
      if (idx === -1) continue
      const key = trimmed.slice(0, idx).trim()
      let value = trimmed.slice(idx + 1).trim()
      if (
        (value.startsWith('"') && value.endsWith('"')) ||
        (value.startsWith("'") && value.endsWith("'"))
      ) {
        value = value.slice(1, -1)
      }
      values[key] = value
    }
  } catch {
    // 文件不存在时返回空对象
  }
  return values
}

export async function writeEnv(values: EnvValues): Promise<boolean> {
  const envPath = getEnvPath()

  // 保留已存在的其他字段，避免桌面向导覆盖用户手动添加的变量
  const existing = await readEnv()
  const merged = { ...existing, ...values }

  // 防止换行注入伪造成额外的环境变量行
  for (const [key, value] of Object.entries(merged)) {
    if (!/^[A-Za-z_][A-Za-z0-9_]*$/.test(key) || /[\r\n]/.test(String(value))) {
      return false
    }
  }

  const knownKeys = new Set(ENV_FIELDS.map((f) => f.key))
  const knownLines = ENV_FIELDS.map((field) => {
    const value = merged[field.key] ?? ''
    const comment = field.description ? `# ${field.description}` : ''
    return [comment, `${field.key}=${value}`].filter(Boolean).join('\n')
  })

  const unknownLines = Object.entries(merged)
    .filter(([key]) => !knownKeys.has(key))
    .map(([key, value]) => `${key}=${value}`)

  const header =
    '# ============================================================\n' +
    '# AgentCraft-Claw 环境变量（由桌面应用生成）\n' +
    '# 请勿将真实 .env 提交到 Git\n' +
    '# ============================================================\n'

  const body = [knownLines.join('\n\n')]
  if (unknownLines.length > 0) {
    body.push('# ------------------- 其他自定义变量 -------------------', unknownLines.join('\n'))
  }

  try {
    await fs.writeFile(envPath, header + '\n' + body.join('\n\n') + '\n', 'utf-8')
    return true
  } catch {
    return false
  }
}

export function validateEnv(values: EnvValues): string[] {
  if (!values || typeof values !== 'object') {
    return ['环境变量参数错误']
  }
  const errors: string[] = []
  for (const [key, value] of Object.entries(values)) {
    if (!/^[A-Za-z_][A-Za-z0-9_]*$/.test(key) || /[\r\n]/.test(String(value))) {
      errors.push(`${key} 包含非法字符`)
    }
  }
  for (const field of ENV_FIELDS) {
    if (!field.required) continue
    const value = values[field.key]
    if (!value || value.trim().length === 0) {
      errors.push(`${field.label} 不能为空`)
    }
  }
  const jwt = values['JWT_SECRET']
  if (jwt && jwt.length < 32) {
    errors.push('JWT 签名密钥长度至少 32 字节')
  }
  return errors
}

export function generateJwtSecret(): string {
  // 使用操作系统 CSPRNG，避免 Math.random 的可预测性
  return randomBytes(48).toString('base64url')
}
