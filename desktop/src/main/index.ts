import { app, BrowserWindow, ipcMain, shell } from 'electron'
import path from 'node:path'
import store from './store'
import {
  checkDocker,
  composeUp,
  composeDown,
  composePull,
  getServices,
  getActiveProcess,
} from './docker'
import { readEnv, writeEnv, validateEnv, generateJwtSecret, ENV_FIELDS } from './env-manager'
import type { ComposeService, EnvValues } from './types'

let mainWindow: BrowserWindow | null = null
let statusTimer: NodeJS.Timeout | null = null
let logBuffer: string[] = []
const MAX_LOG_LINES = 500

function createWindow(): void {
  const width = store.get('windowWidth', 1200)
  const height = store.get('windowHeight', 800)

  mainWindow = new BrowserWindow({
    width,
    height,
    minWidth: 900,
    minHeight: 600,
    title: 'AgentCraft-Claw',
    icon: path.join(__dirname, '../../build/icon.ico'),
    webPreferences: {
      preload: path.join(__dirname, '../preload/index.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  })

  if (process.env['ELECTRON_RENDERER_URL']) {
    mainWindow.loadURL(process.env['ELECTRON_RENDERER_URL'])
  } else {
    mainWindow.loadFile(path.join(__dirname, '../renderer/index.html'))
  }

  mainWindow.on('closed', () => {
    mainWindow = null
  })

  mainWindow.on('resize', () => {
    const [w, h] = mainWindow?.getSize() ?? [1200, 800]
    store.set('windowWidth', w)
    store.set('windowHeight', h)
  })
}

function pushLog(line: string): void {
  logBuffer.push(...line.split('\n').filter((l) => l.trim().length > 0))
  if (logBuffer.length > MAX_LOG_LINES) {
    logBuffer = logBuffer.slice(logBuffer.length - MAX_LOG_LINES)
  }
  mainWindow?.webContents.send('log', line)
}

function pushStatus(services: ComposeService[], isRunning: boolean): void {
  mainWindow?.webContents.send('status', { services, isRunning })
}

async function updateStatus(): Promise<void> {
  const services = await getServices()
  const isRunning = services.some((s) => s.state === 'running')
  pushStatus(services, isRunning)
}

function startPolling(): void {
  if (statusTimer) return
  void updateStatus()
  statusTimer = setInterval(() => {
    void updateStatus()
  }, 3000)
}

function stopPolling(): void {
  if (statusTimer) {
    clearInterval(statusTimer)
    statusTimer = null
  }
}

app.whenReady().then(() => {
  createWindow()
  startPolling()

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow()
  })
})

app.on('window-all-closed', () => {
  stopPolling()
  if (process.platform !== 'darwin') {
    app.quit()
  }
})

app.on('before-quit', () => {
  stopPolling()
  const proc = getActiveProcess()
  if (proc) {
    proc.kill('SIGTERM')
  }
})

// ===================== IPC handlers =====================

ipcMain.handle('check-docker', async () => {
  return checkDocker()
})

ipcMain.handle('compose-up', async () => {
  logBuffer = []
  composeUp(
    (data) => pushLog(data),
    (data) => pushLog(data)
  )
})

ipcMain.handle('compose-down', async () => {
  await composeDown()
  pushLog('[AgentCraft] 已停止所有服务')
})

ipcMain.handle('compose-pull', async () => {
  await composePull(
    (data) => pushLog(data),
    (data) => pushLog(data)
  )
})

ipcMain.handle('get-services', async () => {
  return getServices()
})

ipcMain.handle('get-logs', async () => {
  return logBuffer
})

ipcMain.handle('open-frontend', async () => {
  await shell.openExternal('http://localhost')
})

ipcMain.handle('open-docker-install', async () => {
  await shell.openExternal('https://www.docker.com/products/docker-desktop/')
})

ipcMain.handle('read-env', async () => {
  return readEnv()
})

ipcMain.handle('write-env', async (_, values: EnvValues) => {
  const errors = validateEnv(values)
  if (errors.length > 0) {
    return false
  }
  return writeEnv(values)
})

ipcMain.handle('generate-jwt-secret', async () => {
  return generateJwtSecret()
})

ipcMain.handle('validate-env', async (_, values: EnvValues) => {
  return validateEnv(values)
})

ipcMain.handle('get-env-fields', async () => {
  return ENV_FIELDS
})
