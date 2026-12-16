package com.yq.travel.framework.storage;

import com.sun.net.httpserver.HttpServer;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class StorageHttpTest {
    @Test
    void writeSizeDoesNotChangePayloadOrFollowRedirects() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var received = new AtomicReference<byte[]>();
        var length = new AtomicReference<String>();
        server.createContext("/vectors", exchange -> {
            try (exchange) {
                received.set(exchange.getRequestBody().readAllBytes());
                length.set(exchange.getRequestHeaders().getFirst("Content-Length"));
                exchange.getResponseHeaders().add("Location", "/other");
                exchange.sendResponseHeaders(307, -1);
            }
        });
        server.start();
        try {
            var body = "长沙指南与路线\n".repeat(900).getBytes(StandardCharsets.UTF_8);
            var request = new Request.Builder().url("http://127.0.0.1:" + server.getAddress().getPort() + "/vectors")
                    .put(RequestBody.create(body, MediaType.get("text/plain"))).build();
            for (int size : new int[]{0, 768}) {
                received.set(null);
                try (var response = StorageHttp.builder(size).build().newCall(request).execute()) {
                    assertThat(response.code()).isEqualTo(307);
                    assertThat(received.get()).isEqualTo(body);
                    assertThat(length.get()).isEqualTo(String.valueOf(body.length));
                }
            }
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsExtremeWriteSize() {
        assertThatIllegalArgumentException().isThrownBy(() -> StorageHttp.builder(1));
        assertThatIllegalArgumentException().isThrownBy(() -> StorageHttp.builder(8193));
    }
}
