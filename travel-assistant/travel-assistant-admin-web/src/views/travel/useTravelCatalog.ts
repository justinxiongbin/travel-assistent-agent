import { ref, shallowRef, watch, type Ref } from "vue";
import { ElMessage, ElMessageBox, type FormInstance } from "element-plus";
import type { BaseQueryParams, PageResult } from "@/types/api";
import { hasPerm } from "@/utils/auth";
import { useTravelOverview } from "./useTravelOverview";

interface CatalogApi<Q, I, F> {
  getPage(params: Q): Promise<PageResult<I>>;
  getFormData(id: string): Promise<I>;
  create(data: F): Promise<string>;
  update(id: string, data: F): Promise<void>;
  updateStatus(id: string, status: 0 | 1): Promise<void>;
  deleteByIds(ids: string[]): Promise<void>;
}

export function useTravelCatalog<
  Q extends BaseQueryParams,
  I extends { id: string; status: 0 | 1 },
  F extends object,
>(
  api: CatalogApi<Q, I, F>,
  resource: string,
  projectForm: (item?: I) => F,
  initialQuery?: Partial<Q>,
  afterSave?: (id: string, form: F) => Promise<void>
) {
  const overview = useTravelOverview(api.getPage, resource + ":list", initialQuery);
  const { canList, queryParams, pageData, fetchData, handleResetQuery } = overview;
  const saving = ref(false);
  const visible = ref(false);
  const editing = shallowRef<I>();
  const dataFormRef = ref<FormInstance>();
  const formData = ref(projectForm()) as Ref<F>;

  async function handleOpenDialog(id?: string) {
    if (!canList.value || saving.value || !hasPerm(resource + (id ? ":update" : ":create"))) return;
    saving.value = true;
    try {
      const item = id ? await api.getFormData(id) : undefined;
      if (id && (!item || String(item.id) !== String(id))) {
        ElMessage.warning("记录已不存在，请刷新列表");
        return;
      }
      editing.value = item;
      formData.value = projectForm(item);
      visible.value = canList.value;
    } finally {
      saving.value = false;
    }
  }

  async function handleSubmit() {
    const id = editing.value?.id;
    if (!canList.value || saving.value || !hasPerm(resource + (id ? ":update" : ":create"))) return;
    saving.value = true;
    try {
      if (!(await dataFormRef.value?.validate().catch(() => false))) return;
      let savedId = id;
      if (id) {
        await api.update(id, formData.value);
        ElMessage.success("修改成功");
      } else {
        const createdId = await api.create(formData.value);
        savedId = createdId;
        ElMessage.success(
          (createdId ? "已新增，编号 " + createdId : "新增成功") +
            (resource === "travel:faq" ? "，索引将在后台处理" : "")
        );
      }
      visible.value = false;
      if (afterSave && savedId) await afterSave(savedId, formData.value);
      else await (id ? fetchData() : handleResetQuery());
    } finally {
      saving.value = false;
    }
  }

  async function changeRow(id: string, action: "delete" | "status", label: string) {
    const row = pageData.value.find((item) => item.id === id);
    if (!row) return;
    const verb = action === "delete" ? "删除" : row.status === 0 ? "停用" : "启用";
    if (!canList.value || saving.value || !hasPerm(resource + ":" + action)) return;
    const ok = await ElMessageBox.confirm(`确认${verb}“${label}”？`, "操作确认", {
      confirmButtonText: verb,
      cancelButtonText: "取消",
      type: "warning",
    }).catch(() => false);
    if (!ok || !canList.value || !hasPerm(resource + ":" + action)) return;
    saving.value = true;
    try {
      if (action === "delete") {
        await api.deleteByIds([row.id]);
        if (pageData.value.length === 1 && queryParams.value.curPage > 1)
          queryParams.value.curPage--;
      } else {
        await api.updateStatus(row.id, row.status === 0 ? 1 : 0);
      }
      ElMessage.success(verb + "成功");
      await fetchData();
    } finally {
      saving.value = false;
    }
  }

  watch(canList, (allowed) => {
    if (!allowed) visible.value = false;
  });
  return {
    ...overview,
    saving,
    visible,
    editing,
    dataFormRef,
    formData,
    handleOpenDialog,
    handleSubmit,
    changeRow,
  };
}
