<script setup lang="ts">
import { computed, shallowRef, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useDrComponent } from '../../hooks/use-dr-component'
import BizRuntime from '../../biz-component/BizRuntime.vue'
import { useDefinition } from '../../biz-component/useDefinition'
import { mapRows } from '../../biz-component/definition'
import type { BizChart } from './install'

defineOptions({ name: 'DrBizComponent' })
const { chart } = defineProps<{ chart: BizChart }>()
const { definition, error } = useDefinition(() => chart)
const route = useRoute()
const data = shallowRef<unknown>()
const { canvasInst, expose } = useDrComponent({
  chart,
  changeData: (value) => {
    data.value = value
  },
})
defineExpose(expose)
watch(
  () => chart.dataset.code,
  () => {
    data.value = undefined
  },
)
const rows = computed(() => {
  if (!definition.value || (!chart.dataset.code && data.value === undefined)) return undefined
  return mapRows(definition.value.config, data.value, chart.dataset.fields)
})
const trigger = (method: string, payload: unknown) => canvasInst.triggerChartBehavior(chart.id, method, payload)
</script>

<template>
  <div class="dr-biz-component" :class="{ designing: ['pageDesigner', 'visualScreenDesigner'].includes(String(route.name)) }">
    <BizRuntime v-if="definition" :key="chart.props.bizComponentCode" :definition="definition" :values="chart.props.values" :rows="rows" @behavior="trigger" />
    <span v-else>{{ error || '正在加载业务组件…' }}</span>
  </div>
</template>

<style scoped>
.dr-biz-component {
  width: 100%;
  height: 100%;
  overflow: hidden;
}
.designing {
  pointer-events: none;
}
</style>
