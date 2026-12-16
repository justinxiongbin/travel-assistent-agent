<template>
  <div v-if="canList || canReadDocuments" class="app-container knowledge-workspace">
    <aside v-if="canList" class="directory" aria-label="知识库目录">
      <header class="panel-heading">
        <h2>
          知识库目录
          <small>{{ total }}</small>
        </h2>
        <el-button
          v-hasPerm="['travel:knowledge-base:create']"
          type="primary"
          link
          icon="plus"
          :disabled="saving"
          @click="createBase"
        >
          新增知识库
        </el-button>
      </header>
      <el-form class="directory-filters" :model="queryParams" @submit.prevent="searchBases">
        <ProvinceCitySelect
          v-model:province-id="queryParams.provinceId"
          v-model="queryParams.districtId"
          filter
        />
        <el-select
          v-model="queryParams.name"
          placeholder="全部需求类型"
          aria-label="旅游需求类型"
          clearable
        >
          <el-option v-for="name in demandTypes" :key="name" :label="name" :value="name" />
        </el-select>
        <el-select
          v-model="queryParams.status"
          placeholder="全部状态"
          aria-label="知识库状态"
          clearable
        >
          <el-option label="启用" :value="0" />
          <el-option label="停用" :value="1" />
        </el-select>
        <div class="search-buttons">
          <el-button type="primary" icon="search" native-type="submit">搜索</el-button>
          <el-button icon="refresh" @click="resetBases">重置</el-button>
        </div>
      </el-form>
      <div v-loading="loading" class="directory-list">
        <el-button v-if="queryParams.id" type="primary" link @click="resetBases">
          返回完整目录
        </el-button>
        <button
          v-if="canReadDocuments && pageData.length"
          type="button"
          class="folder all-documents"
          :aria-pressed="showAll"
          @click="selectBase('all')"
        >
          <el-icon><Files /></el-icon>
          全部文档
        </button>
        <button
          v-for="base in pageData"
          :key="base.id"
          class="folder"
          type="button"
          :aria-pressed="base.id === selected?.id"
          @click="selectBase(base.id)"
        >
          <el-icon>
            <FolderOpened v-if="base.id === selected?.id" />
            <Folder v-else />
          </el-icon>
          <span class="folder-label">
            <strong :title="base.name">{{ base.name }}</strong>
            <small>
              {{ locationName(base) }}
              <span v-if="base.status !== 0">· 停用</span>
            </small>
          </span>
          <span class="folder-count">{{ base.documentCount ?? "—" }}</span>
        </button>
        <el-empty
          v-if="!loading && !pageData.length"
          description="暂无匹配的知识库"
          :image-size="60"
        />
      </div>
      <el-pagination
        v-if="total > queryParams.pageSize"
        v-model:current-page="queryParams.curPage"
        :page-size="queryParams.pageSize"
        small
        layout="prev, pager, next"
        :pager-count="5"
        :total="total"
        @current-change="changePage"
      />
    </aside>

    <section v-loading="loading" class="documents" aria-label="攻略文档">
      <div v-if="selected" class="base-summary">
        <header class="panel-heading">
          <h2>
            <span :title="baseLabel(selected)">{{ baseLabel(selected) }}</span>
            <el-tag size="small" :type="selected.status === 0 ? 'success' : 'info'">
              {{ selected.status === 0 ? "启用" : "停用" }}
            </el-tag>
          </h2>
          <div class="base-actions">
            <el-button
              v-hasPerm="['travel:knowledge-base:update']"
              type="primary"
              link
              :disabled="saving || selected.documentCount > 0"
              :title="
                selected.documentCount > 0
                  ? '已有文档，请在下方调整文档归属，空库才能编辑'
                  : undefined
              "
              @click="handleOpenDialog(selected.id)"
            >
              编辑
            </el-button>
            <el-button
              v-hasPerm="['travel:knowledge-base:status']"
              type="primary"
              link
              :disabled="saving"
              @click="changeRow(selected.id, 'status', baseLabel(selected))"
            >
              {{ selected.status === 0 ? "停用" : "启用" }}
            </el-button>
            <el-button
              v-hasPerm="['travel:knowledge-base:delete']"
              type="danger"
              link
              :disabled="saving"
              @click="changeRow(selected.id, 'delete', baseLabel(selected))"
            >
              删除
            </el-button>
          </div>
        </header>
        <div class="base-info">
          <div class="statistics">
            <button type="button" :disabled="!canReadDocuments" @click="documents?.filterByStage()">
              文档总数
              <b>{{ selected.documentCount }}</b>
            </button>
            <span>
              已就绪
              <b>{{ selected.readyCount }}</b>
            </span>
            <span>
              待处理 / 处理中
              <b>{{ selected.processingCount }}</b>
            </span>
            <button
              type="button"
              :disabled="!canReadDocuments || !selected.failedCount"
              :class="{ failed: selected.failedCount }"
              @click="documents?.filterByStage(5)"
            >
              失败
              <b>{{ selected.failedCount }}</b>
            </button>
          </div>
          <small v-if="selected.updateAt">更新于 {{ selected.updateAt }}</small>
        </div>
      </div>

      <GuideDocuments
        v-if="canReadDocuments && (selected || showAll || !canList)"
        :key="selected?.id ?? 'all'"
        ref="documents"
        :base="selected"
        :failed-only="linkedFailure"
        @changed="refreshData"
      />
      <el-empty
        v-else-if="!loading"
        :description="selected ? '未获得攻略文档查看权限' : '请选择或新增知识库'"
      />
    </section>

    <el-dialog
      v-model="visible"
      :title="editing ? '编辑知识库' : '新增知识库'"
      width="min(560px, 94vw)"
      destroy-on-close
      :close-on-click-modal="false"
      :show-close="!saving"
      :close-on-press-escape="!saving"
    >
      <el-form
        ref="dataFormRef"
        :model="formData"
        :rules="rules"
        label-width="100px"
        @submit.prevent
      >
        <el-form-item label="适用城市" prop="districtId">
          <ProvinceCitySelect
            v-model:province-id="formData.provinceId"
            v-model="formData.districtId"
          />
        </el-form-item>
        <el-form-item label="需求类型" prop="name">
          <el-select
            v-model="formData.name"
            :placeholder="formData.districtId ? '请选择旅游需求类型' : '请先选择城市'"
            :disabled="!formData.districtId || typesLoading || typesError"
            :loading="typesLoading"
          >
            <el-option
              v-for="name in demandTypes"
              :key="name"
              :label="occupied.has(name) ? name + '（已建）' : name"
              :value="name"
              :disabled="occupied.has(name)"
            />
          </el-select>
          <el-text v-if="typesError" type="danger">未能读取该市分类，请重新选择城市。</el-text>
          <el-text v-else-if="occupied.size === demandTypes.length" type="warning">
            该市六类知识库已建齐，请直接选择已有知识库。
          </el-text>
          <el-text v-else type="info" size="small">
            每个城市每类只能建一个知识库，停用后仍保留分类。
          </el-text>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button
          type="primary"
          :loading="saving"
          :disabled="
            typesLoading ||
            typesError ||
            occupied.has(formData.name) ||
            occupied.size === demandTypes.length
          "
          @click="handleSubmit"
        >
          确定
        </el-button>
        <el-button :disabled="saving" @click="visible = false">取消</el-button>
      </template>
    </el-dialog>
  </div>
  <el-empty v-else description="未获得知识库或攻略文档查看权限" />
