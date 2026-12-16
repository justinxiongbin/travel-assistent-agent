package com.yq.travel.api.service.visitor.impl;

import com.yq.travel.api.controller.visitor.MapController;
import com.yq.travel.api.security.SignInLimiter;
import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.framework.exception.VisitorException;
import com.yq.travel.service.visitor.VisitorAccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaticMapServiceImplTest {

    @Mock
    private VisitorAccountService visitorAccountService;

    @Mock
    private SignInLimiter signInLimiter;

    @Mock
    private HttpClient httpClient;

    @Mock
    private HttpResponse<byte[]> upstreamResponse;

    private MapController mapController;

    @BeforeEach
    void setUp() throws Exception {
        when(visitorAccountService.identity("Bearer test", false)).thenReturn(Principal.builder().id(12L).build());
        when(httpClient.<byte[]>send(any(), any())).thenReturn(upstreamResponse);
        when(upstreamResponse.statusCode()).thenReturn(200);
        mapController = new MapController(
                new StaticMapServiceImpl(visitorAccountService, signInLimiter, "test-key", httpClient));
    }

    @Test
    void returnsOriginalImageWithoutCachingAndLimitsBothUserAndAddress() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0};
        when(upstreamResponse.body()).thenReturn(png);
        ResponseEntity<byte[]> response = loadMap();
        assertArrayEquals(png, response.getBody());
        assertEquals(MediaType.IMAGE_PNG, response.getHeaders().getContentType());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        verify(signInLimiter).check("map:12");
        verify(signInLimiter).check("maps:127.0.0.1");
    }

    @Test
    void rejectsUpstreamErrorTextEvenWhenStatusIsOk() {
        when(upstreamResponse.body()).thenReturn("{\"status\":\"0\"}".getBytes(StandardCharsets.UTF_8));
        VisitorException exception = assertThrows(VisitorException.class, this::loadMap);
        assertEquals(502, exception.status());
    }

    private ResponseEntity<byte[]> loadMap() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        return mapController.map("Bearer test", 121, 31, 12, 500, 300, request);
    }

}
