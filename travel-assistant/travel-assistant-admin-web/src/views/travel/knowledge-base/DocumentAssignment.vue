<template>
  <el-dialog
    v-model="visible"
    title="调整分类归属"
    width="min(540px, 94vw)"
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :show-close="!saving"
    @closed="emit('close')"
  >
    <el-form v-loading="loading" label-width="90px" @submit.prevent="submit">
      <el-form-item label="攻略文档">
        <span class="document-name">{{ document.fileName }}</span>
      </el-form-item>
      <el-form-item label="当前归属">
        {{ source ? baseLabel(source) : document.knowledgeBaseName }}
      </el-form-item>
      <el-form-item label="目标类型">
        <el-select
          v-model="targetId"
          placeholder="请选择同城的其他知识库"
          :disabled="saving || !available"
        >
          <el-option
            v-for="option in options"
            :key="option.name"
            :label="option.label"
            :value="option.id"
            :disabled="option.disabled"
          />
        </el-select>
      </el-form-item>
    </el-form>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-alert
      v-else-if="!loading && !available"
      title="请先为该城市新增或启用其他类型的知识库。"
      type="warning"
      :closable="false"
    />
    <el-text v-else type="info" size="small">
      保留原件，{{
        document.status === 1 ? "文档启用后" : "调整后"
      }}将重建索引。就绪前暂不可检索，可能产生向量服务费用。
    </el-text>
    <template #footer>
      <el-button type="primary" :disabled="!validTarget" :loading="saving" @click="submit">
        确认调整
      </el-button>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, shallowRef } from "vue";
import { ElMessage } from "element-plus";
import TravelKnowledgeBaseAPI from "@/api/travel/knowledge-base";
import TravelDocumentAPI from "@/api/travel/document";
import type { TravelKnowledgeBaseItem, TravelDocumentItem } from "@/types/api";
import { baseLabel, demandTypes, getCityBases } from "./demandTypes";

const props = defineProps<{ document: TravelDocumentItem; base?: TravelKnowledgeBaseItem }>();
const emit = defineEmits<{ close: []; changed: [] }>();
const visible = ref(true);
const loading = ref(true);
const saving = ref(false);
const error = ref("");
const source = shallowRef<TravelKnowledgeBaseItem>();
const bases = shallowRef<TravelKnowledgeBaseItem[]>([]);
const targetId = ref<string>();
const options = computed(() =>
  demandTypes.map((name) => {
    const item = bases.value.find((base) => base.name === name);
    const reason = !item
      ? "未建库"
      : item.id === props.document.knowledgeBaseId
        ? "当前"
        : item.status !== 0
          ? "停用"
          : "";
    return {
      name,
      id: item?.id ?? name,
      disabled: !!reason,
      label: reason ? name + "（" + reason + "）" : name,
    };
  })
);
const available = computed(() => options.value.some((item) => !item.disabled));
const validTarget = computed(() =>
  options.value.some((item) => !item.disabled && item.id === targetId.value)
);

onMounted(async () => {
  try {
    const id = props.document.knowledgeBaseId;
    const current = props.base ?? (await TravelKnowledgeBaseAPI.getFormData(id));
    if (!current?.districtId || current.id !== id) {
      error.value = "当前归属已变化，请刷新文档列表。";
      return;
    }
    source.value = current;
    bases.value = await getCityBases(current.districtId);
  } catch {
    error.value = "无法加载当前城市的知识库，请关闭后重试。";
  } finally {
    loading.value = false;
  }
});

async function submit() {
  if (!validTarget.value || !targetId.value || saving.value || !visible.value) return;
  saving.value = true;
  try {
    const doc = props.document;
    await TravelDocumentAPI.changeKnowledgeBase(doc.id, doc.knowledgeBaseId, targetId.value);
    ElMessage.success(
      doc.status === 1 ? "归属已调整，启用后重建索引" : "归属已调整，索引将在后台重建"
    );
    visible.value = false;
    emit("changed");
  } finally {
    saving.value = false;
  }
}
</script>

<style scoped>
.document-name {
  overflow-wrap: anywhere;
}
</style>
