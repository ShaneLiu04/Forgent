/**
 * Yjs 与 y-protocols 的类型占位声明
 *
 * 当前协同编辑模块尚未正式接入运行时依赖，为避免 `vue-tsc` 因缺少模块声明而报错，
 * 提供最小化类型占位。后续接入真实 Yjs 时，可替换为官方类型包或安装 `yjs`/`y-protocols`。
 */
declare module 'yjs' {
  export class Doc {
    constructor()
    getText(name: string): any
    on(event: string, handler: (...args: any[]) => void): void
    off(event: string, handler: (...args: any[]) => void): void
    transact(fn: () => void): void
    destroy(): void
  }
  export function applyUpdate(doc: Doc, update: Uint8Array, origin?: any): void
  export function encodeStateAsUpdate(doc: Doc): Uint8Array
}

declare module 'y-protocols/awareness' {
  import { Doc } from 'yjs'

  export class Awareness {
    constructor(doc: Doc)
    states: Map<number, Record<string, any>>
    setLocalState(state: Record<string, any> | null): void
    getLocalState(): Record<string, any> | null
    getStates(): Map<number, Record<string, any>>
    on(event: string, handler: (...args: any[]) => void): void
    off(event: string, handler: (...args: any[]) => void): void
    emit(event: string, ...args: any[]): void
    destroy(): void
  }
}
