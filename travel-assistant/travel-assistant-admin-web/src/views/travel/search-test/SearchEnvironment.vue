<template>
  <el-card class="table-section" shadow="never">
    <div class="table-section__toolbar">
      <el-space wrap>
        <strong>向量服务</strong>
        <template v-if="status">
          <el-tag :type="status.enabled && status.ready ? 'success' : 'warning'">
            Qdrant {{ !status.enabled ? "未启用" : status.ready ? "就绪" : "未就绪" }}
          </el-tag>
          <el-tag :type="status.embeddingReady ? 'success' : 'warning'">
            Embedding {{ status.embeddingReady ? "已配置" : "未就绪" }}
          </el-tag>
        </template>
      </el-space>
      <div class="table-section__toolbar--actions">
        <el-button icon="refresh" :loading="action === 'check'" :disabled="!!action" @click="check">
          检查状态
        </el-button>
        <el-button
          v-if="canInitialize"
          type="primary"
          plain
          :loading="action === 'initialize'"
          :disabled="!!action || !status?.enabled || status.ready"
          @click="initialize"
        >
          初始化集合
        </el-button>
        <el-button
          v-if="canImport"
          type="primary"
          :loading="action === 'import'"
          :disabled="!!action"
          @click="importData"
        >
          导入旅游资料
        </el-button>
      </div>
    </div>
    <div class="status" aria-live="polite">
      <el-text v-if="status" type="info">{{ status.message }}</el-text>
      <el-text v-else-if="action === 'check'" type="info">正在检查向量服务…</el-text>
      <el-text v-else type="danger">无法读取服务状态，请稍后重新检查。</el-text>
      <el-space v-if="status?.collections?.length" wrap :size="16">
        <el-space v-for="collection in status.collections" :key="collection.name" wrap>
          <el-text :type="collection.ready ? 'success' : 'warning'">
            {{ collection.name }} · {{ collection.ready ? "就绪" : "未就绪" }}
          </el-text>
          <el-text type="info">{{ collection.message }}</el-text>
        </el-space>
      </el-space>
      <el-alert
        v-if="canImport && imported"
        type="success"
        :closable="false"
        :title="'主记录：新增 ' + imported.inserted + ' 条，跳过 ' + imported.skipped + ' 条'"
        :description="imported.message"
      />
      <el-alert v-if="error" type="warning" :title="error" :closable="false" />
    </div>
  </el-card>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, shallowRef, watch } from "vue";
import { ElMessageBox } from "element-plus";
import { hasPerm } from "@/utils/auth";
import TravelSearchTestAPI from "@/api/travel/search-test";
import type { TravelImportResult, TravelSearchStatus } from "@/types/api";

const emit = defineEmits<{ ready: [boolean]; imported: [] }>();
const canList = computed(() => hasPerm("travel:search-test:list"));
const canInitialize = computed(() => canList.value && hasPerm("travel:search-test:initialize"));
const resources = ["faq", "knowledge-base", "document", "sensitive-word"];
const canImport = computed(
  () =>
    canList.value &&
    resources.every(
      (name) => hasPerm("travel:" + name + ":list") && hasPerm("travel:" + name + ":create")
    )
);
const status = shallowRef<TravelSearchStatus>();
const imported = shallowRef<TravelImportResult>();
const action = ref<"check" | "initialize" | "import">();
const error = ref("");
const ready = computed(() =>
  Boolean(status.value?.enabled && status.value.ready && status.value.embeddingReady)
);
watch(ready, (value) => emit("ready", value), { immediate: true });

async function check() {
  if (!canList.value || action.value) return;
  action.value = "check";
  error.value = "";
  try {
    status.value = await TravelSearchTestAPI.status();
  } catch {
    status.value = undefined;
  } finally {
    action.value = undefined;
  }
}

async function initialize() {
  if (!canInitialize.value || action.value || !status.value?.enabled || status.value.ready) return;
  const ok = await ElMessageBox.confirm(
    "按后台配置创建缺失的问答和攻略集合，不删除或覆盖已有集合。确认继续？",
    "初始化 Qdrant 集合",
    { type: "warning", confirmButtonText: "确认初始化", cancelButtonText: "取消" }
  ).catch(() => false);
  if (!ok || !canInitialize.value || action.value) return;
  action.value = "initialize";
  error.value = "";
  try {
    status.value = await TravelSearchTestAPI.initialize();
  } catch {
    status.value = undefined;
    error.value = "初始化未完成，请重新检查服务状态。";
  } finally {
    action.value = undefined;
  }
}

async function importData() {
  if (!canImport.value || action.value) return;
  const ok = await ElMessageBox.confirm(
    "以当前管理员身份核对 49 条主记录：敏感词 10 条，长沙常见问答 12 条、知识库 6 个、攻略文档 21 篇。仅补齐缺失项，计数不含相似问法和文档片段。公开问法与攻略将发送到已配置的向量服务。" +
      (ready.value ? "" : "服务尚未就绪时，索引将保持待处理。") +
      "页面最多等待 5 分钟，确认导入？",
    "导入旅游资料",
    { type: "warning", confirmButtonText: "确认导入", cancelButtonText: "取消" }
  ).catch(() => false);
  if (!ok || !canImport.value || action.value) return;
  imported.value = undefined;
  error.value = "";
  action.value = "import";
  try {
    const response = await TravelSearchTestAPI.importData();
    if (canImport.value) {
      imported.value = response;
      emit("imported");
    }
  } catch {
    error.value = "未能确认导入结果，请先检查各管理页，再按需补齐。";
  } finally {
    action.value = undefined;
  }
}

onMounted(check);
</script>

<style scoped>
.status {
  display: grid;
  gap: 6px;
  overflow-wrap: anywhere;
}
</style>
