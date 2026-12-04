import { contextBridge, ipcRenderer } from 'electron'
import type { ComposeService, DockerStatus, EnvField, EnvValues, ElectronAPI } from '../main/types'

const api: ElectronAPI = {
  checkDocker: () => ipcRenderer.invoke('check-docker') as Promise<DockerStatus>,
  composeUp: () => ipcRenderer.invoke('compose-up'),
  composeDown: () => ipcRenderer.invoke('compose-down'),
  composePull: () => ipcRenderer.invoke('compose-pull'),
  getServices: () => ipcRenderer.invoke('get-services') as Promise<ComposeService[]>,
  getLogs: () => ipcRenderer.invoke('get-logs') as Promise<string[]>,
  openFrontend: () => ipcRenderer.invoke('open-frontend'),
  openDockerInstall: () => ipcRenderer.invoke('open-docker-install'),
  readEnv: () => ipcRenderer.invoke('read-env') as Promise<EnvValues>,
  writeEnv: (values: EnvValues) =>
    ipcRenderer.invoke('write-env', values) as Promise<boolean>,
  generateJwtSecret: () => ipcRenderer.invoke('generate-jwt-secret') as Promise<string>,
  validateEnv: (values: EnvValues) =>
    ipcRenderer.invoke('validate-env', values) as Promise<string[]>,
  getEnvFields: () => ipcRenderer.invoke('get-env-fields') as Promise<EnvField[]>,
  onLog: (callback: (line: string) => void) => {
    const handler = (_: unknown, line: string) => callback(line)
    ipcRenderer.on('log', handler)
    return () => ipcRenderer.removeListener('log', handler)
  },
  onStatus: (callback: (state: { services?: ComposeService[]; isRunning?: boolean }) => void) => {
    const handler = (_: unknown, state: { services?: ComposeService[]; isRunning?: boolean }) =>
      callback(state)
    ipcRenderer.on('status', handler)
    return () => ipcRenderer.removeListener('status', handler)
  },
}

contextBridge.exposeInMainWorld('electronAPI', api)
