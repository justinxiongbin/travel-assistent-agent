<template>
  <div v-if="canList" class="app-container">
    <SearchEnvironment @ready="vectorsReady = $event" @imported="reloadOptions" />
    <template v-if="mode">
      <div class="filter-section">
        <el-tabs v-model="mode" aria-label="检索方式">
          <el-tab-pane
            v-for="tab in available"
            :key="tab.mode"
            :name="tab.mode"
            :label="tab.label"
          />
        </el-tabs>
        <el-form inline :model="form" :disabled="searching" @submit.prevent="search">
          <el-form-item label="问题" class="question">
            <el-input
              v-model="form.question"
              maxlength="500"
              placeholder="输入游客问题，最多 500 字"
              clearable
            />
          </el-form-item>
          <el-form-item v-if="mode === 'DOCUMENT'" label="适用城市">
            <ProvinceCitySelect
              ref="places"
              v-model:province-id="form.provinceId"
              v-model="form.districtId"
              filter
              @change="form.knowledgeBaseId = undefined"
            />
          </el-form-item>
          <el-form-item v-if="canReadBases" label="知识库">
            <el-select
              v-model="form.knowledgeBaseId"
              filterable
              clearable
              style="width: 210px"
              placeholder="全部知识库"
              :loading="loadingBases"
              @visible-change="loadBases"
            >
              <el-option
                v-for="base in activeBases"
                :key="base.id"
                :label="[base.cityName, base.name].filter(Boolean).join(' / ')"
                :value="base.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item v-if="mode === 'FAQ'" label="分类">
            <TravelCategory v-model.trim="form.category" :rows="result?.hits" />
          </el-form-item>
          <el-form-item label="返回条数">
            <el-input-number
              v-model="form.topK"
              :min="1"
              :max="20"
              :precision="0"
              style="width: 120px"
            />
          </el-form-item>
          <el-form-item class="search-buttons">
            <el-button
              type="primary"
              icon="search"
              native-type="submit"
              :loading="searching"
              :disabled="!canSearch"
            >
              开始检索
            </el-button>
            <el-button icon="refresh" @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
      </div>
      <el-card v-loading="searching" shadow="never" class="table-section">
        <template v-if="result">
          <el-space wrap :size="14" aria-live="polite">
            <strong>检索结果</strong>
            <el-tag :type="result.matched ? 'success' : 'info'">
              {{
                result.matched ? "已命中" : result.hits.length ? "未达阈值，仅展示候选" : "未命中"
              }}
            </el-tag>
            <el-text>{{ result.hits.length }} 条 · {{ result.elapsedMs }} 毫秒</el-text>
            <el-text v-if="result.threshold != null">命中阈值 {{ result.threshold }}</el-text>
          </el-space>
          <el-empty
            v-if="!result.hits.length"
            description="未检索到结果，请检查启用状态和索引进度"
          />
          <article v-for="(hit, index) in result.hits" :key="index + ':' + hit.id" class="hit">
            <el-space wrap>
              <strong>{{ index + 1 }}. {{ hit.title }}</strong>
              <el-tag v-if="hit.category" effect="plain">{{ hit.category }}</el-tag>
              <el-text v-if="hit.score != null" type="primary">
                相似度 {{ Number(hit.score).toFixed(4) }}
              </el-text>
            </el-space>
            <p v-if="hit.matchedQuestion">匹配问法：{{ hit.matchedQuestion }}</p>
            <p>{{ hit.text }}</p>
            <el-text v-if="hit.source || hit.locator" type="info">
              <span v-if="hit.source">
                出处：
                <TravelSource :source="hit.source" />
              </span>
              <span v-if="hit.locator">位置：{{ hit.locator }}</span>
            </el-text>
          </article>
        </template>
        <el-empty v-else :image-size="88" :description="hint" />
      </el-card>
    </template>
    <el-empty v-else description="请先分配常见问答或攻略文档的查看权限" />
  </div>
  <el-empty v-else description="未获得检索测试查看权限" />
</template>

<script setup lang="ts">
import { computed, ref, shallowRef, watch } from "vue";
import { useRoute } from "vue-router";
import { ElMessage } from "element-plus";
import { hasPerm } from "@/utils/auth";
import TravelSearchTestAPI from "@/api/travel/search-test";
import type { TravelSearchMode, TravelSearchQuery, TravelSearchResult } from "@/types/api";
import TravelCategory from "../components/TravelCategory.vue";
import TravelSource from "../components/TravelSource.vue";
import { travelId } from "../useTravelOverview";
import ProvinceCitySelect from "@/components/ProvinceCitySelect/index.vue";
import { useTravelBases } from "../useTravelBases";
import SearchEnvironment from "./SearchEnvironment.vue";

