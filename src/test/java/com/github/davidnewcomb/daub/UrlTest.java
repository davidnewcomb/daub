package com.github.davidnewcomb.daub;

import com.sun.net.httpserver.HttpServer;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.PasswordAuthentication;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Open URL: what counts as an address, and what comes back over http. */
class UrlTest {
    static String base;
    static int port;
    static byte[] cat;

    static HttpServer server;

    @BeforeAll
    static void startTestServer() throws Exception {
        cat = png();
        server = startServer();
    }

    @AfterAll
    static void stopTestServer() {
        if (server != null) server.stop(0);
    }

    // ------------------------------------------------------------- parsing

    @Test
    void parsing() {
        expect(UrlImages.parse("https://example.com/cat.png").getHost().equals("example.com"), "https");
        expect(UrlImages.parse("http://example.com/cat.png").getScheme().equals("http"), "http");
        expect(UrlImages.parse("  https://example.com/cat.png  ").getPath().equals("/cat.png"),
                "surrounding space is trimmed");
        expect(UrlImages.parse("HTTPS://Example.com/cat.png") != null, "scheme case does not matter");
        expect(UrlImages.parse("example.com/cat.png").getScheme().equals("https"),
                "a missing scheme becomes https");
        expect(UrlImages.parse("localhost:8000/cat.png").getScheme().equals("https"),
                "host:port is an address, not a scheme");

        // Everything that is not http or https must be refused.
        rejects("file:///etc/passwd", "file URLs");
        rejects("FILE:///etc/passwd", "file URLs whatever the case");
        rejects("ftp://example.com/cat.png", "ftp");
        rejects("jar:file:///tmp/x.jar!/cat.png", "jar URLs");
        rejects("javascript:alert(1)", "javascript");
        rejects("data:image/png;base64,AAAA", "data URLs");
        rejects("https://", "an address with no server");
        rejects("", "an empty address");
        rejects("   ", "a blank address");
        rejects("not a url at all", "plain text");
    }

    static void rejects(String input, String what) {
        try {
            UrlImages.parse(input);
            expect(false, "should have refused " + what + ": " + input);
        } catch (IllegalArgumentException e) {
            expect(e.getMessage() != null && !e.getMessage().isBlank(),
                    "refusing " + what + " explains why");
        }
    }

    @Test
    void naming() {
        expect(UrlImages.nameFor(URI.create("https://example.com/art/cat.png")).equals("cat.png"),
                "the title uses the file name");
        expect(UrlImages.nameFor(URI.create("https://example.com/")).equals("example.com"),
                "a bare address falls back to the host");
    }

    // ------------------------------------------------------------ fetching

    @Test
    void fetching() throws Exception {
        BufferedImage loaded = UrlImages.fetch(URI.create(base + "/cat.png"));
        expect(loaded.getWidth() == 40 && loaded.getHeight() == 30, "downloads and decodes the picture");
        expect((loaded.getRGB(5, 5) & 0xFFFFFF) == 0x3F48CC, "the pixels arrive intact");

        expect(UrlImages.fetch(URI.create(base + "/moved")).getWidth() == 40, "follows a redirect");

        expectFailure(base + "/missing", "404", "a missing picture reports the status code");
        expectFailure(base + "/notimage", "picture", "a non-image body is reported");
    }

    // ------------------------------------------------------- http version

    /**
     * Some servers (a Node dev server among them) accept the h2c upgrade header that Java's
     * HttpClient sends by default over plain http, then never answer. Plain http must
     * therefore go out as HTTP/1.1, or the request hangs until it times out.
     */
    @Test
    void httpVersion() throws Exception {
        try (ServerSocket socket = sulkingServer()) {
            long started = System.currentTimeMillis();
            BufferedImage loaded = UrlImages.fetch(
                    URI.create("http://127.0.0.1:" + socket.getLocalPort() + "/cat.png"));
            long took = System.currentTimeMillis() - started;
            expect(loaded.getWidth() == 40, "a server that ignores h2c upgrades still answers");
            expect(took < 5000, "…and answers promptly [" + took + "ms]");
        }
    }

