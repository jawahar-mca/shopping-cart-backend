package com.shoppingcart.order.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fetches and caches Google OIDC ID tokens from the GCP metadata server for
 * invoking private Cloud Run services. No-op when running locally.
 */
@Component
public class CloudRunIdTokenProvider {

    private static final String METADATA_URL =
            "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/identity?audience=";
    // Google OIDC ID tokens expire after 1 hour; refresh at 50 minutes.
    private static final long TOKEN_TTL_SECONDS = 3000L;

    private final boolean enabled;
    private final HttpClient httpClient;
    private final Map<String, CachedToken> tokenCache = new ConcurrentHashMap<>();

    public CloudRunIdTokenProvider(
            @Value("${cloudrun.auth.enabled:${K_SERVICE:}}") String enabledFlag
    ) {
        this.enabled = enabledFlag != null && !enabledFlag.isBlank() && !"false".equalsIgnoreCase(enabledFlag);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public Optional<String> getBearerToken(String targetBaseUrl) {
        if (!enabled || targetBaseUrl == null || !targetBaseUrl.startsWith("https://")) {
            return Optional.empty();
        }

        URI uri = URI.create(targetBaseUrl);
        String audience = "https://" + uri.getHost();
        CachedToken cached = tokenCache.get(audience);
        if (cached != null && Instant.now().isBefore(cached.expiresAt())) {
            return Optional.of(cached.token());
        }

        String encodedAudience = URLEncoder.encode(audience, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(METADATA_URL + encodedAudience))
                .header("Metadata-Flavor", "Google")
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException(
                        "Metadata server returned HTTP " + response.statusCode() + " for audience " + audience);
            }
            String token = response.body().trim();
            tokenCache.put(audience, new CachedToken(token, Instant.now().plusSeconds(TOKEN_TTL_SECONDS)));
            return Optional.of(token);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while fetching Cloud Run ID token", ex);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to fetch Cloud Run ID token for audience " + audience, ex);
        }
    }

    private record CachedToken(String token, Instant expiresAt) {}
}