</template>

<script setup lang="ts">
import { computed, ref, watch } from "vue";
import { useRoute } from "vue-router";
import { Files, Folder, FolderOpened } from "@element-plus/icons-vue";
import { hasPerm } from "@/utils/auth";
import type { FormRules } from "element-plus";
import TravelKnowledgeBaseAPI from "@/api/travel/knowledge-base";
import type { TravelKnowledgeBaseForm, TravelKnowledgeBaseItem } from "@/types/api";
import { useTravelCatalog } from "../useTravelCatalog";
import { travelId } from "../useTravelOverview";
import ProvinceCitySelect from "@/components/ProvinceCitySelect/index.vue";
import { useTravelIndexRefresh } from "../useTravelIndexRefresh";
import GuideDocuments from "./GuideDocuments.vue";
import { baseLabel, demandTypes, getCityBases } from "./demandTypes";

defineOptions({ name: "TravelKnowledgeBase", inheritAttrs: false });

const route = useRoute();
const canReadDocuments = computed(() => hasPerm("travel:document:list"));
const linkedBaseId = hasPerm("travel:knowledge-base:list")
  ? travelId(route.query.knowledgeBaseId)
  : undefined;
const linkedFailure = ref(route.query.indexState === "5");
const {
  canList,
  queryParams,
  pageData,
  total,
  loading,
  saving,
  visible,
  editing,
  dataFormRef,
  formData,
  fetchData,
  refreshData,
  handleQuery,
  handleResetQuery,
  handleOpenDialog,
  handleSubmit,
  changeRow,
} = useTravelCatalog(
  TravelKnowledgeBaseAPI,
  "travel:knowledge-base",
  (row?: TravelKnowledgeBaseItem): TravelKnowledgeBaseForm => ({
    provinceId: row?.provinceId == null ? undefined : String(row.provinceId),
    districtId: row?.districtId == null ? "" : String(row.districtId),
    name: row?.name ?? "",
  }),
  { id: linkedBaseId },
  async (id, { provinceId, districtId }) => {
    queryParams.value = {
      curPage: 1,
      pageSize: queryParams.value.pageSize,
      provinceId,
      districtId,
    };
    selectBase(String(id));
    await fetchData();
  }
);

