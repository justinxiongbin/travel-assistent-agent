package com.yq.travel.backend.security.filter;

import cn.hutool.captcha.generator.CodeGenerator;
import com.yq.travel.backend.common.constant.SecurityConstants;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class CaptchaValidationFilterTest {
    @SuppressWarnings("unchecked")
    @Test
    void verifiedJsonLoginKeepsTheOriginalBodyForTheController() throws Exception {
        RedisTemplate<String, Object> redis = mock(RedisTemplate.class);
        ValueOperations<String, Object> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenReturn("expected");
        var generator = mock(CodeGenerator.class);
        when(generator.verify("expected", "answer")).thenReturn(true);

        var request = new MockHttpServletRequest("POST", SecurityConstants.LOGIN_PATH);
        request.setContentType("application/json");
        byte[] body = """
                {"captchaId":"test","captchaCode":"answer","username":"example"}
                """.getBytes(StandardCharsets.UTF_8);
        request.setContent(body);
        AtomicBoolean called = new AtomicBoolean();
        FilterChain controller = (req, res) -> {
            called.set(true);
            assertThat(req.getInputStream().readAllBytes()).containsExactly(body);
            assertThat(req.getInputStream().readAllBytes()).containsExactly(body);
        };
        new CaptchaValidationFilter(redis, generator).doFilter(request, new MockHttpServletResponse(), controller);
        assertThat(called).isTrue();
        verify(generator).verify("expected", "answer");
    }
}
