<template>
  <img class="workspace-brand-mark" :src="logo" alt="" aria-hidden="true" />
</template>

<script setup lang="ts">
const logo = `${import.meta.env.BASE_URL}favicon.svg`;
</script>

<style lang="scss" scoped>
.workspace-brand-mark {
  display: block;
  flex: 0 0 30px;
  width: 30px;
  height: 30px;
}
</style>
