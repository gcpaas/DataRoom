import bar from './bar.vue.txt?raw'
import border from './border.vue.txt?raw'
import type { Definition } from '../definition'

export const templates = { bar: 'ECharts 柱状图', border: '装饰框' }
export type TemplateKey = keyof typeof templates

export function createTemplate(type: TemplateKey): Definition {
  const theme = getComputedStyle(document.documentElement)
  const color = theme.getPropertyValue('--el-color-primary').trim()
  if (type === 'border')
    return {
      source: border,
      config: {
        properties: [
          { group: '边框', key: 'width', label: '边框宽度', type: 'number', value: 2, unit: 'px', pairColor: 'color' },
          { group: '边框', key: 'color', label: '边框颜色', type: 'color', value: color },
          {
            group: '边框', key: 'line', label: '线型', type: 'select', value: 'solid',
            options: [
              { label: '实线', value: 'solid' },
              { label: '虚线', value: 'dashed' },
              { label: '点线', value: 'dotted' },
            ],
          },
          { group: '边框', key: 'radius', label: '圆角', type: 'number', value: 8, unit: 'px' },
          { group: '边框', key: 'background', label: '背景颜色', type: 'color', value: '' },
        ],
        fields: [],
        mock: [],
        events: [{ name: '单击', method: 'click', desc: '单击装饰框', paramsList: [] }],
      },
    }
  return {
    source: bar,
    config: {
      properties: [
        { group: '柱形', key: 'color', label: '柱子颜色', type: 'color', value: color },
        { group: '柱形', key: 'width', label: '最大宽度', type: 'number', value: 36, unit: 'px' },
        { group: '柱形', key: 'radius', label: '圆角', type: 'number', value: 4, unit: 'px' },
        { group: '柱形', key: 'label', label: '数值标签', type: 'switch', value: true },
        { group: '坐标轴', key: 'axis', label: '显示轴线', type: 'switch', value: true },
      ],
      fields: [
        { name: 'category', desc: '维度', required: true, multiple: false },
        { name: 'amount', desc: '指标', required: true, multiple: false },
      ],
      mock: [32, 68, 48, 96, 58, 76].map((amount, i) => ({ category: `${i + 1}月`, amount })),
      events: [
        {
          name: '单击',
          method: 'click',
          desc: '单击柱子',
          paramsList: [
            { name: 'category', desc: '维度', type: 'string' },
            { name: 'amount', desc: '指标', type: 'number' },
          ],
        },
      ],
    },
  }
}
