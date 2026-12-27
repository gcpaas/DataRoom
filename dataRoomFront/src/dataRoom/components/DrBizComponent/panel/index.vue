<script setup lang="ts">
import { computed } from 'vue'
import ConfigCollapse from '../../../designer/components/ConfigCollapse.vue'
import ConfigCollapseItem from '../../../designer/components/ConfigCollapseItem.vue'
import DrFieldRow from '../../../designer/components/DrFieldRow.vue'
import DrNumberField from '../../../designer/components/DrNumberField.vue'
import DrColorField from '../../../designer/components/DrColorField.vue'
import DrSelectField from '../../../designer/components/DrSelectField.vue'
import DrInputField from '../../../designer/components/DrInputField.vue'
import { useDefinition } from '../../../biz-component/useDefinition'
import { withDefaults as resolveOptions, type Config } from '../../../biz-component/definition'
import type { BizChart } from '../install'

defineOptions({ name: 'DrBizComponentControlPanel' })
const { chart } = defineProps<{ chart: BizChart }>()
const chartConfig = computed(() => chart)
const { definition } = useDefinition(() => chart)
const options = computed(() => (definition.value ? resolveOptions(definition.value.config, chart.props.values) : {}))
const groups = computed(() => {
  const fields = definition.value?.config.properties ?? []
  return [...new Set(fields.map((p) => p.group))].map((name) => {
    const members = fields.filter((p) => p.group === name)
    const paired = new Set(members.filter((p) => p.type === 'number').map((p) => p.pairColor))
    const rows = members
      .filter((p) => p.type !== 'color' || !paired.has(p.key))
      .map((field) => ({
        field,
        color: field.type === 'number' ? members.find((p) => p.type === 'color' && p.key === field.pairColor) : undefined,
      }))
    return { name, rows }
  })
})
type Property = Config['properties'][number]
function update(field: Property, value: Property['value']) {
  const overrides = chartConfig.value.props.values
  if (value === field.value) delete overrides[field.key]
  else overrides[field.key] = value
}
</script>

<template>
  <div class="dr-config-panel">
    <el-form v-if="definition" class="dr-config-panel__form" :model="chartConfig" label-width="72px" label-position="left">
      <ConfigCollapse class="dr-config-panel__section" :model-value="groups[0]?.name">
        <ConfigCollapseItem v-for="group in groups" :key="group.name" :name="group.name" :title="group.name">
          <template v-for="{ field, color } in group.rows" :key="field.key">
            <DrFieldRow v-if="color" :label="field.label" paired variant="number-color">
              <template #first>
                <DrNumberField
                  class="dr-config-panel__control"
                  :model-value="Number(options[field.key])"
                  :aria-label="field.label"
                  @update:model-value="update(field, $event ?? field.value)"
                >
                  <template v-if="field.unit" #suffix>{{ field.unit }}</template>
                </DrNumberField>
              </template>
              <template #second>
                <DrColorField :model-value="String(options[color.key])" show-alpha :aria-label="color.label" @update:model-value="update(color, $event ?? '')" />
              </template>
            </DrFieldRow>
            <DrFieldRow v-else :label="field.label">
              <DrNumberField
                v-if="field.type === 'number'"
                class="dr-config-panel__control"
                :model-value="Number(options[field.key])"
                :aria-label="field.label"
                @update:model-value="update(field, $event ?? field.value)"
              >
                <template v-if="field.unit" #suffix>{{ field.unit }}</template>
              </DrNumberField>
              <DrColorField
                v-else-if="field.type === 'color'"
                :model-value="String(options[field.key])"
                show-alpha
                :aria-label="field.label"
                @update:model-value="update(field, $event ?? '')"
              />
              <el-switch v-else-if="field.type === 'switch'" :model-value="options[field.key]" :aria-label="field.label" @update:model-value="update(field, $event)" />
              <DrSelectField v-else-if="field.type === 'select'" :model-value="options[field.key]" :aria-label="field.label" @update:model-value="update(field, $event)">
                <el-option v-for="option in field.options" :key="option.value" :value="option.value" :label="option.label" />
              </DrSelectField>
              <DrInputField v-else :model-value="String(options[field.key])" :aria-label="field.label" @update:model-value="update(field, $event)" />
            </DrFieldRow>
          </template>
        </ConfigCollapseItem>
      </ConfigCollapse>
    </el-form>
  </div>
</template>
