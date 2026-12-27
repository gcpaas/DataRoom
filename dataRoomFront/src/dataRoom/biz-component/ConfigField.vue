<script setup lang="ts">
import { QuestionFilled } from '@element-plus/icons-vue'

defineProps<{ label: string; hint: string }>()
</script>

<template>
  <div class="field" role="group" :aria-label="label">
    <div class="caption dr-config-panel__field-label">
      {{ label }}
      <el-tooltip :content="hint" placement="right-start" :fallback-placements="['left-start', 'bottom']" :show-after="200" :hide-after="0" :enterable="false">
        <button type="button" class="help" :aria-label="`${label}说明`">
          <el-icon><QuestionFilled /></el-icon>
        </button>
      </el-tooltip>
    </div>
    <slot />
  </div>
</template>

<style scoped>
.field {
  min-width: 0;
}
.caption {
  box-sizing: border-box;
  height: var(--caption-space);
  display: flex;
  align-items: center;
  gap: 4px;
  padding-bottom: 4px;
}
.help {
  display: inline-flex;
  align-items: center;
  padding: 2px;
  border: 0;
  background: none;
  color: var(--el-text-color-secondary);
  cursor: help;
}
.help:hover,
.help:focus-visible {
  color: var(--el-color-primary);
}
</style>
