package com.yq.travel.framework.storage;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okio.Buffer;
import okio.BufferedSink;
import okio.ForwardingSink;
import okio.Okio;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.time.Duration;
import java.util.concurrent.locks.LockSupport;

/** MinIO 和 Qdrant 共用。仅在小包正常而大请求超时的开发网络显式启用小块写出。 */
public final class StorageHttp {
    private StorageHttp() {}

    public static OkHttpClient.Builder builder() {
        String value = System.getenv("TRAVEL_ASSISTANT_STORAGE_WRITE_SIZE");
        return builder(value == null || value.isBlank() ? 0 : Integer.parseInt(value));
    }

    static OkHttpClient.Builder builder(int size) {
        var builder = new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                .connectTimeout(Duration.ofSeconds(5)).readTimeout(Duration.ofSeconds(30))
                .writeTimeout(Duration.ofSeconds(30));
        if (size == 0) return builder;
        if (size < 512 || size > 8192) {
            throw new IllegalArgumentException("TRAVEL_ASSISTANT_STORAGE_WRITE_SIZE must be 0 or 512..8192");
        }
        return builder.addNetworkInterceptor(chain -> {
            var request = chain.request();
            var body = request.body();
            if (body == null || body.isDuplex()) return chain.proceed(request);
            // 请求本身、签名与 Content-Length 不变。避免 TCP 合并相邻写入。
            chain.connection().socket().setTcpNoDelay(true);
            var wrapped = new RequestBody() {
                @Override public MediaType contentType() { return body.contentType(); }
                @Override public long contentLength() throws IOException { return body.contentLength(); }
                @Override public boolean isOneShot() { return body.isOneShot(); }

                @Override public void writeTo(BufferedSink sink) throws IOException {
                    sink.flush();
                    BufferedSink out = Okio.buffer(new ForwardingSink(sink) {
                        @Override public void write(Buffer source, long count) throws IOException {
                            while (count > 0) {
                                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                                long bytes = Math.min(count, size);
                                super.write(source, bytes);
                                super.flush();
                                count -= bytes;
                                LockSupport.parkNanos(2_000_000);
                            }
                        }
                    });
                    body.writeTo(out);
                    out.emit();
                }
            };
            return chain.proceed(request.newBuilder().method(request.method(), wrapped).build());
        });
    }
}