const documents = ref<InstanceType<typeof GuideDocuments>>();
const selectedId = ref<string>();
const showAll = computed(() => canReadDocuments.value && selectedId.value === "all");
const selected = computed(() =>
  !canList.value || showAll.value
    ? undefined
    : (pageData.value.find((item) => item.id === selectedId.value) ?? pageData.value[0])
);

function locationName(base: TravelKnowledgeBaseItem) {
  return base.cityName
    ? [base.provinceName, base.cityName].filter(Boolean).join(" / ")
    : "区划 " + base.districtId;
}

function selectBase(id?: string) {
  selectedId.value = id;
  linkedFailure.value = false;
}

function searchBases() {
  queryParams.value.id = undefined;
  selectBase();
  return handleQuery();
}

function resetBases() {
  selectBase();
  return handleResetQuery();
}

function changePage() {
  selectBase();
  return fetchData();
}

async function createBase() {
  await handleOpenDialog();
  if (!visible.value || editing.value) return;
  formData.value.provinceId = queryParams.value.provinceId;
  formData.value.districtId = queryParams.value.districtId ?? "";
}

const occupied = ref(new Set<string>());
const typesLoading = ref(false);
const typesError = ref(false);
watch(
  () => (visible.value ? formData.value.districtId : undefined),
  async (districtId, previous, onCleanup) => {
    let active = true;
    onCleanup(() => {
      active = false;
    });
    occupied.value = new Set();
    typesError.value = false;
    typesLoading.value = false;
    if (visible.value && previous !== undefined) formData.value.name = "";
    if (!districtId) return;
    typesLoading.value = true;
    try {
      const bases = await getCityBases(districtId);
      if (!active) return;
      occupied.value = new Set(
        bases
          .filter((item) => item.id !== editing.value?.id && demandTypes.includes(item.name))
          .map((item) => item.name)
      );
    } catch {
      if (active) typesError.value = true;
    } finally {
      if (active) typesLoading.value = false;
    }
  }
);

watch(canList, () => selectBase());

useTravelIndexRefresh(
  () =>
    canList.value &&
    !loading.value &&
    !saving.value &&
    !visible.value &&
    pageData.value.some((row) => row.processingCount > 0),
  refreshData
);

