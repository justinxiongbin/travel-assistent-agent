<template>
  <el-autocomplete
    v-model="category"
    :fetch-suggestions="suggest"
    placeholder="选择或输入分类"
    maxlength="50"
    clearable
    style="width: 100%"
  />
</template>

<script setup lang="ts">
const category = defineModel<string>({ default: "" });
const props = defineProps<{ rows?: { category?: string }[] }>();

function suggest(keyword: string, callback: (items: { value: string }[]) => void) {
  const existing = (props.rows ?? []).map((row) => row.category ?? "");
  const common = ["交通", "预约", "门票", "开放时间", "行程", "预算", "美食"];
  const values = [...new Set([...existing, ...common])];
  callback(
    values.filter((value) => value && value.includes(keyword.trim())).map((value) => ({ value }))
  );
}
</script>
