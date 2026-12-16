import { createSharedComposable } from "@vueuse/core";
import { onScopeDispose, ref, watch } from "vue";
import type { NoticeItem, NoticeDetail } from "@/types/api";
import NoticeAPI from "@/api/system/notice";
import { useStomp } from "@/composables";
import { useTenantStore, useUserStore } from "@/store";
import router from "@/router";

// 工作台和顶栏共用一份未读数据，最后一个使用者卸载后即释放。
export const useUnreadNotices = createSharedComposable(() => {
  const user = useUserStore();
  const tenant = useTenantStore();
  const list = ref<NoticeItem[]>([]);
  const total = ref(0);
  const loading = ref(false);
  const failed = ref(false);
  const session = ref(0);
  let request = 0;

  function clearList() {
    request++;
    list.value = [];
    total.value = 0;
    loading.value = false;
    failed.value = false;
  }

  async function fetchList() {
    if (user.userInfo.userId == null) return;
    const current = ++request;
    loading.value = true;
    failed.value = false;
    try {
      const page = await NoticeAPI.getMyNoticePage({ curPage: 1, pageSize: 5, isRead: 0 });
      if (current !== request) return;
      list.value = (page.data ?? []).filter((item) => Number(item.isRead) !== 1);
      total.value = Number(page.page?.total ?? list.value.length);
    } catch {
      if (current !== request) return;
      list.value = [];
      total.value = 0;
      failed.value = true;
    } finally {
      if (current === request) loading.value = false;
    }
  }

  watch(
    [() => user.userInfo.userId, () => tenant.currentTenantId],
    () => {
      session.value++;
      clearList();
      void fetchList();
    },
    { immediate: true, flush: "sync" }
  );
  watch(
    () => router.currentRoute.value.name,
    (_, previous) => {
      if (previous === "MyNotice") void fetchList();
    }
  );
  onScopeDispose(() => {
    session.value++;
    clearList();
  });

  return { list, total, loading, failed, session, fetchList, clearList };
});

export function useNotice() {
  const { list, total, loading, failed, session, fetchList, clearList } = useUnreadNotices();
  const user = useUserStore();
  const detail = ref<NoticeDetail | null>(null);
  const dialogVisible = ref(false);

  async function read(id: string) {
    const current = session.value;
    // 错误提示由请求拦截器负责；请求失败时不更新已读状态。
    const data = await NoticeAPI.getDetail(id).catch(() => null);
    if (!data || current !== session.value) return;
    detail.value = data;
    dialogVisible.value = true;
    list.value = list.value.filter((item) => item.id !== id);
    // 已读范围以服务端为准，同时补齐当前页。
    void fetchList();
  }

  async function readAll() {
    const current = session.value;
    try {
      await NoticeAPI.readAll();
    } catch {
      return;
    }
    if (current !== session.value) return;
    clearList();
    ElMessage.success("已全部标记为已读");
  }

  function goMore() {
    router.push({ name: "MyNotice" });
  }

  // 仅顶栏负责订阅；切换用户/租户与卸载时清理旧订阅及可见性监听。
  watch(
    session,
    (current, _, onCleanup) => {
      dialogVisible.value = false;
      detail.value = null;
      if (user.userInfo.userId == null || !import.meta.env.VITE_APP_WS_ENDPOINT) return;
      const stomp = useStomp();
      onCleanup(stomp.cleanup);
      stomp.subscribe("/user/queue/message", (message) => {
        if (current !== session.value) return;
        try {
          const data = JSON.parse(message.body || "{}");
          if (!data.id || list.value.some((item) => item.id === data.id)) return;
          void fetchList();
          ElNotification({
            title: "您收到一条新的通知消息！",
            message: data.title,
            type: "success",
            position: "bottom-right",
          });
        } catch (e) {
          console.error("解析通知消息失败", e);
        }
      });
      stomp.connect();
    },
    { immediate: true }
  );

  return { list, total, loading, failed, detail, dialogVisible, fetchList, read, readAll, goMore };
}
