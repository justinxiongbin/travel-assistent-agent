import { computed, ref, shallowRef, watch, type Ref } from "vue";
import { ElMessage } from "element-plus";
import { hasPerm } from "@/utils/auth";
import type { BaseQueryParams, PageResult } from "@/types/api/common";

export function travelId(value: unknown): string | undefined {
  return typeof value === "string" &&
    /^[1-9]\d{0,18}$/.test(value) &&
    BigInt(value) <= 9223372036854775807n
    ? value
    : undefined;
}

/** 仅请求当前有权查看的摘要；撤销权限或查询失败后不保留上次的数据。 */
export function useTravelOverview<Q extends BaseQueryParams & { id?: string }, T>(
  getPage: (params: Q) => Promise<PageResult<T>>,
  permission: string,
  initialQuery?: Partial<Q>
) {
  const canList = computed(() => hasPerm(permission));
  const queryParams = ref({ curPage: 1, pageSize: 10, ...initialQuery }) as Ref<Q>;
  const pageData = shallowRef<T[]>([]);
  const total = ref(0);
  const loading = ref(false);
  let requestId = 0;
  let applied: Q | undefined;

  // 自动更新只重放上次已经提交的查询，不触碰正在编辑的筛选条件。
  const fetchData = () => loadPage(false);
  const refreshData = () => loadPage(true);
  async function loadPage(silent: boolean) {
    if (silent && (loading.value || !applied)) return;
    const current = ++requestId;
    const params = silent && applied ? applied : { ...queryParams.value };
    if (!canList.value || (params.id && !travelId(params.id))) {
      if (canList.value) ElMessage.warning("请输入有效的正整数编号");
      applied = undefined;
      pageData.value = [];
      total.value = 0;
      loading.value = false;
      return;
    }
    loading.value = !silent;
    applied = params;
    try {
      const res = await getPage(params);
      if (current !== requestId) return;
      pageData.value = res.data;
      total.value = res.page?.total ?? 0;
    } catch {
      // 请求拦截器已提示具体原因。
      if (current === requestId) {
        pageData.value = [];
        total.value = 0;
      }
    } finally {
      if (current === requestId) loading.value = false;
    }
  }

  function handleQuery() {
    queryParams.value.curPage = 1;
    return fetchData();
  }

  function handleResetQuery() {
    queryParams.value = { curPage: 1, pageSize: queryParams.value.pageSize } as Q;
    return fetchData();
  }

  watch(canList, fetchData, { immediate: true });
  return {
    canList,
    queryParams,
    pageData,
    total,
    loading,
    fetchData,
    refreshData,
    handleQuery,
    handleResetQuery,
  };
}
