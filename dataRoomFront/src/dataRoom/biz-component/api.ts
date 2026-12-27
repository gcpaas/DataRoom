import request from '@/dataRoom/utils/request'
import type { Definition } from './definition'

export interface BizItem {
  code: string
  name: string
  parentCode: string
  kind: 'directory' | 'component'
  thumbnail?: string
  revision: number
  publishedRevision?: number
  draft?: Definition
  published?: Definition
}

const base = '/dataRoom/bizComponent'
export const bizApi = {
  list: () => request.get<BizItem[]>(`${base}/list`),
  detail: (code: string) => request.get<BizItem>(`${base}/detail/${encodeURIComponent(code)}`),
  runtime: (code: string, pageCode: string) => request.get<Definition>(`${base}/runtime/${encodeURIComponent(code)}`, { pageCode }),
  save: ({ code, name, parentCode, kind, revision, thumbnail }: Partial<BizItem>, draft?: Definition, publish = false) =>
    request.post<string>(`${base}/save`, { code, name, parentCode, kind, revision, thumbnail, draft, publish }),
  remove: (code: string) => request.post<boolean>(`${base}/delete/${encodeURIComponent(code)}`),
}
