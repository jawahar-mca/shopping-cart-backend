package com.shoppingcart.gateway.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fetches a Google OIDC ID token from the GCP metadata server when routing to
 * private Cloud Run services and sends it in X-Serverless-Authorization so
 * the caller's Firebase JWT in Authorization stays intact for downstream checks.
 */
@Component
public class CloudRunIdTokenFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(CloudRunIdTokenFilter.class);
    private static final String HEADER_SERVERLESS_AUTH = "X-Serverless-Authorization";
    private static final String METADATA_HOST = "http://metadata.google.internal";
    private static final String METADATA_PATH = "/computeMetadata/v1/instance/service-accounts/default/identity";
    // Google OIDC ID tokens expire after 1 hour; refresh at 50 minutes.
    private static final long TOKEN_TTL_SECONDS = 3000L;

    private final boolean enabled;
    private final WebClient metadataClient;
    private final Map<String, CachedToken> tokenCache = new ConcurrentHashMap<>();

    public CloudRunIdTokenFilter(
            @Value("${cloudrun.auth.enabled:${K_SERVICE:}}") String enabledFlag
    ) {
        this.enabled = enabledFlag != null && !enabledFlag.isBlank() && !"false".equalsIgnoreCase(enabledFlag);
        this.metadataClient = WebClient.builder()
                .baseUrl(METADATA_HOST)
                .build();
    }

    @Override
    public int getOrder() {
        // Run after RouteToRequestUrlFilter so GATEWAY_REQUEST_URL_ATTR is populated.
        return Ordered.LOWEST_PRECEDENCE - 1;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!enabled) {
            return chain.filter(exchange);
        }

        URI targetUri = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR);
        if (targetUri == null || !"https".equalsIgnoreCase(targetUri.getScheme()) || targetUri.getHost() == null) {
            return chain.filter(exchange);
        }

        String audience = "https://" + targetUri.getHost();
        return getIdToken(audience)
                .flatMap(token -> {
                    ServerWebExchange mutated = exchange.mutate()
                            .request(builder -> builder.header(HEADER_SERVERLESS_AUTH, "Bearer " + token))
                            .build();
                    return chain.filter(mutated);
                })
                .onErrorResume(ex -> {
                    log.error("Failed to fetch Cloud Run ID token for audience {}: {}", audience, ex.getMessage());
                    return Mono.error(ex);
                });
    }

    private Mono<String> getIdToken(String audience) {
        CachedToken cached = tokenCache.get(audience);
        if (cached != null && Instant.now().isBefore(cached.expiresAt())) {
            return Mono.just(cached.token());
        }

        URI metadataUri = URI.create(
                METADATA_HOST + METADATA_PATH + "?audience="
                        + URLEncoder.encode(audience, StandardCharsets.UTF_8)
        );
        return metadataClient.get()
                .uri(metadataUri)
                .header("Metadata-Flavor", "Google")
                .retrieve()
                .bodyToMono(String.class)
                .map(String::trim)
                .doOnNext(token -> tokenCache.put(
                        audience,
                        new CachedToken(token, Instant.now().plusSeconds(TOKEN_TTL_SECONDS))
                ));
    }

    private record CachedToken(String token, Instant expiresAt) {}
}
