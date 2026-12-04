import { marked } from 'marked'
import DOMPurify from 'dompurify'

export function renderMarkdown(md?: string | null): string {
  if (!md) return ''
  return DOMPurify.sanitize(marked.parse(md, { async: false }) as string)
}

/** 把 [[标题]] / [[标题|别名]] 渲染为可点击的笔记链接（data-note 属性由页面拦截点击） */
export function renderNoteMarkdown(md: string | null | undefined, existing: Set<string>): string {
  if (!md) return ''
  const linked = md.replace(
    /\[\[([^[\]|]{1,200})(?:\|([^[\]]{1,200}))?\]\]/g,
    (_m, rawTitle: string, alias?: string) => {
      const title = rawTitle.trim()
      const label = (alias || title).trim()
      const cls = existing.has(title) ? 'wikilink' : 'wikilink missing'
      return `<a href="#" class="${cls}" data-note="${escapeAttr(title)}">${escapeHtml(label)}</a>`
    }
  )
  return DOMPurify.sanitize(marked.parse(linked, { async: false }) as string, { ADD_ATTR: ['data-note'] })
}

/** 生成合法的笔记标题：单行、去掉 [[ ]]、限长 */
export function toNoteTitle(text: string | null | undefined, fallback: string, max = 80): string {
  const t = (text || '')
    .replace(/\[\[|\]\]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, max)
  return t || fallback
}

function escapeHtml(s: string) {
  return s.replace(
    /[&<>"']/g,
    (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c] as string
  )
}

function escapeAttr(s: string) {
  return escapeHtml(s)
}

export function formatRelative(time?: string | null): string {
  if (!time) return ''
  const t = new Date(time.replace(' ', 'T')).getTime()
  if (Number.isNaN(t)) return time
  const diff = (Date.now() - t) / 1000
  if (diff < 60) return '刚刚'
  if (diff < 3600) return `${Math.floor(diff / 60)} 分钟前`
  if (diff < 86400) return `${Math.floor(diff / 3600)} 小时前`
  if (diff < 86400 * 30) return `${Math.floor(diff / 86400)} 天前`
  return time.slice(0, 10)
}