const rules: FormRules<TravelKnowledgeBaseForm> = {
  districtId: [{ required: true, message: "请选择适用城市", trigger: "change" }],
  name: [{ required: true, message: "请选择旅游需求类型", trigger: "change" }],
};
</script>

<style scoped>
.knowledge-workspace {
  display: grid;
  grid-template-columns: clamp(290px, 22vw, 340px) minmax(0, 1fr);
  gap: 14px;
  align-items: start;
}
.directory,
.documents {
  min-width: 0;
  overflow: hidden;
  color: var(--workspace-text);
  background: var(--workspace-surface);
  border: 1px solid var(--workspace-business-edge);
  border-radius: var(--workspace-radius);
  box-shadow: var(--workspace-business-panel-shadow);
}
.documents:first-child {
  grid-column: 1 / -1;
}
.directory {
  padding: 16px 14px;
}
.panel-heading,
.panel-heading h2,
.base-info,
.statistics {
  display: flex;
  gap: 10px;
  align-items: center;
}
.panel-heading,
.base-info {
  flex-wrap: wrap;
  justify-content: space-between;
}
.panel-heading h2 {
  min-width: 0;
  margin: 0;
  font-size: 16px;
  font-weight: 650;
  color: var(--workspace-ink);
}
.panel-heading h2 > span:first-child,
.folder-label > * {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
small {
  font-size: 12px;
  font-weight: 400;
  color: var(--workspace-muted);
}
.directory-filters {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 108px;
  gap: 10px 8px;
  padding: 16px 0;
  border-bottom: 1px solid var(--workspace-soft-line);
}
.directory-filters .province-city-select,
.search-buttons {
  display: flex;
  grid-column: 1 / -1;
  width: 100%;
}
.directory-filters :deep(.el-select) {
  min-width: 0;
}
.directory-filters :deep(.el-select__wrapper) {
  padding-inline: 8px;
}
.search-buttons .el-button {
  flex: 1;
}
.directory-list {
  display: grid;
  gap: 4px;
  min-height: 42px;
  max-height: max(475px, 100vh - 350px);
  padding-top: 10px;
  overflow-y: auto;
}
.folder {
  display: flex;
  gap: 10px;
  align-items: center;
  min-width: 0;
  padding: 9px 12px;
  font: inherit;
  font-size: 14px;
  color: var(--workspace-text);
  text-align: left;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: var(--workspace-inset-radius);
}
.folder:hover {
  background: var(--workspace-subtle);
}
.folder[aria-pressed="true"] {
  color: var(--workspace-accent-ink);
  background: var(--workspace-tint);
}
.folder .el-icon {
  flex-shrink: 0;
  font-size: 18px;
}
.folder-label {
  display: grid;
  gap: 5px;
  min-width: 0;
}
.folder-count {
  margin-left: auto;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}
.directory .el-pagination {
  justify-content: center;
  margin-top: 12px;
}
.base-summary {
  padding: 18px;
  background: var(--workspace-business-band);
  border-bottom: 1px solid var(--workspace-business-edge);
}
.base-actions {
  margin-left: auto;
  white-space: nowrap;
}
.base-info {
  margin-top: 12px;
}
.statistics {
  flex-wrap: wrap;
  gap: 6px 20px;
  font-size: 13px;
  color: var(--workspace-muted);
}
.statistics button {
  padding: 0;
  font: inherit;
  color: var(--workspace-accent-ink);
  cursor: pointer;
  background: none;
  border: 0;
}
.statistics button:disabled {
  color: inherit;
  cursor: default;
}
.statistics button:enabled:hover {
  text-decoration: underline;
}
.statistics button.failed {
  color: var(--workspace-danger-ink);
}
.statistics b {
  margin-left: 3px;
  font-size: 15px;
  font-variant-numeric: tabular-nums;
}
@media (max-width: 1000px) {
  .knowledge-workspace {
    grid-template-columns: minmax(0, 1fr);
  }
  .directory-list {
    max-height: 192px;
  }
}
</style>
