package com.yq.travel.backend.common.runner;

import com.yq.travel.service.system.RoleMenuService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Order(1)
@Component
@RequiredArgsConstructor
public class RolePermsCacheRunner implements ApplicationRunner {

    private final RoleMenuService roleMenuService;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        roleMenuService.initRolePermsCache();
    }


}
