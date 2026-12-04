package com.codeorbit.social;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

/** Allow only HTTPS links on the expected service, including its subdomains. */
public final class ProfileLinkValidator {
    private ProfileLinkValidator() {}
    public static boolean valid(String raw, Set<String> allowedDomains) {
        if (raw == null || raw.isBlank()) return true;
        try {
            URI uri = URI.create(raw.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null || uri.getPort() != -1) return false;
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            return allowedDomains.stream().anyMatch(domain -> host.equals(domain) || host.endsWith("." + domain));
        } catch (IllegalArgumentException ex) { return false; }
    }
}