defineOptions({ name: "TravelSearchTest", inheritAttrs: false });
const route = useRoute();
const canList = computed(() => hasPerm("travel:search-test:list"));
const tabs = [
  { mode: "FAQ", label: "常见问答", permission: "travel:faq:list" },
  { mode: "DOCUMENT", label: "攻略片段", permission: "travel:document:list" },
] as const;
const available = computed(() => tabs.filter((tab) => canList.value && hasPerm(tab.permission)));
const mode = ref<TravelSearchMode | undefined>(
  available.value.find((tab) => tab.mode === route.query.mode)?.mode ?? available.value[0]?.mode
);
const vectorsReady = ref(false);
const canSearch = computed(
  () => vectorsReady.value && available.value.some((tab) => tab.mode === mode.value)
);
const form = ref<Omit<TravelSearchQuery, "mode">>({ topK: 5 });
const searching = ref(false);
const failed = ref(false);
const result = shallowRef<TravelSearchResult>();
let request = 0;

const places = ref<InstanceType<typeof ProvinceCitySelect>>();
const { bases, canReadBases, loadingBases, loadBases } = useTravelBases(
  computed(() => canList.value && mode.value === "DOCUMENT")
);
const activeBases = computed(() =>
  bases.value.filter(
    (item) =>
      item.status === 0 &&
      (!form.value.provinceId || item.provinceId === form.value.provinceId) &&
      (!form.value.districtId || item.districtId === form.value.districtId)
  )
);
if (canReadBases.value) form.value.knowledgeBaseId = travelId(route.query.knowledgeBaseId);
if (mode.value === "DOCUMENT") {
  form.value.provinceId = travelId(route.query.provinceId);
  if (form.value.provinceId) form.value.districtId = travelId(route.query.districtId);
}

const hint = computed(() => {
  if (searching.value) return "正在查询…";
  if (failed.value) return "查询异常，请检查服务状态或稍后重试";
  if (!vectorsReady.value) return "请先检查 Embedding 和 Qdrant 配置，确保集合就绪";
  return mode.value === "FAQ"
    ? "输入问题，检查匹配问法、相似度和标准答案"
    : "输入问题，核对召回的原文片段及出处";
});

function clearResults() {
  request++;
  result.value = undefined;
  searching.value = failed.value = false;
}

function reset() {
  form.value = { topK: 5 };
  clearResults();
}

function reloadOptions() {
  clearResults();
  if (canReadBases.value) void loadBases(true);
}

watch(available, (list) => {
  if (!list.some((tab) => tab.mode === mode.value)) mode.value = list[0]?.mode;
});
watch(mode, reset);
watch(form, clearResults, { deep: true, flush: "sync" });
watch(
  canReadBases,
  (allowed) => {
    if (allowed) void loadBases(true);
    else form.value.knowledgeBaseId = undefined;
  },
  { immediate: true }
);

async function search() {
  if (!mode.value || !canSearch.value || searching.value) return;
  const { question, topK, provinceId, districtId, knowledgeBaseId, category } = form.value;
  if (!question?.trim()) return ElMessage.warning("请输入游客问题");
  if (!topK || !Number.isInteger(topK) || topK < 1 || topK > 20)
    return ElMessage.warning("返回条数为 1 至 20");
  const query: TravelSearchQuery = {
    mode: mode.value,
    question: question.trim(),
    topK,
  };
  if (mode.value === "DOCUMENT" && provinceId) {
    query.provinceId = provinceId;
    if (districtId) {
      if (!places.value?.hasCity(districtId)) return ElMessage.warning("请重新选择该省的城市");
      query.districtId = districtId;
    }
  }
  if (knowledgeBaseId && canReadBases.value) {
    if (!activeBases.value.some((item) => item.id === knowledgeBaseId))
      return ElMessage.warning("请重新选择已启用的知识库");
    query.knowledgeBaseId = knowledgeBaseId;
  }
  if (mode.value === "FAQ") query.category = category?.trim() || undefined;
  result.value = undefined;
  failed.value = false;
  searching.value = true;
  const current = ++request;
  try {
    const response = await TravelSearchTestAPI.query(query);
    if (current === request && canSearch.value) result.value = response;
  } catch {
    if (current === request) failed.value = true;
  } finally {
    if (current === request) searching.value = false;
  }
}
</script>

<style scoped>
.question {
  --workspace-filter-input-width: 320px;
}
.hit {
  padding: 16px 0;
  margin-top: 10px;
  overflow-wrap: anywhere;
  border-top: 1px solid var(--el-border-color-light);
}
.hit p {
  margin: 8px 0;
  line-height: 1.7;
  white-space: pre-wrap;
}
</style>
