import { spawn, type ChildProcessWithoutNullStreams } from 'node:child_process'
import { platform } from 'node:os'
import path from 'node:path'
import { app } from 'electron'
import type { ComposeService, DockerStatus } from './types'

const isWin = platform() === 'win32'
const SHELL = isWin ? 'powershell.exe' : '/bin/bash'
const SHELL_FLAG = isWin ? '-Command' : '-c'

function getProjectRoot(): string {
  // 开发时从 desktop/ 目录启动，项目根目录为其上一级；
  // 打包后 extraResources 位于 resources/ 下，与 app.asar 同级。
  if (app.isPackaged) {
    return path.dirname(app.getAppPath())
  }
  return path.join(app.getAppPath(), '..')
}

export function getComposeFile(): string {
  return path.join(getProjectRoot(), 'docker-compose.yml')
}

function execCommand(
  command: string,
  onData?: (data: string) => void,
  onError?: (data: string) => void
): Promise<{ code: number | null; stdout: string; stderr: string }> {
  return new Promise((resolve) => {
    const child = spawn(SHELL, [SHELL_FLAG, command], {
      cwd: getProjectRoot(),
      env: process.env,
    })

    let stdout = ''
    let stderr = ''

    child.stdout.on('data', (data: Buffer) => {
      const chunk = data.toString()
      stdout += chunk
      onData?.(chunk)
    })

    child.stderr.on('data', (data: Buffer) => {
      const chunk = data.toString()
      stderr += chunk
      onError?.(chunk)
    })

    child.on('close', (code) => {
      resolve({ code, stdout, stderr })
    })

    child.on('error', (error) => {
      resolve({ code: null, stdout, stderr: `${stderr}${error.message}` })
    })
  })
}

export async function checkDocker(): Promise<DockerStatus> {
  const status: DockerStatus = { available: false, composeAvailable: false }

  try {
    const docker = await execCommand('docker --version')
    if (docker.code === 0) {
      status.available = true
      status.version = docker.stdout.trim()
    } else {
      status.error = docker.stderr || 'Docker 命令执行失败'
      return status
    }
  } catch (e) {
    status.error = e instanceof Error ? e.message : '未检测到 Docker'
    return status
  }

  try {
    const compose = await execCommand('docker compose version')
    status.composeAvailable = compose.code === 0
  } catch {
    status.composeAvailable = false
  }

  return status
}

let activeProcess: ChildProcessWithoutNullStreams | null = null

export function composeUp(
  onData: (data: string) => void,
  onError: (data: string) => void
): ChildProcessWithoutNullStreams {
  if (activeProcess) {
    return activeProcess
  }

  const child = spawn(SHELL, [SHELL_FLAG, 'docker compose up -d --build'], {
    cwd: getProjectRoot(),
    env: process.env,
  })
  activeProcess = child

  child.stdout.on('data', (data: Buffer) => onData(data.toString()))
  child.stderr.on('data', (data: Buffer) => onError(data.toString()))

  child.on('close', () => {
    activeProcess = null
  })

  return child
}

export async function composeDown(): Promise<void> {
  await execCommand('docker compose down')
  activeProcess = null
}

export async function composePull(
  onData?: (data: string) => void,
  onError?: (data: string) => void
): Promise<void> {
  await execCommand('docker compose pull', onData, onError)
}

function parseServiceLine(line: string): ComposeService | null {
  try {
    const item = JSON.parse(line) as Record<string, unknown>
    const service: ComposeService = {
      name: String(item.Name || item.Service || item.service || ''),
      state: String(item.State || 'unknown'),
      ports: Array.isArray(item.Ports)
        ? item.Ports.map(String)
        : item.Ports
          ? [String(item.Ports)]
          : [],
    }
    if (item.Health) {
      service.health = String(item.Health)
    }
    return service
  } catch {
    return null
  }
}

export async function getServices(): Promise<ComposeService[]> {
  const result = await execCommand('docker compose ps --format json')
  if (result.code !== 0 || !result.stdout.trim()) {
    return []
  }

  try {
    const lines = result.stdout.trim().split('\n').filter(Boolean)
    return lines.map(parseServiceLine).filter((s): s is ComposeService => s !== null)
  } catch {
    return []
  }
}

export function getActiveProcess(): ChildProcessWithoutNullStreams | null {
  return activeProcess
}
