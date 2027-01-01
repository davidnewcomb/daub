import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/**
 * Draws the application icon. Writes a 1024px PNG (which macOS downscales into an iconset)
 * or a multi-size Windows .ico, chosen by the extension of each output path.
 */
public class MakeIcon {

    /** Sizes Windows expects in an .ico. */
    private static final int[] ICO_SIZES = {16, 24, 32, 48, 64, 128, 256};

    public static void main(String[] args) throws Exception {
        BufferedImage master = draw();
        for (String path : args) {
            File out = new File(path);
            if (path.toLowerCase().endsWith(".ico")) {
                writeIco(master, out);
            } else {
                ImageIO.write(atNamedSize(out, master), "png", out);
            }
            System.out.println("wrote " + out);
        }
    }

    /** A PNG named like "daub-256.png" is written at that size; anything else full size. */
    private static BufferedImage atNamedSize(File out, BufferedImage master) {
        Matcher named = Pattern.compile("-(\\d+)\\.png$", Pattern.CASE_INSENSITIVE)
                .matcher(out.getName());
        if (named.find()) {
            int size = Integer.parseInt(named.group(1));
            if (size > 0 && size < master.getWidth()) return scale(master, size);
        }
        return master;
    }

    private static BufferedImage draw() {
        int s = 1024;
        BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        // Rounded canvas with a soft paper gradient.
        Shape plate = new RoundRectangle2D.Float(s * 0.07f, s * 0.07f, s * 0.86f, s * 0.86f,
                s * 0.22f, s * 0.22f);
        g.setPaint(new GradientPaint(0, s * 0.07f, new Color(0xFFFDF5),
                0, s * 0.93f, new Color(0xEFE6D2)));
        g.fill(plate);
        g.setStroke(new BasicStroke(s * 0.012f));
        g.setColor(new Color(0x00000022, true));
        g.draw(plate);

        Shape oldClip = g.getClip();
        g.setClip(plate);

        // Three overlapping daubs of colour.
        Color[] daubs = {new Color(0xED1C24), new Color(0xFFC90E), new Color(0x2F6FB2)};
        float[][] arcs = {{0.18f, 0.62f}, {0.34f, 0.40f}, {0.52f, 0.66f}};
        for (int i = 0; i < daubs.length; i++) {
            g.setColor(daubs[i]);
            g.setStroke(new BasicStroke(s * 0.115f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Path2D.Float p = new Path2D.Float();
            p.moveTo(s * arcs[i][0], s * arcs[i][1]);
            p.curveTo(s * (arcs[i][0] + 0.10f), s * (arcs[i][1] - 0.24f),
                    s * (arcs[i][0] + 0.18f), s * (arcs[i][1] + 0.16f),
                    s * (arcs[i][0] + 0.28f), s * (arcs[i][1] - 0.12f));
            g.draw(p);
        }

        // Brush laid across the corner.
        AffineTransform saved = g.getTransform();
        g.rotate(Math.toRadians(38), s * 0.66f, s * 0.70f);
        g.setColor(new Color(0x6B4B2A));
        g.fill(new RoundRectangle2D.Float(s * 0.62f, s * 0.40f, s * 0.085f, s * 0.34f,
                s * 0.04f, s * 0.04f));
        g.setColor(new Color(0xC8CDD4));
        g.fill(new RoundRectangle2D.Float(s * 0.615f, s * 0.72f, s * 0.095f, s * 0.085f,
                s * 0.02f, s * 0.02f));
        g.setColor(new Color(0x1E1E24));
        Path2D.Float tip = new Path2D.Float();
        tip.moveTo(s * 0.615f, s * 0.80f);
        tip.lineTo(s * 0.71f, s * 0.80f);
        tip.lineTo(s * 0.685f, s * 0.90f);
        tip.lineTo(s * 0.64f, s * 0.90f);
        tip.closePath();
        g.fill(tip);
        g.setTransform(saved);

        g.setClip(oldClip);
        g.dispose();
        return img;
    }

    // ------------------------------------------------------------------ ico

    /**
     * Windows icon file: small sizes as 32-bit DIBs (the widely understood form) and the
     * 256px entry as PNG, which is how Vista and later keep the file small.
     */
    private static void writeIco(BufferedImage master, File out) throws IOException {
        List<byte[]> payloads = new ArrayList<>();
        for (int size : ICO_SIZES) {
            BufferedImage scaled = scale(master, size);
            payloads.add(size >= 256 ? png(scaled) : dib(scaled));
        }
        try (OutputStream file = Files.newOutputStream(out.toPath())) {
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            writeShort(head, 0);                    // reserved
            writeShort(head, 1);                    // 1 = icon
            writeShort(head, ICO_SIZES.length);
            int offset = 6 + ICO_SIZES.length * 16;
            for (int i = 0; i < ICO_SIZES.length; i++) {
                int size = ICO_SIZES[i];
                head.write(size >= 256 ? 0 : size);  // 0 means 256
                head.write(size >= 256 ? 0 : size);
                head.write(0);                       // palette size: none
                head.write(0);                       // reserved
                writeShort(head, 1);                 // colour planes
                writeShort(head, 32);                // bits per pixel
                writeInt(head, payloads.get(i).length);
                writeInt(head, offset);
                offset += payloads.get(i).length;
            }
            file.write(head.toByteArray());
            for (byte[] payload : payloads) file.write(payload);
        }
    }

    private static BufferedImage scale(BufferedImage master, int size) {
        BufferedImage small = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = small.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(master, 0, 0, size, size, null);
        g.dispose();
        return small;
    }

    private static byte[] png(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    /** BITMAPINFOHEADER, then bottom-up BGRA pixels, then the 1bpp AND mask. */
    private static byte[] dib(BufferedImage image) throws IOException {
        int w = image.getWidth();
        int h = image.getHeight();
        int maskStride = ((w + 31) / 32) * 4;       // mask rows pad to 4 bytes
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        writeInt(out, 40);                          // header size
        writeInt(out, w);
        writeInt(out, h * 2);                       // colour data plus mask
        writeShort(out, 1);                         // planes
        writeShort(out, 32);                        // bits per pixel
        writeInt(out, 0);                           // BI_RGB, uncompressed
        writeInt(out, w * h * 4 + maskStride * h);  // image size
        writeInt(out, 0);                           // pixels per metre, x
        writeInt(out, 0);                           // pixels per metre, y
        writeInt(out, 0);                           // palette colours used
        writeInt(out, 0);                           // important colours

        for (int y = h - 1; y >= 0; y--) {
            for (int x = 0; x < w; x++) {
                int argb = image.getRGB(x, y);
                out.write(argb & 0xFF);             // blue
                out.write((argb >> 8) & 0xFF);      // green
                out.write((argb >> 16) & 0xFF);     // red
                out.write((argb >> 24) & 0xFF);     // alpha
            }
        }
        // The alpha channel does the work, so the mask is only a fallback for old callers.
        for (int y = h - 1; y >= 0; y--) {
            byte[] row = new byte[maskStride];
            for (int x = 0; x < w; x++) {
                if (((image.getRGB(x, y) >>> 24) & 0xFF) < 128) {
                    row[x / 8] |= (byte) (0x80 >> (x % 8));
                }
            }
            out.write(row);
        }
        return out.toByteArray();
    }

    private static void writeShort(OutputStream out, int value) throws IOException {
        out.write(value & 0xFF);
        out.write((value >> 8) & 0xFF);
    }

    private static void writeInt(OutputStream out, int value) throws IOException {
        out.write(value & 0xFF);
        out.write((value >> 8) & 0xFF);
        out.write((value >> 16) & 0xFF);
        out.write((value >> 24) & 0xFF);
    }
}
