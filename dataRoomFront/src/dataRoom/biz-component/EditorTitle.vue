<template>
  <strong class="editor-title dr-config-panel__section-title"><slot /></strong>
</template>

<style scoped>
.editor-title {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
}
.editor-title::before {
  content: '';
  width: 3px;
  height: 14px;
  border-radius: 2px;
  background: var(--el-color-primary);
}
</style>
