package com.github.davidnewcomb.daub;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Authenticator;
import java.net.PasswordAuthentication;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.imageio.ImageIO;

/** Loading a picture from a web address. Only http and https are supported. */
public final class UrlImages {

    /** Refuse bodies larger than this, so a wrong address cannot exhaust memory. */
    public static final long MAX_BYTES = 64L * 1024 * 1024;

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    private UrlImages() { }

    /**
     * Turns what the user typed into an http or https address, assuming https when no
     * scheme is given.
     *
     * @throws IllegalArgumentException with a message fit to show the user.
     */
    public static URI parse(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) throw new IllegalArgumentException("Type an address first.");

        URI uri = tryParse(trimmed);
        // "example.com/cat.png" and "localhost:8000/cat.png" are addresses too, not schemes.
        if ((uri == null || !isWeb(uri)) && !trimmed.contains("://")) {
            URI assumed = tryParse("https://" + trimmed);
            if (assumed != null && isWeb(assumed)) uri = assumed;
        }
        if (uri == null) throw new IllegalArgumentException("That is not a valid web address.");

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new IllegalArgumentException("Daub can only open http and https addresses"
                    + (scheme.isEmpty() ? "." : ", not " + scheme + ":."));
        }
        if (uri.getHost() == null || uri.getHost().isEmpty()) {
            throw new IllegalArgumentException("That address is missing a server name.");
        }
        return uri;
    }

    /**
     * Supplies a user name and password when a server asks for one.
     * Called off the event thread, so an implementation that prompts must hop to it.
     */
    @FunctionalInterface
    public interface Credentials {
        /** @return what to try for this host and realm, or null to give up. */
        PasswordAuthentication forRealm(String host, String realm);
    }

    /** Thrown when the sign-in prompt is dismissed: a choice, not a failure to report. */
    public static class Cancelled extends IOException {
        public Cancelled() { super("Sign in cancelled."); }
    }

    /** Downloads and decodes the picture. Call this off the event thread. */
    public static BufferedImage fetch(URI uri) throws IOException, InterruptedException {
        return fetch(uri, null);
    }

    /**
     * Downloads and decodes the picture, asking {@code credentials} if the server wants a
     * login. Any user name and password embedded in the address is tried first.
     */
    public static BufferedImage fetch(URI uri, Credentials credentials)
            throws IOException, InterruptedException {
        Credentials resolved = withEmbedded(uri, credentials);
        boolean[] supplied = {false};       // did anyone actually hand over a password?
        Credentials tracked = resolved == null ? null : (host, realm) -> {
            PasswordAuthentication given = resolved.forRealm(host, realm);
            if (given != null) supplied[0] = true;
            return given;
        };
        HttpClient.Builder builder = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)   // never https to http, never other schemes
                .version(httpVersion(uri))
                .connectTimeout(TIMEOUT);
        if (tracked != null) {
            // An Authenticator is only consulted by the host that issued the challenge, so
            // credentials cannot leak to a redirect target the way a fixed header would.
            builder.authenticator(new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    return tracked.forRealm(getRequestingHost(), getRequestingPrompt());
                }
            });
        }
        HttpClient client = builder.build();
        HttpRequest request = HttpRequest.newBuilder(withoutUserInfo(uri))
                .header("User-Agent", "Daub/1.0")
                .header("Accept", "image/*")
                .timeout(TIMEOUT)
                .GET()
                .build();

        HttpResponse<InputStream> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException e) {
            // How HttpClient reports that the authenticator stopped supplying credentials.
            if ("No credentials provided".equals(e.getMessage())) {
                if (!supplied[0]) throw new Cancelled();
                throw new IOException("The user name or password was not accepted.");
            }
            throw e;
        }
        try (InputStream body = response.body()) {
            if (response.statusCode() == 401) throw new IOException(unauthorized(response));
            if (response.statusCode() != 200) {
                throw new IOException("The server answered " + response.statusCode()
                        + " for that address.");
            }
            byte[] bytes = body.readNBytes((int) MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) {
                throw new IOException("That picture is larger than " + (MAX_BYTES / 1024 / 1024) + " MB.");
            }
            BufferedImage loaded = ImageIO.read(new ByteArrayInputStream(bytes));
            if (loaded == null) {
                throw new IOException("That address did not return a picture Daub can read.");
            }
            return loaded;
        }
    }

    /**
     * HTTP/2 is negotiated cleanly over TLS, but over plain http the client has to ask for an
     * h2c upgrade, and servers that accept the upgrade header without answering leave the
     * request hanging until it times out. Plain http therefore stays on HTTP/1.1.
     */
    private static HttpClient.Version httpVersion(URI uri) {
        return "https".equalsIgnoreCase(uri.getScheme())
                ? HttpClient.Version.HTTP_2
                : HttpClient.Version.HTTP_1_1;
    }

    /** Explains a 401 in terms of what the server actually asked for. */
    private static String unauthorized(HttpResponse<?> response) {
        String challenge = response.headers().firstValue("www-authenticate").orElse("");
        String scheme = challenge.isBlank() ? "" : challenge.split("[\\s,]")[0];
        if (!scheme.isEmpty() && !scheme.equalsIgnoreCase("Basic")) {
            return "That server asked for " + scheme + " authentication, which Daub cannot do.";
        }
        return "The user name or password was not accepted.";
    }

    /** Tries any user:password in the address once, then falls back to asking. */
    private static Credentials withEmbedded(URI uri, Credentials fallback) {
        String info = uri.getUserInfo();
        if (info == null || info.isEmpty()) return fallback;
        String host = uri.getHost();
        int colon = info.indexOf(':');
        String user = colon < 0 ? info : info.substring(0, colon);
        char[] password = (colon < 0 ? "" : info.substring(colon + 1)).toCharArray();
        AtomicBoolean offered = new AtomicBoolean();
        return (askedHost, realm) -> {
            if (!offered.getAndSet(true) && host.equalsIgnoreCase(askedHost)) {
                return new PasswordAuthentication(user, password);
            }
            return fallback == null ? null : fallback.forRealm(askedHost, realm);
        };
    }

    /** The address as sent: credentials travel in the auth header, never in the request line. */
    private static URI withoutUserInfo(URI uri) {
        if (uri.getUserInfo() == null) return uri;
        try {
            return new URI(uri.getScheme(), null, uri.getHost(), uri.getPort(),
                    uri.getPath(), uri.getQuery(), uri.getFragment());
        } catch (URISyntaxException e) {
            return uri;
        }
    }

    /** A short name for the title bar: the last path segment, or the host. */
    public static String nameFor(URI uri) {
        String path = uri.getPath();
        if (path != null && !path.isEmpty()) {
            String last = path.substring(path.lastIndexOf('/') + 1);
            if (!last.isBlank()) return last;
        }
        return uri.getHost();
    }

    private static URI tryParse(String text) {
        try {
            return new URI(text);
        } catch (URISyntaxException e) {
            return null;
        }
    }

    private static boolean isWeb(URI uri) {
        String scheme = uri.getScheme();
        if (scheme == null) return false;
        scheme = scheme.toLowerCase(Locale.ROOT);
        return (scheme.equals("http") || scheme.equals("https"))
                && uri.getHost() != null && !uri.getHost().isEmpty();
    }
}
