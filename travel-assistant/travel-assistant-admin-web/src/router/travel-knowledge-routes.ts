import type { RouteItem } from "@/types/api/menu";

/** 兼容尚未重新初始化的旅游菜单。只合并已经授权的页面，不改两套按钮权限。 */
export function mergeTravelKnowledgeRoutes(root: RouteItem): RouteItem {
  if (root.path !== "/travel" || !root.children?.length) return root;
  const childAt = (path: string) =>
    root.children.find((item) => item.path === path || item.path === `/travel/${path}`);
  const base = childAt("knowledge-base");
  const legacy = childAt("document");
  const current = base ?? legacy;
  // 非标准页面可能占用相同路径，不能替换或添加同路径重定向。
  if (
    !current ||
    (base && base.component !== "travel/knowledge-base/index") ||
    (legacy && legacy.component !== "travel/document/index")
  ) {
    return root;
  }

  const merged: RouteItem = {
    ...current,
    path: "knowledge-base",
    name: "TravelKnowledgeBase",
    component: "travel/knowledge-base/index",
    meta: {
      ...current.meta,
      title: base?.meta?.title ?? "知识库管理",
      icon: base?.meta?.icon ?? "el-icon-Collection",
      hidden: Boolean(current.meta?.hidden && (!legacy || legacy.meta?.hidden)),
    },
  };
  const children = root.children
    .filter((page) => page !== legacy || page === current)
    .map((page) => (page === current ? merged : page));
  // Vue Router 的路径重定向会带上原书签的知识库、索引阶段等查询参数。
  children.push({
    path: "document",
    redirect: "/travel/knowledge-base",
    meta: { hidden: true },
    children: [],
  });
  return { ...root, children };
}
