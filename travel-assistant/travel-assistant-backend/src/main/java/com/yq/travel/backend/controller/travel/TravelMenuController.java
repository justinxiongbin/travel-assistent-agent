package com.yq.travel.backend.controller.travel;

import com.yq.travel.backend.common.annotation.RepeatSubmit;
import com.yq.travel.backend.security.service.PermissionService;
import com.yq.travel.backend.service.travel.TravelMenuInitializer;
import com.yq.travel.framework.arch.contract.Result;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class TravelMenuController {
    private final TravelMenuInitializer initializer;
    private final PermissionService permissions;

    @Operation(summary = "补齐旅游菜单；如有旧攻略页，合并页面入口并保留原按钮授权")
    @PostMapping("/api/v1/menus/init-travel")
    @RepeatSubmit
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('sys:menu:create')")
    public Result<Integer> initialize() {
        return Result.success(initializer.initialize(() -> permissions.hasPerm("sys:menu:update")
                && permissions.hasPerm("sys:menu:delete") && permissions.hasPerm("sys:role:assign")));
    }
}
