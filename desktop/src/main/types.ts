export interface ComposeService {
  name: string
  state: string
  health?: string
  ports: string[]
}

export interface DockerStatus {
  available: boolean
  composeAvailable: boolean
  version?: string
  error?: string
}

export interface EnvField {
  key: string
  label: string
  required: boolean
  secret?: boolean
  placeholder?: string
  description?: string
}

export interface EnvValues {
  [key: string]: string
}

export interface AppState {
  isRunning: boolean
  services: ComposeService[]
  logs: string[]
  docker: DockerStatus
}

export interface ElectronAPI {
  checkDocker: () => Promise<DockerStatus>
  composeUp: () => Promise<void>
  composeDown: () => Promise<void>
  composePull: () => Promise<void>
  getServices: () => Promise<ComposeService[]>
  getLogs: () => Promise<string[]>
  openFrontend: () => Promise<void>
  openDockerInstall: () => Promise<void>
  readEnv: () => Promise<EnvValues>
  writeEnv: (values: EnvValues) => Promise<boolean>
  generateJwtSecret: () => Promise<string>
  validateEnv: (values: EnvValues) => Promise<string[]>
  getEnvFields: () => Promise<EnvField[]>
  onLog: (callback: (line: string) => void) => () => void
  onStatus: (callback: (state: Partial<AppState>) => void) => () => void
}

declare global {
  interface Window {
    electronAPI: ElectronAPI
  }
}
