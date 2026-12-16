<template>
  <a v-if="href" :href="href" target="_blank" rel="noopener noreferrer">{{ source }}</a>
  <span v-else>{{ source || "未填写" }}</span>
</template>

<script setup lang="ts">
import { computed } from "vue";

const props = defineProps<{ source?: string }>();
const href = computed(() => {
  const candidate = props.source?.trim().match(/(?:^|\s)(https?:\/\/\S+)$/i)?.[1];
  if (!candidate) return undefined;
  try {
    const url = new URL(candidate);
    if (!url.username && !url.password) return url.href;
  } catch {
    // 不是有效网址时按普通资料来源显示。
  }
  return undefined;
});
</script>

<style scoped>
a {
  color: var(--el-color-primary);
  text-decoration: underline;
}
</style>
