<script setup lang="ts">
import { inject, ref } from 'vue'
import type { CanvasInst } from '../designer/types/CanvasInst'
import { DrConst } from '../constants/DrConst'
import type { BizChart } from '../components/DrBizComponent/install'
import type { BizItem } from './api'
import Catalog from './index.vue'

defineOptions({ name: 'BizComponentLibrary' })
const canvas = inject(DrConst.CANVAS_INST) as CanvasInst
const emit = defineEmits(['close'])
const visible = ref(true)
const selected = ref<BizItem>()
function insert() {
  if (!selected.value?.publishedRevision) return
  const chart = canvas.addChart('DrBizComponent') as BizChart
  chart.title = selected.value.name
  chart.props.bizComponentCode = selected.value.code
  canvas.commitChartAdd(chart, '新增业务组件')
  visible.value = false
}
</script>

<template>
  <el-dialog v-model="visible" title="业务组件" width="80%" @closed="emit('close')">
    <Catalog selectable @select="selected = $event" />
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :disabled="!selected" @click="insert">确定插入</el-button>
    </template>
  </el-dialog>
</template>
