package com.yq.travel.backend.service.travel.vector;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.yq.travel.backend.config.property.QdrantProperties;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.URI;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static com.yq.travel.backend.service.travel.vector.TravelVectors.Kind.FAQ;
import static org.assertj.core.api.Assertions.*;

class QdrantClientTest {
    @Test
    void inspectIsReadOnlyAndInitializationNeverReplacesAnExistingCollection() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var config = new QdrantProperties();
        config.setEnabled(true);
        config.setFaqCollection("travel_faq");
        config.setVectorSize(1024);
        config.setDistance(QdrantProperties.Distance.COSINE);
        config.setUrl(new URI("http://127.0.0.1:" + server.getAddress().getPort()));
        var json = new ObjectMapper();
        var puts = new AtomicInteger();
        Map<String,Object> schema = new HashMap<>();
        server.createContext("/collections/travel_faq", exchange -> {
            try (exchange) {
                if ("GET".equals(exchange.getRequestMethod()) && puts.get() == 0) {
                    exchange.sendResponseHeaders(404,-1);
                    return;
                }
                if ("PUT".equals(exchange.getRequestMethod())) {
                    puts.incrementAndGet();
                    var body = json.readTree(exchange.getRequestBody());
                    if (exchange.getRequestURI().getPath().endsWith("/index")) {
                        schema.put(body.get("field_name").asText(),Map.of("data_type",body.get("field_schema").asText()));
                    }
                }
                Map<String,Object> params = Map.of("vectors",Map.of("size",1024,"distance","Cosine"));
                byte[] response = json.writeValueAsBytes(Map.of("status","ok","result",
                        Map.of("config",Map.of("params",params),"payload_schema",schema)));
                exchange.sendResponseHeaders(200,response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        try {
            var client = new QdrantClient(config);
            assertThatThrownBy(() -> client.inspect(FAQ,false)).hasMessageContaining("不存在");
            assertThat(puts.get()).isZero();
            assertThat(client.inspect(FAQ,true)).contains("1024");
            assertThat(schema).containsOnlyKeys("category","faq_id","index_revision");
            client.inspect(FAQ,true);
            assertThat(puts.get()).isEqualTo(4);
            config.setVectorSize(512);
            assertThatThrownBy(() -> client.inspect(FAQ,true)).hasMessageContaining("不兼容");
            assertThat(puts.get()).isEqualTo(4);
        } finally {
            server.stop(0);
        }
    }
}
