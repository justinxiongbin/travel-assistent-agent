<template>
  <div class="about-page">
    <el-card shadow="hover">
      <template #header>
        <div class="card-header">
          <span>关于我们</span>
        </div>
      </template>
      <WangEditor v-model="content" height="500px" />
      <div class="about-page__actions">
        <el-button
          v-hasPerm="['operation:about:update']"
          type="primary"
          :loading="btnLoading"
          @click="handleSave"
        >
          保存
        </el-button>
      </div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from "vue";
import WangEditor from "@/components/WangEditor/index.vue";
import AboutInfoAPI from "@/api/operation/about-info";
import { ElMessage } from "element-plus";

const content = ref("");
const btnLoading = ref(false);

function loadData(): void {
  AboutInfoAPI.get().then((data) => {
    content.value = data.content || "";
  });
}

function handleSave(): void {
  if (!content.value) {
    ElMessage.warning("内容不能为空");
    return;
  }
  btnLoading.value = true;
  AboutInfoAPI.save({ content: content.value })
    .then(() => {
      ElMessage.success("保存成功");
    })
    .finally(() => {
      btnLoading.value = false;
    });
}

onMounted(() => {
  loadData();
});
</script>

<style lang="scss" scoped>
.about-page {
  padding: 16px;

  .card-header {
    font-size: 16px;
    font-weight: 600;
  }

  &__actions {
    margin-top: 16px;
    text-align: center;
  }
}

:global(.workspace-shell:not(.workspace-shell--mobile) .about-page) {
  padding-block-start: var(--workspace-content-top);
}
</style>
