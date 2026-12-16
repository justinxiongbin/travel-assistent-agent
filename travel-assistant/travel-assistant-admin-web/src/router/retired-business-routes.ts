import type { RouteItem } from "@/types/api/menu";

const retiredView = /^(?:(?:customer|goods|order|finance|supplier)(?:\/|$)|operation\/banner(?:\/|$))/;
const retiredCatalogs = new Set(["/customer", "/product", "/goods", "/order", "/finance", "/supplier"]);
const retiredBannerPath = "/operation/banner";

function isExternal(path: string) {
  return /^(?:[a-z][a-z\d+.-]*:|\/\/)/i.test(path);
}

function resolvePath(parent: string, value?: string): string {
  const path = value?.trim();
  if (!path) return parent;
  if (isExternal(path)) return path;
  const absolute = path.startsWith("/") ? path : `${parent.replace(/\/$/, "")}/${path}`;
  return absolute.replace(/[?#].*$/, "").replace(/\/+$/, "") || "/";
}

function firstVisiblePage(routes: RouteItem[], parent: string, redirectFrom: string): string | undefined {
  for (const route of routes) {
    const path = resolvePath(parent, route.path);
    if (route.meta?.hidden || isExternal(path)) continue;
    if (path !== redirectFrom && route.component && route.component !== "Layout") return path;
    const child = firstVisiblePage(route.children ?? [], path, redirectFrom);
    if (child) return child;
  }
}

export function pruneRetiredBusinessRoutes(routes: RouteItem[]): RouteItem[] {
  // 库里的历史菜单不改，只在本前端注册路由时排除退役入口。
  const removedPaths = new Set([retiredBannerPath]);

  function prune(items: RouteItem[], parent: string): RouteItem[] {
    return items.flatMap((route) => {
      const path = resolvePath(parent, route.path);
      if (isExternal(path)) return [route];

      const component = (route.component ?? "").trim().replace(/^\/+/, "").replace(/\.vue$/i, "");
      if (path === retiredBannerPath || retiredView.test(component)) {
        removedPaths.add(path);
        return [];
      }

      const previousChildren = route.children ?? [];
      const children = prune(previousChildren, path);
      const directory = !component || component === "Layout";
      const becameEmpty = previousChildren.length > 0 && children.length === 0;
      if (
        directory &&
        children.length === 0 &&
        (becameEmpty || retiredCatalogs.has(path)) &&
        !isExternal(route.redirect ?? "")
      ) {
        removedPaths.add(path);
        return [];
      }
      return [{ ...route, children }];
    });
  }

  function repairRedirects(items: RouteItem[], parent: string): RouteItem[] {
    return items.map((route) => {
      const path = resolvePath(parent, route.path);
      const children = repairRedirects(route.children ?? [], path);
      const destination = route.redirect ? resolvePath(path, route.redirect) : "";
      const pointsToRetiredPage =
        destination &&
        !isExternal(destination) &&
        [...removedPaths].some((removed) => destination === removed || destination.startsWith(`${removed}/`));
      const redirect = pointsToRetiredPage ? firstVisiblePage(children, path, path) : route.redirect;
      return { ...route, children, redirect };
    });
  }

  return repairRedirects(prune(routes, ""), "");
}