    /** Answers a plain HTTP/1.1 request, but stays silent if asked to upgrade to h2c. */
    static ServerSocket sulkingServer() throws IOException {
        ServerSocket socket = new ServerSocket(0, 0, InetAddress.getByName("127.0.0.1"));
        Thread thread = new Thread(() -> {
            while (!socket.isClosed()) {
                try (Socket client = socket.accept()) {
                    BufferedReader in = new BufferedReader(
                            new InputStreamReader(client.getInputStream(), StandardCharsets.ISO_8859_1));
                    StringBuilder head = new StringBuilder();
                    String line;
                    while ((line = in.readLine()) != null && !line.isEmpty()) {
                        head.append(line).append('\n');
                    }
                    if (head.toString().toLowerCase(java.util.Locale.ROOT).contains("http2-settings")) {
                        Thread.sleep(30_000);       // exactly the hang being guarded against
                        continue;
                    }
                    OutputStream out = client.getOutputStream();
                    out.write(("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: "
                            + cat.length + "\r\nConnection: close\r\n\r\n")
                            .getBytes(StandardCharsets.ISO_8859_1));
                    out.write(cat);
                    out.flush();
                } catch (Exception ignored) {
                    return;
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
        return socket;
    }

    // ------------------------------------------------------ authentication

    @Test
    void authentication() throws Exception {
        expectFailure(base + "/secret.png", "password", "a protected picture needs a login");

        String[] asked = new String[2];
        BufferedImage loaded = UrlImages.fetch(URI.create(base + "/secret.png"), (host, realm) -> {
            asked[0] = host;
            asked[1] = realm;
            return new PasswordAuthentication("djn", "paint".toCharArray());
        });
        expect(loaded.getWidth() == 40, "the right password opens the picture");
        expect("127.0.0.1".equals(asked[0]), "the prompt is told which server is asking");
        expect("Dev World".equals(asked[1]), "…and which realm [" + asked[1] + "]");

        int[] tries = {0};
        try {
            UrlImages.fetch(URI.create(base + "/secret.png"), (host, realm) -> {
                if (tries[0]++ >= 2) return null;
                return new PasswordAuthentication("djn", "wrong".toCharArray());
            });
            expect(false, "a wrong password is refused");
        } catch (IOException e) {
            expect(e.getMessage().contains("not accepted"), "a wrong password says so");
            expect(tries[0] <= 3, "a wrong password does not loop forever [" + tries[0] + " tries]");
        }

        // Credentials can also ride in the address itself.
        URI embedded = UrlImages.parse("http://djn:paint@127.0.0.1:" + port + "/secret.png");
        expect(UrlImages.fetch(embedded).getWidth() == 40, "user:password@host in the address works");

        URI wrongEmbedded = URI.create("http://djn:nope@127.0.0.1:" + port + "/secret.png");
        try {
            UrlImages.fetch(wrongEmbedded, (host, realm) -> null);
            expect(false, "a wrong embedded password is refused");
        } catch (IOException e) {
            expect(true, "a wrong embedded password falls through to the prompt, then fails");
        }

        // Dismissing the prompt is a choice, not a failure worth a warning box.
        try {
            UrlImages.fetch(URI.create(base + "/secret.png"), (host, realm) -> null);
            expect(false, "declining to sign in stops the download");
        } catch (UrlImages.Cancelled e) {
            expect(true, "declining to sign in raises Cancelled, not an error");
        }

        expectFailure(base + "/digest.png", "Digest", "an unsupported scheme is named");
    }

    static void expectFailure(String url, String fragment, String what) throws Exception {
        try {
            UrlImages.fetch(URI.create(url));
            expect(false, what + " (no error raised)");
        } catch (IOException e) {
            expect(e.getMessage().contains(fragment),
                    what + " [message was: " + e.getMessage() + "]");
        }
    }

    static HttpServer startServer() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        byte[] png = cat;
        server.createContext("/cat.png", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, png.length);
            exchange.getResponseBody().write(png);
            exchange.close();
        });
        server.createContext("/moved", exchange -> {
            exchange.getResponseHeaders().add("Location", "/cat.png");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/missing", exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        com.sun.net.httpserver.HttpContext secret = server.createContext("/secret.png", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, png.length);
            exchange.getResponseBody().write(png);
            exchange.close();
        });
        secret.setAuthenticator(new com.sun.net.httpserver.BasicAuthenticator("Dev World") {
            @Override
            public boolean checkCredentials(String user, String password) {
                return user.equals("djn") && password.equals("paint");
            }
        });
        server.createContext("/digest.png", exchange -> {
            exchange.getResponseHeaders().add("WWW-Authenticate",
                    "Digest realm=\"Dev World\", nonce=\"abc\"");
            exchange.sendResponseHeaders(401, -1);
            exchange.close();
        });
        server.createContext("/notimage", exchange -> {
            byte[] body = "<html>not a picture</html>".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/html");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        port = server.getAddress().getPort();
        base = "http://127.0.0.1:" + port;
        return server;
    }

    static byte[] png() throws IOException {
        BufferedImage img = new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setColor(new java.awt.Color(0x3F48CC));
        g.fillRect(0, 0, 40, 30);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- menu

    @Test
    void menu() throws Exception {
        // Builds a frame (without showing it), which a machine with no display cannot do.
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a display");
        String[] labels = new String[2];
        KeyStroke[] keys = new KeyStroke[1];
        SwingUtilities.invokeAndWait(() -> {
            Daub frame = new Daub();
            JMenu fileMenu = frame.getJMenuBar().getMenu(0);
            for (int i = 0; i < fileMenu.getItemCount(); i++) {
                JMenuItem candidate = fileMenu.getItem(i);
                if (candidate != null && "Open URL…".equals(candidate.getText())) {
                    labels[0] = fileMenu.getItem(i - 1).getText();
                    labels[1] = candidate.getText();
                    keys[0] = candidate.getAccelerator();
                }
            }
            frame.dispose();
        });
        expect("Open URL…".equals(labels[1]), "the File menu has an Open URL item");
        expect("Open…".equals(labels[0]), "it sits directly under Open…");
        expect(keys[0] != null, "it has an accelerator");
    }

    static void expect(boolean ok, String what) {
        assertTrue(ok, what);
    }
}
