package org.example.shared.api;

import java.util.Objects;

/**
 * Shared Redis key contract across backend cache, auth rate limiting, and gatekeeper edge quota.
 */
public final class RedisKeys {
    public static final String MENU_META_VERSION = "byteme:menu:meta:version";
    public static final String MENU_STOCK_ALL = "byteme:menu:stock:all";

    private RedisKeys() {
    }

    public static String menuMetaAll(long version) {
        return "byteme:menu:meta:v" + version + ":all";
    }

    public static String menuMetaByCategory(long version, long categoryId) {
        return "byteme:menu:meta:v" + version + ":cat:" + categoryId;
    }

    public static String menuMetaDetail(long version, long foodId) {
        return "byteme:menu:meta:v" + version + ":detail:" + foodId;
    }

    public static String menuStock(long foodId) {
        return "byteme:menu:stock:" + foodId;
    }

    public static String rateLimitIp(String route, String ip) {
        String normalizedRoute = Objects.requireNonNull(route, "route must not be null").trim();
        String normalizedIp = Objects.requireNonNull(ip, "ip must not be null").trim();
        if (normalizedRoute.isEmpty() || normalizedIp.isEmpty()) {
            throw new IllegalArgumentException("route and ip must not be blank");
        }
        return "byteme:rl:ip:" + normalizedRoute + ":" + normalizedIp;
    }

    public static String rateLimitEmail(String emailHash) {
        String normalizedHash = Objects.requireNonNull(emailHash, "emailHash must not be null").trim();
        if (normalizedHash.isEmpty()) {
            throw new IllegalArgumentException("emailHash must not be blank");
        }
        return "byteme:rl:email:" + normalizedHash;
    }
}
