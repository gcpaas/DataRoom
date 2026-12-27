import { inject, shallowRef, watch } from 'vue'
import { useRoute } from 'vue-router'
import type { ChartConfig } from '../components/type/ChartConfig'
import type { BizChart } from '../components/DrBizComponent/install'
import { DrConst } from '../constants/DrConst'
import { bizApi } from './api'
import { configSchema, type Definition } from './definition'

// 仅在同一画布生命周期内共享请求；重新打开页面时重新获取发布版本。
const caches = new WeakMap<object, Map<string, Promise<Definition>>>()
export function useDefinition(chart: () => ChartConfig<unknown>) {
  const canvas = inject(DrConst.CANVAS_INST) as object
  const route = useRoute()
  const definition = shallowRef<Definition>()
  const error = shallowRef('')
  watch(
    () => (chart().type === 'DrBizComponent' ? (chart() as BizChart).props.bizComponentCode : ''),
    async (code, _, cleanup) => {
      definition.value = undefined
      error.value = ''
      if (!code) return
      let active = true
      cleanup(() => {
        active = false
      })
      const cache = caches.get(canvas) ?? new Map<string, Promise<Definition>>()
      caches.set(canvas, cache)
      if (!cache.has(code)) {
        cache.set(
          code,
          bizApi.runtime(code, String(route.params.pageCode ?? '')).then((d) => ({ source: d.source, config: configSchema.parse(d.config) })),
        )
      }
      try {
        const result = await cache.get(code)
        if (active) definition.value = result
      } catch (e) {
        cache.delete(code)
        if (active) error.value = String(e)
      }
    },
    { immediate: true },
  )
  return { definition, error }
}
