package com.yq.travel.api.controller.visitor;

import com.yq.travel.api.model.Credentials;
import com.yq.travel.api.model.RegistrationRequest;
import com.yq.travel.api.security.SignInLimiter;
import com.yq.travel.entity.dto.visitor.AuthSession;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.service.visitor.VisitorAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

/** 管理客户端注册与登录态，与后台管理员认证分离。 */
@Slf4j
@Tag(name = "用户认证")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class VisitorAuthController {

    private final VisitorAccountService visitorAccountService;

    private final SignInLimiter signInLimiter;

    /**
     * 注册成功后签发首次登录令牌。
     *
     * @param form 用户名、密码和昵称
     * @param request 用于取得限流来源地址的 HTTP 请求
     * @return 新账号的令牌与用户资料
     */
    @Operation(summary = "注册并登录")
    @PostMapping(value = "/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Result<AuthSession> register(
            @Valid @RequestBody RegistrationRequest form,
            HttpServletRequest request) {
        // 注册与登录共用来源限额，在派生密码前限流。
        signInLimiter.check(request.getRemoteAddr());
        long started = System.nanoTime();
        AuthSession authSession = visitorAccountService.register(form.username(), form.password(), form.nickname());
        log.info("用户注册并登录成功，耗时{}ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        return Result.success(authSession);
    }

    /**
     * 验证已有账号的登录凭据，不自动创建账号。
     *
     * @param credentials 现有账号的用户名和密码
     * @param request 用于取得限流来源地址的 HTTP 请求
     * @return 本次登录的令牌与用户资料
     */
    @Operation(summary = "用户名密码登录")
    @PostMapping("/login")
    public Result<AuthSession> login(
            @Valid @RequestBody Credentials credentials,
            HttpServletRequest request) {
        signInLimiter.check(request.getRemoteAddr());
        long started = System.nanoTime();
        AuthSession authSession = visitorAccountService.login(credentials.username(), credentials.password());
        log.info("用户登录成功，耗时{}ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        return Result.success(authSession);
    }

    /**
     * 仅撤销请求携带的令牌，不影响其他设备的登录态。
     *
     * @param authorization 本次要撤销的 Bearer 认证头
     * @return 不含业务数据的成功结果
     */
    @Operation(summary = "撤销当前设备登录态")
    @PostMapping("/logout")
    public Result<Void> logout(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        long started = System.nanoTime();
        visitorAccountService.logout(authorization);
        log.info("用户退出登录处理完成，耗时{}ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        return Result.success();
    }

}
