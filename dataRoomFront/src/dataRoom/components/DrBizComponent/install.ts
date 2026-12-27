import { defineAsyncComponent } from 'vue'
import type { Values } from '../../biz-component/definition'
import type { PageType } from '../../constants/PageType'
import type { ChartConfig } from '../type/ChartConfig'
import type { Behavior } from '../type/Behavior'
import type { ChartDatasetField } from '../type/ChartDatasetField'
import { createChartConfig } from '../type/define'

export interface PropsInterface {
  bizComponentCode: string
  values: Values
}
export type BizChart = ChartConfig<PropsInterface>
export const component = defineAsyncComponent(() => import('./index.vue'))
export const controlPanel = defineAsyncComponent(() => import('./panel/index.vue'))
export const getInstance = (pageType: PageType): BizChart =>
  createChartConfig<PropsInterface>('DrBizComponent', { bizComponentCode: '', values: {} }, { title: '业务组件', w: 420, h: 260 }, pageType, { w: 6, h: 6 })
export const behaviors: Behavior[] = []
export const datasetFields: ChartDatasetField[] = []
