package com.yq.travel.backend.controller.test;

import com.yq.travel.entity.dto.system.UserDTO;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.redis.RedisClient;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "12.测试用例")
@RestController
@RequestMapping("/test")
@RequiredArgsConstructor
public class TestController {

    private final RedisClient redisClient;

    @Operation(summary = "Redis String类型")
    @GetMapping("/redis/string")
    public Result<Object> string(
            @Parameter(description = "key", example = "key") @RequestParam("key") String key,
            @Parameter(description = "value", example = "value") @RequestParam("value") String value) {
        redisClient.set(key, value, 30);
        Object o = redisClient.get(key);
        return Result.success(o);
    }

    @Operation(summary = "Redis String Object类型")
    @GetMapping("/redis/stringObject")
    public Result<UserDTO> stringObject(
            @Parameter(description = "key", example = "key") @RequestParam("key") String key) {
        UserDTO userDTO = new UserDTO();
        userDTO.setId(1L);
        userDTO.setNickname("admin");
        userDTO.setUsername("admin");
        redisClient.set(key, userDTO, 30);
        UserDTO userDTO1 = redisClient.get(key, UserDTO.class);
        return Result.success(userDTO1);
    }

}
