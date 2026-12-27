import { z } from 'zod'

const key = z
  .string()
  .regex(/^[a-zA-Z_][a-zA-Z0-9_]*$/, '标识须使用英文字母、数字或下划线，不能以数字开头')
  .refine((value) => !(value in Object.prototype) && value !== 'prototype', '保留标识不可使用')
const label = z.string().trim().min(1)
// 旧版下拉选项只有字符串，读取时补齐显示名称，保留画布已保存的值。
const selectOption = z.preprocess(
  (option) => (typeof option === 'string' ? { label: option, value: option } : option),
  z.object({
    label: z.string().trim().min(1, '请填写选项名称'),
    value: z.string().refine((value) => value.trim().length > 0, '请填写选项值'),
  }),
)
const property = z
  .object({
    key,
    label,
    group: label.default('基础样式'),
    type: z.enum(['text', 'number', 'color', 'switch', 'select']),
    value: z.union([z.string(), z.number(), z.boolean()]),
    options: z.array(selectOption).refine((items) => new Set(items.map((item) => item.value)).size === items.length, '选项值不能重复').optional(),
    unit: z.string().optional(),
    pairColor: key.optional(),
  })
  .refine((p) => typeof p.value === (p.type === 'number' ? 'number' : p.type === 'switch' ? 'boolean' : 'string'), '默认值类型不匹配')
  .refine((p) => p.type !== 'select' || p.options?.some((option) => option.value === p.value), '默认值必须属于选项')

export const configSchema = z
  .object({
    properties: z.array(property).max(100),
    fields: z.array(z.object({ name: key, desc: label, required: z.boolean(), multiple: z.boolean() })).max(100),
    events: z.array(z.object({ name: label, method: key, desc: z.string(), paramsList: z.array(z.object({ name: key, desc: label, type: label })) })).max(100),
    mock: z.array(z.record(z.string(), z.unknown())).max(1000),
  })
  .refine(
    (c) => [c.properties.map((p) => p.key), c.fields.map((f) => f.name), c.events.map((e) => e.method)].every((keys) => new Set(keys).size === keys.length),
    '同类标识不能重复',
  )

export type Config = z.infer<typeof configSchema>
export type Definition = { source: string; config: Config }
export type Values = Record<string, string | number | boolean>

export function withDefaults(config: Config, overrides: Values = {}): Values {
  return Object.fromEntries(
    config.properties.map((p) => {
      const value = overrides[p.key]
      const valid = typeof value === typeof p.value && (p.type !== 'select' || p.options?.some((option) => option.value === value))
      return [p.key, valid ? value! : p.value]
    }),
  )
}

export function mapRows(config: Config, rows: unknown, bindings: Record<string, string[]>) {
  if (!Array.isArray(rows)) return []
  return rows.map((row) => {
    const mapped = { ...row }
    for (const field of config.fields) {
      const names = bindings[field.name]
      if (names?.length) mapped[field.name] = field.multiple ? names.map((name) => row?.[name]) : row?.[names[0]!]
    }
    return mapped
  })
}
