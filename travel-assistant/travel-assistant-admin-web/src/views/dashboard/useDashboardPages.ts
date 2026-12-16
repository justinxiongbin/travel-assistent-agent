import { computed, ref, watch } from "vue";
import { useRoute, type LocationQueryRaw, type RouteRecordRaw } from "vue-router";
import { resolve } from "path-browserify";
import { usePermissionStore, useTagsViewStore, useTenantStore, useUserStore } from "@/store";
import { translateRouteTitle } from "@/lang/utils";
import { isExternal } from "@/utils";

interface DashboardPage {
  title: string;
  icon: string;
  to: { path: string; query?: LocationQueryRaw };
}

// 与侧栏使用相同的授权菜单、层级路径和预设参数，不开放隐藏页、详情页或外链。
function collectPages(routes: RouteRecordRaw[], base = "/"): DashboardPage[] {
  return routes.flatMap((route) => {
    if (route.meta?.hidden || isExternal(route.path) || route.path.includes(":")) return [];
    const path = resolve(base, route.path);
    if (route.children?.length) return collectPages(route.children, path);
    if (!route.meta?.title || !route.component || route.name === "Dashboard") return [];

    return [
      {
        title: translateRouteTitle(route.meta.title),
        icon: route.meta.icon || "el-icon-Document",
        to: { path, query: route.meta.params as LocationQueryRaw | undefined },
      },
    ];
  });
}

export function useDashboardPages() {
  const permission = usePermissionStore();
  const tags = useTagsViewStore();
  const user = useUserStore();
  const tenant = useTenantStore();
  const route = useRoute();
  const pages = computed(
    () => new Map(collectPages(permission.routes).map((page) => [page.to.path, page]))
  );
  const shortcuts = computed(() => Array.from(pages.value.values()).slice(0, 6));

  // 首次进入时从已打开的页签恢复；后续按真实访问顺序去重，仅在当前会话保留路径。
  const paths = ref(tags.visitedViews.map((tag) => tag.path).reverse());
  watch([() => user.userInfo.userId, () => tenant.currentTenantId], () => {
    paths.value = [];
  });
  watch(
    () => route.path,
    (path) => {
      if (!pages.value.has(path)) return;
      paths.value = [path, ...paths.value.filter((item) => item !== path)].slice(0, 4);
    }
  );
  const recent = computed(() =>
    paths.value.flatMap((path) => pages.value.get(path) ?? []).slice(0, 4)
  );

  return { shortcuts, recent };
}
