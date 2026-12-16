<template>
  <div v-if="canList" ref="panel" class="table-section document-panel">
    <div class="table-section__toolbar">
      <h3>攻略文档</h3>
      <div class="table-section__toolbar--actions">
        <el-button icon="refresh" :disabled="loading || saving" @click="refreshProgress">
          刷新进度
        </el-button>
        <el-button
          v-if="hasPerm('travel:search-test:list') && router.hasRoute('TravelSearchTest')"
          icon="search"
          :disabled="base?.status === 1"
          @click="openTest"
        >
          检索测试
        </el-button>
        <el-button
          v-if="canReadBases"
          v-hasPerm="['travel:document:create']"
          type="primary"
          icon="upload"
          :disabled="saving || (!!base && (base.status === 1 || !demandTypes.includes(base.name)))"
          @click="openUpload"
        >
          上传文档
        </el-button>
      </div>
    </div>
    <el-text v-if="!canReadBases && hasPerm('travel:document:create')" type="info">
      上传文档需分配「知识库管理 → 查看」权限
    </el-text>
    <el-text v-if="base?.status === 1" type="warning">
      此知识库已停用，不能上传文档或参与检索。
    </el-text>
    <el-text v-else-if="base && !demandTypes.includes(base.name)" type="warning">
      旧分类不再接收上传，请先将文档调整至同城的六类知识库。
    </el-text>
    <el-form :model="queryParams" class="document-filters" @submit.prevent="handleQuery">
      <el-input
        v-model.trim="queryParams.keywords"
        aria-label="文件名"
        placeholder="输入文件名"
        clearable
      />
      <el-select
        v-model="queryParams.indexState"
        aria-label="索引阶段"
        placeholder="全部阶段"
        clearable
      >
        <el-option
          v-for="(state, value) in indexStates"
          :key="value"
          :label="state"
          :value="value"
        />
      </el-select>
      <el-select
        v-model="queryParams.status"
        aria-label="文档状态"
        placeholder="全部状态"
        clearable
      >
        <el-option label="启用" :value="0" />
        <el-option label="停用" :value="1" />
      </el-select>
      <div class="search-buttons">
        <el-button type="primary" icon="search" native-type="submit">搜索</el-button>
        <el-button icon="refresh" @click="handleResetQuery">重置</el-button>
      </div>
    </el-form>
    <DefineActions v-slot="{ id, status, indexState }">
      <el-button
        v-hasPerm="['travel:document:list']"
        type="primary"
        size="small"
        link
        :disabled="saving"
        @click="showDetail(id)"
      >
        查看片段
      </el-button>
      <el-button
        v-if="canAssign"
        type="primary"
        size="small"
        link
        :disabled="saving || ![4, 5].includes(indexState)"
        :title="indexState < 4 ? '请等待当前索引处理完成' : '调整文档所属的同城知识库'"
        @click="openAssignment(id)"
      >
        调整归属
      </el-button>
      <el-button
        v-hasPerm="['travel:document:status']"
        type="primary"
        size="small"
        link
        :disabled="saving"
        @click="changeRow(id, 'status')"
      >
        {{ status === 0 ? "停用" : "启用" }}
      </el-button>
      <el-button
        v-hasPerm="['travel:document:reindex']"
        type="primary"
        size="small"
        link
        :disabled="saving"
        @click="changeRow(id, 'reindex')"
      >
        重建索引
      </el-button>
      <el-button
        v-hasPerm="['travel:document:delete']"
        type="danger"
        size="small"
        link
        :disabled="saving"
        @click="changeRow(id, 'delete')"
      >
        删除
      </el-button>
    </DefineActions>
    <el-table
      v-loading="loading"
      :data="pageData"
      row-key="id"
      class="table-section__content"
      border
      highlight-current-row
      empty-text="暂无符合条件的攻略文档"
    >
      <el-table-column prop="fileName" label="文件名" min-width="210">
        <template #default="{ row }">
          <div class="file-name" :title="row.fileName">{{ row.fileName }}</div>
          <div class="file-meta">
            <span v-if="!base && row.knowledgeBaseName">
              {{ [row.cityName, row.knowledgeBaseName].filter(Boolean).join(" / ") }} ·
            </span>
            {{ row.fileType?.toUpperCase() }} · 更新于 {{ row.updateAt || "—" }}
          </div>
          <template v-if="compact">
            <div class="file-meta">
              {{ row.status === 0 ? "启用" : "停用" }} · 第 {{ row.indexRevision }} 批 ·
              {{ indexStates[row.indexState] }}
              <span v-if="row.indexState < 4">{{ row.progressPercent }}%</span>
            </div>
            <div v-if="row.failureReason" class="failure" :title="row.failureReason">
              {{ row.failureReason }}
            </div>
          </template>
          <div v-if="inlineActions" class="inline-actions">
            <RowActions :id="row.id" :status="row.status" :index-state="row.indexState" />
          </div>
        </template>
      </el-table-column>
      <el-table-column v-if="!compact" prop="indexState" label="索引阶段" width="136">
        <template #default="{ row }">
          <el-tag
            :type="row.indexState === 5 ? 'danger' : row.indexState === 4 ? 'success' : 'info'"
          >
            {{ indexStates[row.indexState] }} · 第 {{ row.indexRevision }} 批
          </el-tag>
          <el-progress
            v-if="row.indexState < 4"
            :percentage="row.progressPercent"
            :stroke-width="4"
          />
          <div v-if="row.failureReason" class="failure" :title="row.failureReason">
            {{ row.failureReason }}
          </div>
        </template>
      </el-table-column>
      <el-table-column v-if="!compact" prop="status" label="状态" width="76" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'success' : 'info'">
            {{ row.status === 0 ? "启用" : "停用" }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        v-if="!inlineActions"
        fixed="right"
        align="right"
        label="操作"
        :width="canAssign ? 316 : 244"
        class-name="workspace-action-column"
      >
        <template #default="{ row }">
          <RowActions :id="row.id" :status="row.status" :index-state="row.indexState" />
        </template>
      </el-table-column>
    </el-table>
    <pagination
      v-if="total > 0"
      v-model:total="total"
      v-model:page="queryParams.curPage"
      v-model:limit="queryParams.pageSize"
      @pagination="fetchData"
    />

    <DocumentAssignment
      v-if="canAssign && assigning"
      :document="assigning"
      :base="base"
      @close="assigning = undefined"
      @changed="assignmentChanged"
    />

    <el-dialog
      v-model="uploadVisible"
      title="上传攻略文档"
      width="min(540px,94vw)"
      destroy-on-close
      :close-on-click-modal="false"
      :show-close="!saving"
      :close-on-press-escape="!saving"
    >
      <el-form ref="uploadFormRef" :model="uploadForm" label-width="90px" @submit.prevent>
        <el-form-item
          label="知识库"
          prop="knowledgeBaseId"
          :rules="[{ required: true, message: '请选择知识库', trigger: 'change' }]"
        >
          <el-input v-if="base" :model-value="baseLabel(base)" readonly />
          <el-select
            v-else
            v-model="uploadForm.knowledgeBaseId"
            filterable
            placeholder="请选择已启用的知识库"
            :loading="loadingBases"
            no-data-text="请先维护知识库"
            @visible-change="loadBases"
          >
            <el-option
              v-for="item in bases"
              :key="item.id"
              :label="baseLabel(item)"
              :value="item.id"
              :disabled="item.status !== 0 || !demandTypes.includes(item.name)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="出处" prop="source">
          <el-input
            v-model.trim="uploadForm.source"
            maxlength="512"
            placeholder="原文来源名称或链接，可不填"
          />
        </el-form-item>
        <el-form-item
          label="文档"
          prop="file"
          :rules="[{ required: true, message: '请选择文档', trigger: 'change' }]"
        >
          <el-upload
            v-model:file-list="files"
            :auto-upload="false"
            :limit="1"
            accept=".txt,.md,.pdf"
            :disabled="saving"
            :on-change="selectFile"
            :on-remove="clearFile"
            :on-exceed="warnLimit"
          >
            <el-button type="primary" plain>选择文件</el-button>
            <template #tip>
              <div class="el-upload__tip">
                支持 TXT、Markdown（.md）、文本型 PDF，单个文件不超过 20 MB。
              </div>
            </template>
          </el-upload>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" :loading="saving" @click="uploadDocument">上传</el-button>
        <el-button :disabled="saving" @click="uploadVisible = false">取消</el-button>
      </template>
    </el-dialog>

    <el-drawer
      v-model="detailVisible"
      title="攻略文档与原文片段"
      size="min(660px, 96vw)"
      destroy-on-close
      @close="resetDetail"
    >
      <div v-loading="loadingDetail" class="document-detail">
        <template v-if="detail">
          <el-space wrap style="margin-bottom: 12px">
            <el-button
              type="primary"
              :loading="downloading"
              icon="download"
              @click="downloadOriginal"
            >
              下载原件
            </el-button>
            <el-button icon="refresh" :disabled="loadingDetail" @click="showDetail(detail.id)">
              刷新详情
            </el-button>
          </el-space>
          <el-descriptions :column="1" border>
            <el-descriptions-item label="文件名">{{ detail.fileName }}</el-descriptions-item>
            <el-descriptions-item label="知识库">
              {{ [detail.cityName, detail.knowledgeBaseName].filter(Boolean).join(" / ") || "—" }}
            </el-descriptions-item>
            <el-descriptions-item label="出处">
              <TravelSource :source="detail.source" />
            </el-descriptions-item>
            <el-descriptions-item label="当前批次">
              第 {{ detail.indexRevision }} 批 · {{ indexStates[detail.indexState] }} ·
              {{ detail.progressPercent }}%
            </el-descriptions-item>
            <el-descriptions-item label="向量同步">
              <TravelIndexCheck
                :id="detail.id"
                mode="DOCUMENT"
                :revision="detail.indexRevision"
                :state="detail.indexState"
              />
            </el-descriptions-item>
            <el-descriptions-item v-if="detail.failureReason" label="失败原因">
              {{ detail.failureReason }}
            </el-descriptions-item>
          </el-descriptions>
          <el-divider content-position="left">
            当前批次片段
            <span v-if="!chunkError && !loadingDetail">· 共 {{ chunkTotal }} 条</span>
          </el-divider>
          <el-alert v-if="chunkError" :title="chunkError" type="warning" :closable="false" />
          <el-empty
            v-else-if="!loadingDetail && !chunks.length"
            :description="detail.indexState === 0 ? '索引待处理，尚无原文片段' : '当前批次暂无片段'"
          />
          <article v-for="chunk in chunks" :key="chunk.id" class="document-chunk">
            <el-text type="primary">
              片段 {{ chunk.chunkNo }} · {{ chunk.sourceLocator || "未标注位置" }}
            </el-text>
            <p>{{ chunk.content }}</p>
          </article>
          <pagination
            v-if="chunkTotal > 0"
            v-model:total="chunkTotal"
            v-model:page="chunkPage.curPage"
            v-model:limit="chunkPage.pageSize"
            @pagination="loadChunks"
          />
        </template>
        <el-empty v-else-if="!loadingDetail" description="无法读取文档，请刷新列表后重试" />
      </div>
    </el-drawer>
  </div>
  <el-empty v-else description="未获得攻略文档查看权限" />
</template>

<script setup lang="ts">
import { computed, ref, shallowRef, watch } from "vue";
import { useElementSize, createReusableTemplate } from "@vueuse/core";
import { useRouter } from "vue-router";
import {
  ElMessage,
  ElMessageBox,
  type FormInstance,
  type UploadFile,
  type UploadUserFile,
} from "element-plus";
import { hasPerm } from "@/utils/auth";
import TravelDocumentAPI from "@/api/travel/document";
import type {
  TravelKnowledgeBaseItem,
  TravelDocumentChunk,
  TravelDocumentItem,
  TravelDocumentQueryParams,
} from "@/types/api";
import { useTravelOverview } from "../useTravelOverview";
import { useTravelBases } from "../useTravelBases";
import { useTravelIndexRefresh } from "../useTravelIndexRefresh";
import TravelIndexCheck from "../components/TravelIndexCheck.vue";
import TravelSource from "../components/TravelSource.vue";
import DocumentAssignment from "./DocumentAssignment.vue";
import { baseLabel, demandTypes } from "./demandTypes";

const props = defineProps<{ base?: TravelKnowledgeBaseItem; failedOnly?: boolean }>();
const emit = defineEmits<{ changed: [] }>();
const panel = ref<HTMLElement>();
const { width } = useElementSize(panel);
// 窄屏将状态并入文件信息，避免固定操作列挡住索引阶段。
const compact = computed(() => width.value > 0 && width.value < (canAssign.value ? 740 : 694));
// 面板放不下两列时把同一组操作放在文件下方，避免右侧固定列盖住文件名。
const inlineActions = computed(
  () => width.value > 0 && width.value < (canAssign.value ? 526 : 454)
);
const [DefineActions, RowActions] =
  createReusableTemplate<Pick<TravelDocumentItem, "id" | "status" | "indexState">>();
const indexStates = ["待处理", "解析中", "分块中", "向量化中", "就绪", "失败"];
const router = useRouter();
const {
  canList,
  queryParams,
  pageData,
  total,
  loading,
  fetchData,
  refreshData,
  handleQuery,
  handleResetQuery,
} = useTravelOverview(
  // 目录由外层控制，搜索、翻页和重置文档筛选都不能丢失当前知识库。
  (params: TravelDocumentQueryParams) =>
    TravelDocumentAPI.getPage({ ...params, knowledgeBaseId: props.base?.id }),
  "travel:document:list",
  { indexState: props.failedOnly ? 5 : undefined }
);

function filterByStage(indexState?: number) {
  queryParams.value = { curPage: 1, pageSize: queryParams.value.pageSize, indexState };
  return fetchData();
}
defineExpose({ filterByStage });

function refreshProgress() {
  emit("changed");
  return fetchData();
}

const { canReadBases, bases, loadingBases, loadBases } = useTravelBases(canList);
const canAssign = computed(
  () =>
    canReadBases.value &&
    hasPerm("travel:knowledge-base:update") &&
    hasPerm("travel:document:reindex")
);
const assigning = shallowRef<TravelDocumentItem>();
function openAssignment(id: string) {
  if (!canAssign.value || saving.value) return;
  const doc = pageData.value.find((item) => item.id === id);
  if (doc && [4, 5].includes(doc.indexState)) assigning.value = doc;
}
watch(canAssign, (allowed) => {
  if (!allowed) assigning.value = undefined;
});
function assignmentChanged() {
  if (
    (props.base || queryParams.value.indexState != null) &&
    pageData.value.length === 1 &&
    queryParams.value.curPage > 1
  ) {
    queryParams.value.curPage--;
  }
  return refreshProgress();
}
const saving = ref(false);
const uploadVisible = ref(false);
const uploadFormRef = ref<FormInstance>();
const uploadForm = ref<{ knowledgeBaseId: string; source: string; file?: File }>({
  knowledgeBaseId: "",
  source: "",
});
const files = ref<UploadUserFile[]>([]);

function openTest() {
  if (!canList.value || props.base?.status === 1 || !hasPerm("travel:search-test:list")) return;
  const base = props.base;
  return router.push({
    name: "TravelSearchTest",
    query: {
      mode: "DOCUMENT",
      knowledgeBaseId: base?.id,
      provinceId: base?.provinceId,
      districtId: base?.districtId,
    },
  });
}

function openUpload() {
  if (
    !canReadBases.value ||
    saving.value ||
    props.base?.status === 1 ||
    !hasPerm("travel:document:create")
  )
    return;
  uploadForm.value = { knowledgeBaseId: props.base?.id ?? "", source: "" };
  clearFile();
  uploadVisible.value = true;
  if (!props.base) void loadBases(true);
}
function clearFile() {
  files.value = [];
  uploadForm.value.file = undefined;
}
function warnLimit() {
  ElMessage.warning("每次只能上传一个文件，请先移除已选文件");
}
function selectFile(item: UploadFile) {
  const file = item.raw;
  if (
    !file ||
    !/\.(txt|md|pdf)$/i.test(file.name) ||
    file.name.length > 255 ||
    file.size === 0 ||
    file.size > 20 * 1024 * 1024
  ) {
    clearFile();
    ElMessage.warning("请选择非空的 TXT、MD 或 PDF 文件，最大 20 MB，文件名不超过 255 字符");
    return;
  }
  uploadForm.value.file = file;
  uploadFormRef.value?.clearValidate("file");
}

async function uploadDocument() {
  if (
    !canReadBases.value ||
    saving.value ||
    props.base?.status === 1 ||
    !hasPerm("travel:document:create")
  )
    return;
  saving.value = true;
  try {
    if (!(await uploadFormRef.value?.validate().catch(() => false))) return;
    const { knowledgeBaseId, file, source } = uploadForm.value;
    if (!file) return;
    const createdId = await TravelDocumentAPI.create({ knowledgeBaseId, file, source });
    ElMessage.success(
      (createdId ? "文档已上传，编号 " + createdId : "文档已上传") + "，索引将在后台处理"
    );
    uploadVisible.value = false;
    clearFile();
    emit("changed");
    await handleResetQuery();
  } finally {
    saving.value = false;
  }
}

async function changeRow(id: string, action: "delete" | "status" | "reindex") {
  const row = pageData.value.find((item) => item.id === id);
  const permission = "travel:document:" + action;
  if (!row || !canList.value || saving.value || !hasPerm(permission)) return;
  const verb =
    action === "delete"
      ? "删除"
      : action === "reindex"
        ? "重建索引"
        : row.status === 0
          ? "停用"
          : "启用";
  const message =
    action === "reindex"
      ? `确认重建“${row.fileName}”的索引？旧片段将不再用于新回答，新批次进入待处理状态。`
      : `确认${verb}“${row.fileName}”？`;
  const ok = await ElMessageBox.confirm(message, "操作确认", {
    confirmButtonText: verb,
    cancelButtonText: "取消",
    type: "warning",
  }).catch(() => false);
  if (!ok || !canList.value || saving.value || !hasPerm(permission)) return;
  saving.value = true;
  try {
    if (action === "reindex") await TravelDocumentAPI.reindex(id);
    else if (action === "status")
      await TravelDocumentAPI.updateStatus(id, row.status === 0 ? 1 : 0);
    else {
      await TravelDocumentAPI.deleteByIds([id]);
      if (pageData.value.length === 1 && queryParams.value.curPage > 1) queryParams.value.curPage--;
    }
    ElMessage.success(action === "reindex" ? "已提交重建请求，索引待处理" : verb + "成功");
    await refreshProgress();
  } finally {
    saving.value = false;
  }
}

const detailVisible = ref(false);
const loadingDetail = ref(false);
const detail = shallowRef<TravelDocumentItem>();
const chunks = shallowRef<TravelDocumentChunk[]>([]);
const chunkPage = ref({ curPage: 1, pageSize: 10 });
const chunkTotal = ref(0);
const chunkError = ref("");
const downloading = ref(false);
let detailRequest = 0;

useTravelIndexRefresh(
  () =>
    canList.value &&
    !loading.value &&
    !saving.value &&
    !uploadVisible.value &&
    !assigning.value &&
    !detailVisible.value &&
    pageData.value.some((row) => row.indexState < 4 && row.status === 0),
  refreshData
);

async function downloadOriginal() {
  const doc = detail.value;
  if (!canList.value || !doc || downloading.value) return;
  downloading.value = true;
  try {
    const { data } = await TravelDocumentAPI.download(doc.id);
    if (!canList.value || detail.value?.id !== doc.id) return;
    if (!data.size || !data.type.startsWith("application/octet-stream")) {
      ElMessage.error("无法下载原件，请检查文档是否存在及查看权限");
      return;
    }
    const link = document.createElement("a");
    link.href = URL.createObjectURL(data);
    link.download = doc.fileName;
    link.click();
    window.setTimeout(() => URL.revokeObjectURL(link.href), 1000);
  } catch {
    // 请求拦截器已提示具体原因。
  } finally {
    downloading.value = false;
  }
}

function resetDetail() {
  detailRequest++;
  loadingDetail.value = false;
  detail.value = undefined;
  chunks.value = [];
  chunkPage.value = { curPage: 1, pageSize: 10 };
  chunkTotal.value = 0;
  chunkError.value = "";
}
async function showDetail(id: string) {
  if (!canList.value) return;
  resetDetail();
  const request = detailRequest;
  detailVisible.value = true;
  loadingDetail.value = true;
  try {
    const item = await TravelDocumentAPI.getFormData(id);
    if (request !== detailRequest || !canList.value || item?.id !== id) return;
    detail.value = item;
    await loadChunks();
  } finally {
    if (request === detailRequest) loadingDetail.value = false;
  }
}

async function loadChunks() {
  const doc = detail.value;
  if (!canList.value || !doc) return;
  const request = ++detailRequest;
  loadingDetail.value = true;
  chunks.value = [];
  chunkError.value = "";
  try {
    const res = await TravelDocumentAPI.getChunks(doc.id, { ...chunkPage.value });
    if (request !== detailRequest || !canList.value) return;
    if (
      res.data.some(
        (chunk) => chunk.documentId !== doc.id || chunk.indexRevision !== doc.indexRevision
      )
    ) {
      chunkError.value = "批次已更新，请重新打开文档";
      chunkTotal.value = 0;
      return;
    }
    chunks.value = res.data;
    chunkTotal.value = res.page?.total ?? 0;
  } catch {
    if (request === detailRequest) {
      chunkError.value = "片段加载失败，请稍后重试";
      chunkTotal.value = 0;
    }
  } finally {
    if (request === detailRequest) loadingDetail.value = false;
  }
}

watch(canReadBases, (allowed) => {
  if (!allowed) {
    uploadVisible.value = false;
    clearFile();
  }
});
watch(canList, (allowed) => {
  if (!allowed) {
    detailVisible.value = false;
    resetDetail();
  }
});
</script>

<style scoped>
.document-panel {
  padding: 16px 18px;
  margin-bottom: 0;
}
.document-panel .table-section__toolbar {
  align-items: center;
}
h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 650;
  color: var(--workspace-ink);
}
.document-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  margin: 12px 0 16px;
}
.document-filters .el-input {
  flex: 1 1 150px;
}
.document-filters .el-select {
  width: 118px;
}
.inline-actions {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
  margin-top: 8px;
  white-space: nowrap;
}
.inline-actions .el-button {
  padding: 0;
  margin: 0;
}
.file-name {
  font-weight: 500;
  color: var(--workspace-ink);
  overflow-wrap: anywhere;
}
.file-meta,
.failure {
  margin-top: 3px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--workspace-muted);
  overflow-wrap: anywhere;
}
.failure {
  overflow: hidden;
  text-overflow: ellipsis;
  color: var(--workspace-danger-ink);
  white-space: nowrap;
}
@media (max-width: 580px) {
  .document-panel {
    padding: 12px;
  }
  .document-filters .el-input {
    flex-basis: 100%;
  }
  .document-filters .el-select {
    flex: 1;
    min-width: 110px;
  }
}

.document-detail {
  min-height: 140px;
  overflow-wrap: anywhere;
}
.document-chunk {
  padding: 12px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.document-chunk p {
  margin: 6px 0 0;
  line-height: 1.7;
  white-space: pre-wrap;
}
</style>
