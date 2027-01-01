package com.github.davidnewcomb.daub;

import com.sun.net.httpserver.HttpServer;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Drives Open URL the way a person would: menu, dialog, OK, picture on the canvas. */
@Tag("ui")
class UrlUiTest {
    static Daub frame;
    static CanvasPanel canvas;
    static String base;
    static HttpServer server;

    @BeforeAll
    static void openWindow() throws Exception {
        server = startServer();
        SwingUtilities.invokeAndWait(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) { }
            frame = new Daub();
            frame.setSize(900, 680);
            frame.setVisible(true);
        });
        settle(300);
        SwingUtilities.invokeAndWait(() -> canvas = find(frame, CanvasPanel.class));
    }

    @AfterAll
    static void closeWindow() throws Exception {
        server.stop(0);
        SwingUtilities.invokeAndWait(() -> frame.dispose());
    }

    @Test
    void opensAPictureFromAnAddress() throws Exception {
        openUrl(base + "/cat.png", "urldialog.png");
        expect(canvas.getImage().getWidth() == 40 && canvas.getImage().getHeight() == 30,
                "the downloaded picture replaced the canvas");
        expect((canvas.getImage().getRGB(5, 5) & 0xFFFFFF) == 0x3F48CC, "its pixels are intact");
        expect(frame.getTitle().startsWith("cat.png"), "the title names the picture ["
                + frame.getTitle() + "]");
        expect(!canvas.isDirty(), "a freshly opened picture is not dirty");

        // A protected picture: Open URL, then the sign-in prompt, then the picture.
        openProtected(base + "/secret.png", "djn", "paint",
                "signin.png");
        expect(canvas.getImage().getWidth() == 60, "signing in loads the protected picture");
        expect(frame.getTitle().startsWith("secret.png"), "the title names it ["
                + frame.getTitle() + "]");

        // A bad address must complain and leave the picture alone.
        openUrl("ftp://example.com/cat.png", null);
        dismissDialog();
        expect(canvas.getImage().getWidth() == 60, "a refused address leaves the canvas as it was");
    }

    /** Clicks Open URL…, types into the modal dialog, then presses OK. */
    static void openUrl(String url, String screenshot) throws Exception {
        SwingUtilities.invokeLater(() -> item("Open URL…").doClick());   // blocks on the dialog
        settle(600);

        JDialog dialog = visibleDialog();
        expect(dialog != null, "the Open URL dialog appeared");
        JTextField field = find(dialog, JTextField.class);
        expect(field != null, "the dialog has somewhere to type the address");
        SwingUtilities.invokeAndWait(() -> field.setText(url));
        if (screenshot != null) Screens.shoot(dialog, screenshot);
        SwingUtilities.invokeAndWait(() -> button(dialog, "OK").doClick());
        settle(900);    // the download runs on a worker thread
    }

    /** Opens a password-protected address, answering the sign-in prompt. */
    static void openProtected(String url, String user, String password, String screenshot)
            throws Exception {
        SwingUtilities.invokeLater(() -> item("Open URL…").doClick());
        settle(600);
        JDialog addressDialog = visibleDialog();
        JTextField address = find(addressDialog, JTextField.class);
        SwingUtilities.invokeAndWait(() -> address.setText(url));
        SwingUtilities.invokeAndWait(() -> button(addressDialog, "OK").doClick());
        settle(900);        // the worker runs, gets a 401 and asks to sign in

        JDialog signIn = visibleDialog();
        expect(signIn != null, "the sign-in prompt appeared");
        List<JTextField> fields = new ArrayList<>();
        collect(signIn, JTextField.class, fields);
        JPasswordField secret = find(signIn, JPasswordField.class);
        JTextField name = fields.stream().filter(f -> !(f instanceof JPasswordField))
                .findFirst().orElse(null);
        expect(name != null && secret != null, "it asks for a user name and a password");
        SwingUtilities.invokeAndWait(() -> {
            name.setText(user);
            secret.setText(password);
        });
        if (screenshot != null) Screens.shoot(signIn, screenshot);
        SwingUtilities.invokeAndWait(() -> button(signIn, "OK").doClick());
        settle(1000);
    }

    /** Closes whatever warning is on screen. */
    static void dismissDialog() throws Exception {
        JDialog dialog = visibleDialog();
        expect(dialog != null, "a refused address is reported");
        SwingUtilities.invokeAndWait(() -> button(dialog, "OK").doClick());
        settle(300);
    }

    static JDialog visibleDialog() {
        for (Window window : Window.getWindows()) {
            if (window instanceof JDialog dialog && dialog.isVisible()) return dialog;
        }
        return null;
    }

    static JButton button(Container root, String text) {
        List<JButton> buttons = new ArrayList<>();
        collect(root, JButton.class, buttons);
        return buttons.stream().filter(b -> text.equalsIgnoreCase(b.getText())).findFirst()
                .orElse(buttons.get(buttons.size() - 1));
    }

    static JMenuItem item(String label) {
        for (int m = 0; m < frame.getJMenuBar().getMenuCount(); m++) {
            JMenu menu = frame.getJMenuBar().getMenu(m);
            for (int i = 0; i < menu.getItemCount(); i++) {
                JMenuItem candidate = menu.getItem(i);
                if (candidate != null && label.equals(candidate.getText())) return candidate;
            }
        }
        throw new IllegalArgumentException("no menu item called " + label);
    }

    static HttpServer startServer() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        BufferedImage img = new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB);
        BufferedImage big = new BufferedImage(60, 45, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setColor(new java.awt.Color(0x3F48CC));
        g.fillRect(0, 0, 40, 30);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        byte[] png = out.toByteArray();
        ByteArrayOutputStream secretOut = new ByteArrayOutputStream();
        ImageIO.write(big, "png", secretOut);
        byte[] secretPng = secretOut.toByteArray();
        server.createContext("/cat.png", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, png.length);
            exchange.getResponseBody().write(png);
            exchange.close();
        });
        com.sun.net.httpserver.HttpContext secret = server.createContext("/secret.png", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, secretPng.length);
            exchange.getResponseBody().write(secretPng);
            exchange.close();
        });
        secret.setAuthenticator(new com.sun.net.httpserver.BasicAuthenticator("Dev World") {
            @Override
            public boolean checkCredentials(String user, String password) {
                return user.equals("djn") && password.equals("paint");
            }
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        return server;
    }

    static void settle(int millis) throws Exception {
        Thread.sleep(millis);
        SwingUtilities.invokeAndWait(() -> { });
    }

    static <T> T find(Container root, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(root, type, out);
        return out.isEmpty() ? null : out.get(0);
    }

    static <T> void collect(Container root, Class<T> type, List<T> out) {
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) out.add(type.cast(child));
            if (child instanceof Container container) collect(container, type, out);
        }
    }

    static void expect(boolean ok, String what) {
        assertTrue(ok, what);
    }
}
