package com.yq.travel.backend.service.travel;

import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.dao.system.MenuDAO;
import com.yq.travel.dao.system.RoleMenuDAO;
import com.yq.travel.dao.travel.TravelMenuGuardDAO;
import com.yq.travel.entity.domain.system.MenuDO;
import com.yq.travel.entity.domain.system.RoleMenuDO;
import com.yq.travel.entity.dto.system.MenuDTO;
import com.yq.travel.entity.query.system.MenuQuery;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.service.system.MenuService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/** 与系统管理的单条新增共用 MenuService，整批失败时一起回滚。 */
@Service
@RequiredArgsConstructor
public class TravelMenuInitializer {
    private final MenuService menus;
    private final TravelMenuGuardDAO guard;
    private final MenuDAO menuDAO;
    private final RoleMenuDAO roleMenus;

    private record Page(String path, String routeName, String name, String icon, String... actions) {}

    private static final Page DOCUMENT = new Page("document", "TravelDocument", "攻略文档", "Document",
            "list", "create", "status", "delete", "reindex");
    private static final List<Page> PAGES = List.of(
            new Page("faq", "TravelFaq", "常见问答", "ChatDotRound", "list", "create", "update", "status", "delete", "reindex"),
            new Page("knowledge-base", "TravelKnowledgeBase", "知识库管理", "Collection", "list", "create", "update", "status", "delete"),
            new Page("user", "TravelUser", "游客管理", "User", "list", "status"),
            new Page("conversation", "TravelConversation", "会话查看", "ChatLineRound", "list"),
            new Page("trip", "TravelTrip", "行程查看", "Calendar", "list"),
            new Page("sensitive-word", "TravelSensitiveWord", "敏感词管理", "Filter", "list", "create", "update", "status", "delete"),
            new Page("search-test", "TravelSearchTest", "检索测试", "Search", "list", "initialize")
    );

    @Transactional(rollbackFor = Exception.class)
    public int initialize(BooleanSupplier mayMerge) {
        Long operator = SecurityUtils.getUserId();
        if (operator == null || operator <= 0) {
            throw new BusinessException(ResultCode.ACCESS_UNAUTHORIZED, "请用后台管理员身份操作");
        }
        List<MenuDO> all = new ArrayList<>(guard.lockMenus());
        if (all.isEmpty()) {
            throw new BusinessException("请先初始化系统菜单");
        }
        int before = all.size();
        MenuDTO root = node(0L, "C", "旅游管理", 5);
        root.setRoutePath("/travel");
        root.setComponent("Layout");
        root.setIcon("el-icon-Guide");
        root.setAlwaysShow(1);
        long rootId = ensure(all, root);
        MenuDO legacy = find(all, page(rootId, DOCUMENT, 3));
        if (legacy != null && !mayMerge.getAsBoolean()) {
            throw new BusinessException(ResultCode.ACCESS_PERMISSION_EXCEPTION,
                    "合并旧攻略文档菜单还需要菜单编辑、菜单删除和角色授权权限，请联系管理员");
        }
        int sort = 0;
        for (Page page : PAGES) {
            long pageId = ensure(all, page(rootId, page, ++sort));
            int order = 0;
            for (String action : page.actions()) {
                MenuDTO button = node(pageId, "B", label(action), ++order);
                button.setPerm("travel:" + page.path() + ":" + action);
                ensure(all, button);
            }
            if ("knowledge-base".equals(page.path())) {
                ensureDocumentButtons(all, legacy, pageId, order);
            }
        }
        // all 记录初始快照及新增项，迁移旧页不抵扣本次新增数。
        return all.size() - before;
    }

    private static MenuDTO page(long rootId, Page page, int sort) {
        MenuDTO item = node(rootId, "M", page.name(), sort);
        item.setRouteName(page.routeName());
        item.setRoutePath(page.path());
        item.setComponent("travel/" + page.path() + "/index");
        item.setIcon("el-icon-" + page.icon());
        return item;
    }

    private void ensureDocumentButtons(List<MenuDO> all, MenuDO legacy, long pageId, int order) {
        for (String action : DOCUMENT.actions()) {
            String name = switch (action) {
                case "create" -> "上传文档";
                case "reindex" -> "重建文档索引";
                default -> label(action) + "文档";
            };
            MenuDTO button = node(pageId, "B", name, ++order);
            button.setPerm("travel:document:" + action);
            MenuDO old = legacy == null ? null : all.stream()
                    .filter(row -> legacy.getId().equals(row.getParentId()) && button.getPerm().equals(row.getPerm()))
                    .findFirst().orElse(null);
            if (old == null) {
                ensure(all, button);
                continue;
            }
            // 原位移动，保留按钮 ID、可见性和全部角色关联。按新位置再次检查同名、同权限冲突。
            old.setParentId(pageId);
            old.setName(name);
            if (find(all, button) != old || all.stream().anyMatch(row -> old.getId().equals(row.getParentId()))) {
                throw new BusinessException("攻略文档按钮存在自定义子项或冲突，已取消合并");
            }
            button.setId(old.getId());
            button.setVisible(old.getVisible());
            if (!menus.saveMenu(button)) {
                throw new BusinessException("移动攻略文档按钮失败：" + name);
            }
        }
        if (legacy != null) {
            retireDocumentPage(all, legacy.getId(), pageId);
        }
    }

