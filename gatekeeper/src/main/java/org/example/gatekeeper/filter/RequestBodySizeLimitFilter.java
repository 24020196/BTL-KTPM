package org.example.gatekeeper.filter;

import java.io.ByteArrayOutputStream;
import java.util.Set;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferFactory;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Enforces {@code gatekeeper.max-body-bytes} on both Content-Length and chunked streams,
 * and caches bounded bodies so idempotent retries can safely replay payloads.
 */
public final class RequestBodySizeLimitFilter implements GlobalFilter, Ordered {
    public static final int ORDER = -400;
    private static final Set<HttpMethod> BODY_METHODS = Set.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH);

    private final long maxBodyBytes;
    private final GatekeeperErrorWriter errorWriter;

    public RequestBodySizeLimitFilter(long maxBodyBytes, GatekeeperErrorWriter errorWriter) {
        this.maxBodyBytes = Math.max(1L, maxBodyBytes);
        this.errorWriter = errorWriter;
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        long contentLength = request.getHeaders().getContentLength();
        if (contentLength > maxBodyBytes) {
            return rejectTooLarge(exchange);
        }
        HttpMethod method = request.getMethod();
        if (method == null || !BODY_METHODS.contains(method)) {
            return chain.filter(exchange);
        }

        return request.getBody()
                .scan(new BoundedBodyBuffer(), (acc, buf) -> {
                    try {
                        if (!acc.exceeded) {
                            int readable = buf.readableByteCount();
                            if (acc.size + readable > maxBodyBytes) {
                                acc.exceeded = true;
                                acc.bytes.reset();
                            } else if (readable > 0) {
                                byte[] chunk = new byte[readable];
                                buf.read(chunk);
                                acc.bytes.writeBytes(chunk);
                                acc.size += readable;
                            }
                        }
                        return acc;
                    } finally {
                        DataBufferUtils.release(buf);
                    }
                })
                .takeUntil(acc -> acc.exceeded)
                .last()
                .flatMap(acc -> {
                    if (acc.exceeded) {
                        return rejectTooLarge(exchange);
                    }
                    byte[] cachedBytes = acc.bytes.toByteArray();
                    DataBufferFactory bufferFactory = exchange.getResponse().bufferFactory();
                    ServerHttpRequest decorated = new ServerHttpRequestDecorator(request) {
                        @Override
                        public Flux<DataBuffer> getBody() {
                            if (cachedBytes.length == 0) {
                                return Flux.empty();
                            }
                            return Flux.defer(() -> Flux.just(bufferFactory.wrap(cachedBytes)));
                        }
                    };
                    return chain.filter(exchange.mutate().request(decorated).build());
                });
    }

    private Mono<Void> rejectTooLarge(ServerWebExchange exchange) {
        return errorWriter.write(
                exchange,
                HttpStatus.PAYLOAD_TOO_LARGE,
                "PAYLOAD_TOO_LARGE",
                "Kích thước dữ liệu gửi lên vượt quá giới hạn cho phép.",
                null);
    }

    private static final class BoundedBodyBuffer {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        long size;
        boolean exceeded;
    }
}
