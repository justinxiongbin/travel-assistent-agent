package com.yq.travel.framework.utils;

import com.yq.travel.framework.biz.constants.Constants;
import org.apache.http.Consts;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.config.ConnectionConfig;
import org.apache.http.config.SocketConfig;
import org.apache.http.conn.ConnectionKeepAliveStrategy;
import org.apache.http.conn.ssl.NoopHostnameVerifier;
import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
import org.apache.http.entity.ContentType;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.impl.nio.client.CloseableHttpAsyncClient;
import org.apache.http.impl.nio.client.HttpAsyncClients;
import org.apache.http.impl.nio.reactor.IOReactorConfig;
import org.apache.http.nio.conn.ssl.SSLIOSessionStrategy;
import org.apache.http.protocol.HttpContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.nio.charset.Charset;
import java.security.NoSuchAlgorithmException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

public class HttpClientUtils {

    private static final Logger Log = LoggerFactory.getLogger(HttpClientUtils.class);

    public static final ContentType CONTENTTYPE_TEXTPLAIN = ContentType.create("text/plain",
            Consts.UTF_8);

    private static final int SOCKET_TIMOUT = 1000 * 15;

    private static final int CONNECT_TIMOUT = 1000 * 5;

    private volatile static CloseableHttpAsyncClient httpclient;

    private volatile static CloseableHttpClient syncHttpclient;

    private static final Lock lockAsync = new ReentrantLock();

    private static final Lock lockSync = new ReentrantLock();

    public static CloseableHttpAsyncClient getAsyncClient() {
        if (null == httpclient) {
            if (lockAsync.tryLock()) {
                if (null == httpclient) {
                    try {
                        SSLContext sslcontext = getSSLContext();
                        sslcontext.init(null, new TrustManager[]{trustManager}, null);
                        SSLIOSessionStrategy sslSessionStrategy =
                                new SSLIOSessionStrategy(sslcontext, new String[]{
                                        "SSLv3", "TLSv1", "TLSv1.1", "TLSv1.2"}, null,
                                        NoopHostnameVerifier.INSTANCE);
                        IOReactorConfig ioReactorConfig =
                                IOReactorConfig.custom().setConnectTimeout(CONNECT_TIMOUT)
                                        .setSoTimeout(SOCKET_TIMOUT).build();
                        httpclient = HttpAsyncClients
                                .custom()
                                .setUserAgent("http-hengsu")
                                .setSSLStrategy(sslSessionStrategy)
                                .setMaxConnPerRoute(10)
                                .setMaxConnTotal(100)
                                .setDefaultIOReactorConfig(ioReactorConfig)
                                .setDefaultRequestConfig(
                                        RequestConfig.custom().setConnectTimeout(CONNECT_TIMOUT)
                                                .setSocketTimeout(SOCKET_TIMOUT).build())
                                .setDefaultConnectionConfig(
                                        ConnectionConfig.custom().setCharset(Charset.forName(Constants.ENCODING_UTF8))
                                                .build()).disableAuthCaching().disableCookieManagement().build();
                    } catch (Exception e) {
                        Log.error(e.getMessage(), e);
                    }
                }
                lockAsync.unlock();
            }
        }
        return httpclient;
    }

    public static CloseableHttpClient getSyncClient() {
        if (null == syncHttpclient) {
            if (lockSync.tryLock()) {
                if (null == syncHttpclient) {
                    try {
                        SSLContext sslcontext = getSSLContext();
                        sslcontext.init(null, new TrustManager[]{trustManager}, null);
                        SSLConnectionSocketFactory sslConnectionSocketFactory =
                                new SSLConnectionSocketFactory(
                                        sslcontext, new String[]{"SSLv3", "TLSv1", "TLSv1.1", "TLSv1.2"},
                                        null,
                                        NoopHostnameVerifier.INSTANCE);
                        SocketConfig socketConfig =
                                SocketConfig.custom().setSoTimeout(SOCKET_TIMOUT).build();
                        ConnectionKeepAliveStrategy connectionKeepAliveStrategy = new ConnectionKeepAliveStrategy() {
                            @Override
                            public long getKeepAliveDuration(org.apache.http.HttpResponse httpResponse,
                                                             HttpContext httpContext) {
                                return 20 * 1000; // 20 seconds,because tomcat default keep-alive timeout is 20s
                            }
                        };

                        syncHttpclient = HttpClients
                                .custom()
                                .setUserAgent("http-qt")
                                .setSSLSocketFactory(sslConnectionSocketFactory)
                                .setMaxConnPerRoute(10)
                                .setMaxConnTotal(100)
                                .setDefaultSocketConfig(socketConfig)
                                .setKeepAliveStrategy(connectionKeepAliveStrategy)//策略
                                .setDefaultRequestConfig(
                                        RequestConfig.custom().setConnectTimeout(CONNECT_TIMOUT)
                                                .setSocketTimeout(SOCKET_TIMOUT).build())
                                .setDefaultConnectionConfig(
                                        ConnectionConfig.custom().setCharset(Charset.forName(Constants.ENCODING_UTF8))
                                                .build()).disableAuthCaching().disableCookieManagement().build();
                    } catch (Exception e) {
                        Log.error(e.getMessage(), e);
                    }
                }
                lockSync.unlock();
            }
        }
        return syncHttpclient;
    }

    private static SSLContext getSSLContext() throws NoSuchAlgorithmException {
        return SSLContext.getInstance("SSL");
    }

    // 自定义私有类
    private final static TrustManager trustManager = new X509TrustManager() {

        @Override
        public void checkClientTrusted(X509Certificate[] arg0, String arg1) throws CertificateException {

        }

        @Override
        public void checkServerTrusted(X509Certificate[] arg0, String arg1) throws CertificateException {

        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return null;
        }
    };

}
