package io.github.brunorafael7.bugtrail.client;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Optional;
import java.util.regex.Pattern;

/** Checks the address of the API under test. */
public final class ApiAddress {

    private static final Pattern LOOPBACK =
            Pattern.compile("localhost|127(\\.\\d{1,3}){3}|\\[::1]", Pattern.CASE_INSENSITIVE);

    private ApiAddress() {}

    /**
     * Returns the problem with an address, or nothing when it can be used.
     *
     * <p>Tests create and delete data, so only addresses on this computer are allowed.
     */
    public static Optional<String> problem(String address) {
        URI uri;
        try {
            uri = new URI(address);
        } catch (URISyntaxException e) {
            return Optional.of("This address isn't valid. Use one like http://127.0.0.1:8001.");
        }
        String scheme = uri.getScheme();
        if (uri.getHost() == null
                || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
            return Optional.of("Use a full address, such as http://127.0.0.1:8001.");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getRawUserInfo() != null) {
            return Optional.of("Use only the address, without a query, a # part or a user name.");
        }
        if (!LOOPBACK.matcher(uri.getHost()).matches()) {
            return Optional.of("Use an API running on this computer. Tests create and delete data.");
        }
        return Optional.empty();
    }
}