    private void retireDocumentPage(List<MenuDO> all, Long oldId, long pageId) {
        // 系统删除按 tree_path 递归。父子关系和实际待删 ID 均须证明旧页已空，避免误删自定义节点。
        if (all.stream().anyMatch(row -> oldId.equals(row.getParentId()))
                || !menuDAO.lockSubtreeIds(oldId).equals(List.of(oldId))) {
            throw new BusinessException("攻略文档菜单存在自定义子项或路径冲突，已取消合并");
        }
        // 只平移页面入口；仅获文档权限的角色不会因此获得知识库的查看/维护权限。
        var assigned = new HashSet<>(guard.lockRoleIds(pageId));
        var missing = guard.lockRoleIds(oldId).stream().filter(role -> !assigned.contains(role))
                .map(role -> new RoleMenuDO(role, pageId)).toList();
        if (!missing.isEmpty() && roleMenus.batchInsert(missing) != missing.size()) {
            throw new BusinessException("迁移攻略文档页面入口失败");
        }
        // 复用系统菜单删除流程：清旧页关联、失效路由缓存，提交后刷新受影响角色。
        if (!menus.deleteById(oldId).getIsSuccess()) {
            throw new BusinessException("合并攻略文档菜单失败");
        }
    }

    private long ensure(List<MenuDO> all, MenuDTO form) {
        MenuDO found = find(all, form);
        if (found != null) {
            return found.getId();
        }
        // 与 MenuController.addMenu 一致：生成树路径、校验路由名称、分配自增 ID 并处理缓存。
        if (!menus.saveMenu(form)) {
            throw new BusinessException("新增旅游菜单失败：" + form.getName());
        }
        MenuQuery query = new MenuQuery();
        query.setParentId(form.getParentId());
        query.setName(form.getName());
        MenuDO created = find(menus.queryList(query), form);
        if (created == null || guard.roleLinkCount(created.getId()) != 0) {
            throw new BusinessException("新菜单未正确保存或碰到历史角色授权，已取消本次初始化，请检查菜单自增起点");
        }
        all.add(created);
        return created.getId();
    }

    private MenuDO find(List<MenuDO> all, MenuDTO form) {
        MenuDO found = null;
        for (MenuDO row : all) {
            boolean sibling = Objects.equals(row.getParentId(), form.getParentId());
            boolean sameName = sibling && form.getName().equalsIgnoreCase(row.getName());
            boolean samePath = sibling && form.getRoutePath() != null && form.getRoutePath().equalsIgnoreCase(row.getRoutePath());
            boolean sameRoute = form.getRouteName() != null && form.getRouteName().equalsIgnoreCase(row.getRouteName());
            boolean sameView = "M".equals(form.getType()) && form.getComponent().equalsIgnoreCase(row.getComponent());
            boolean samePerm = form.getPerm() != null && form.getPerm().equalsIgnoreCase(row.getPerm());
            if (!sameName && !samePath && !sameRoute && !sameView && !samePerm) {
                continue;
            }
            if (found != null || !sibling || !form.getType().equals(row.getType())
                    || !same(form.getPerm(), row.getPerm()) || !same(form.getComponent(), row.getComponent())
                    || !same(form.getRouteName(), row.getRouteName()) || !same(form.getRoutePath(), row.getRoutePath())) {
                throw new BusinessException("菜单或权限与现有记录冲突，未覆盖：" + form.getName() + "，ID " + row.getId());
            }
            found = row;
        }
        return found;
    }

    private static boolean same(String expected, String actual) {
        return Objects.toString(expected, "").equals(Objects.toString(actual, ""));
    }

    private static MenuDTO node(Long parentId, String type, String name, int sort) {
        MenuDTO form = new MenuDTO();
        form.setParentId(parentId);
        form.setType(type);
        form.setName(name);
        form.setSort(sort);
        form.setScope(2);
        form.setVisible(0);
        form.setKeepAlive("M".equals(type) ? 1 : 0);
        form.setAlwaysShow(0);
        return form;
    }

    private static String label(String action) {
        return switch (action) {
            case "list" -> "查看";
            case "create" -> "新增";
            case "update" -> "编辑";
            case "status" -> "启用/停用";
            case "delete" -> "删除";
            case "reindex" -> "重建索引";
            case "initialize" -> "初始化向量集合";
            default -> throw new IllegalArgumentException(action);
        };
    }
}
