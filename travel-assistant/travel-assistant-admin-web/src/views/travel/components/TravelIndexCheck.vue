<template>
  <el-space wrap>
    <el-button type="primary" plain size="small" :loading="loading" @click="check">
      核对向量
    </el-button>
    <el-text v-if="outdated" type="warning">批次已更新，请刷新后再次核对</el-text>
    <template v-else-if="result">
      <el-text>
        第 {{ result.revision }} 批 · 应有 {{ result.expected }} 条 · 实有
        {{ result.actual ?? "未知" }}
      </el-text>
      <el-text type="info">{{ result.message }}</el-text>
    </template>
    <el-text v-else-if="failed" type="danger">核对失败，请稍后重试</el-text>
    <el-text v-else type="info">按当前批次比对 MySQL 与 Qdrant 数量</el-text>
  </el-space>
</template>

<script setup lang="ts">
import { computed, ref, shallowRef, watch } from "vue";
import { hasPerm } from "@/utils/auth";
import TravelSearchTestAPI from "@/api/travel/search-test";
import type { TravelIndexCheckResult } from "@/types/api";

const props = defineProps<{
  mode: "FAQ" | "DOCUMENT";
  id: string;
  revision: number;
  state: number;
}>();
const loading = ref(false);
const failed = ref(false);
const result = shallowRef<TravelIndexCheckResult>();
const outdated = computed(() => result.value && result.value.revision !== props.revision);
const allowed = computed(() =>
  hasPerm(props.mode === "FAQ" ? "travel:faq:list" : "travel:document:list")
);
let request = 0;
watch([() => props.id, () => props.revision, () => props.state, allowed], () => {
  request++;
  result.value = undefined;
  loading.value = failed.value = false;
});

async function check() {
  if (!allowed.value || loading.value) return;
  loading.value = true;
  failed.value = false;
  result.value = undefined;
  const current = ++request;
  try {
    const response = await TravelSearchTestAPI.checkIndex(props.mode, props.id);
    if (current === request && allowed.value) result.value = response;
  } catch {
    if (current === request) failed.value = true;
  } finally {
    if (current === request) loading.value = false;
  }
}
</script>
