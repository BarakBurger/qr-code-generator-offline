package com.cmein.qrcode;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * Host side only, never compiled into the APK: writes a PNG of every test case
 * plus a manifest, so decode_check.py can feed them to real decoders and
 * compare what comes back with what went in.
 *
 *   javac -d out src/com/cmein/qrcode/QrCode.java tools/QrSelfTest.java
 *   java -cp out com.cmein.qrcode.QrSelfTest /tmp/qrtest
 */
public final class QrSelfTest {

    private static final int SCALE = 8, QUIET = 4;

    public static void main(String[] args) throws IOException {
        File dir = new File(args.length > 0 ? args[0] : "qr-selftest");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("cannot create " + dir);
        }
        List<String[]> manifest = new ArrayList<>();
        checkCapacityTables();

        // Every version at every level, filled to within a few bytes of capacity,
        // which is the only way to exercise all 160 block layout table entries.
        for (QrCode.Ecc ecc : QrCode.Ecc.values()) {
            for (int version = 1; version <= QrCode.MAX_VERSION; version++) {
                int ccBits = version <= 9 ? 8 : 16;
                int bytes = (QrCode.dataCodewords(version, ecc) * 8 - 4 - ccBits) / 8;
                String text = filler(bytes);
                QrCode code = QrCode.encode(text, ecc);
                if (code.version != version) {
                    throw new IllegalStateException("wanted version " + version
                            + " at " + ecc + ", got " + code.version);
                }
                write(dir, manifest, "full-v" + pad(version) + "-" + ecc, text, code);
            }
        }

        // Alphanumeric mode across lengths, including the odd leftover character.
        for (int length : new int[]{1, 2, 3, 7, 25, 47, 100, 300, 1000, 4296}) {
            String text = alphanumeric(length);
            QrCode code = QrCode.encode(text, QrCode.Ecc.LOW);
            expectMode(code, QrCode.Mode.ALPHANUMERIC, text);
            write(dir, manifest, "alnum-" + pad4(length), text, code);
        }

        // Numeric mode, including lengths that leave one and two digits over.
        for (int length : new int[]{1, 2, 4, 5, 17, 100, 1000, 7089}) {
            String text = digits(length);
            QrCode code = QrCode.encode(text, QrCode.Ecc.LOW);
            expectMode(code, QrCode.Mode.NUMERIC, text);
            write(dir, manifest, "numeric-" + pad4(length), text, code);
        }

        // Byte mode across lengths at every level, the last one being the exact
        // most that version 40 will take at that level.
        for (QrCode.Ecc ecc : QrCode.Ecc.values()) {
            for (int length : new int[]{1, 2, 13, 60, 200, 900,
                    QrCode.dataCodewords(40, ecc) - 3}) {
                String text = sentence(length);
                QrCode code = QrCode.encode(text, ecc);
                expectMode(code, QrCode.Mode.BYTE, text);
                write(dir, manifest, "byte-" + pad4(length) + "-" + ecc, text, code);
            }
        }

        // The payloads the app actually produces.
        String[][] real = {
                {"link", "https://cmein.com/headshot"},
                {"link-query", "https://example.com/a/b?q=qr+code&n=2#top"},
                {"text", "Table 14. Ask for the house red."},
                {"text-symbols", "a~b|c^d{e}f[g]h\\i j_k`l"},
                {"wifi", "WIFI:T:WPA;S:Cafe Noir 5G;P:p@ss\\;word;H:false;;"},
                {"wifi-hidden", "WIFI:T:WPA;S:back\\,office;P:Zz1\\\\aa;H:true;;"},
                {"wifi-open", "WIFI:T:nopass;S:Airport Free;;"},
                {"phone", "tel:+972521234567"},
                {"sms", "SMSTO:+14155550123:On my way, five minutes."},
                {"email", "MAILTO:hi@cmein.com?subject=QR%20test&body=It%20scanned."},
                {"mecard", "MECARD:N:Burger,Barak;TEL:+972521234567;"
                        + "EMAIL:barak@example.com;ORG:CMeIn;URL:https://cmein.com;;"},
                {"utf8-hebrew", "שלום עולם"},
                {"utf8-emoji", "coffee ☕ and cake"},
        };
        for (String[] pair : real) {
            for (QrCode.Ecc ecc : QrCode.Ecc.values()) {
                QrCode code = QrCode.encode(pair[1], ecc);
                write(dir, manifest, "payload-" + pair[0] + "-" + ecc, pair[1], code);
            }
        }

        Writer out = new OutputStreamWriter(
                new FileOutputStream(new File(dir, "manifest.tsv")), "UTF-8");
        try {
            for (String[] row : manifest) {
                out.write(row[0] + "\t" + row[1] + "\t" + row[2] + "\t" + row[3]
                        + "\t" + escape(row[4]) + "\n");
            }
        } finally {
            out.close();
        }
        System.out.println("wrote " + manifest.size() + " codes to " + dir);
    }

    /**
     * Guards the two block layout tables against a row that has slipped by one,
     * which is the easy mistake to make and the hard one to spot: capacity has to
     * grow with every version, and shrink as error correction gets stronger.
     * The published byte mode capacities of version 40 pin the far end down.
     */
    private static void checkCapacityTables() {
        for (QrCode.Ecc ecc : QrCode.Ecc.values()) {
            for (int version = 2; version <= QrCode.MAX_VERSION; version++) {
                int here = QrCode.dataCodewords(version, ecc);
                int before = QrCode.dataCodewords(version - 1, ecc);
                if (here <= before) {
                    throw new IllegalStateException("capacity at " + ecc + " does not grow: v"
                            + (version - 1) + " holds " + before + ", v" + version
                            + " holds " + here);
                }
            }
        }
        for (int version = 1; version <= QrCode.MAX_VERSION; version++) {
            int low = QrCode.dataCodewords(version, QrCode.Ecc.LOW);
            int medium = QrCode.dataCodewords(version, QrCode.Ecc.MEDIUM);
            int quartile = QrCode.dataCodewords(version, QrCode.Ecc.QUARTILE);
            int high = QrCode.dataCodewords(version, QrCode.Ecc.HIGH);
            if (!(low >= medium && medium >= quartile && quartile >= high)) {
                throw new IllegalStateException("v" + version + " capacities out of order: "
                        + low + " " + medium + " " + quartile + " " + high);
            }
        }
        int[][] known = {{2956, 2334, 1666, 1276}};  // version 40, L M Q H
        QrCode.Ecc[] order = {QrCode.Ecc.LOW, QrCode.Ecc.MEDIUM,
                QrCode.Ecc.QUARTILE, QrCode.Ecc.HIGH};
        for (int i = 0; i < order.length; i++) {
            int got = QrCode.dataCodewords(40, order[i]);
            if (got != known[0][i]) {
                throw new IllegalStateException("v40 " + order[i] + " should hold "
                        + known[0][i] + " data codewords, holds " + got);
            }
        }
    }

    // --- writing --------------------------------------------------------------

    private static void write(File dir, List<String[]> manifest, String name,
                              String text, QrCode code) throws IOException {
        File png = new File(dir, name + ".png");
        ImageIO.write(render(code), "png", png);
        manifest.add(new String[]{png.getName(), String.valueOf(code.version),
                code.ecc.name(), code.mode.name(), text});
    }

    /** Black on white with a four module quiet zone, the way a scanner expects. */
    private static BufferedImage render(QrCode code) {
        int span = (code.size + QUIET * 2) * SCALE;
        BufferedImage image = new BufferedImage(span, span, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < span; y++) {
            for (int x = 0; x < span; x++) {
                int mx = x / SCALE - QUIET, my = y / SCALE - QUIET;
                boolean dark = mx >= 0 && my >= 0 && mx < code.size && my < code.size
                        && code.modules[my][mx];
                image.setRGB(x, y, dark ? 0x000000 : 0xFFFFFF);
            }
        }
        return image;
    }

    // --- test material --------------------------------------------------------

    /** Mixed printable ASCII, so byte mode is forced and every bit pattern turns up. */
    private static String filler(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append((char) (33 + (i * 7 + i / 94) % 94));
        }
        return sb.toString();
    }

    private static String alphanumeric(int length) {
        String pool = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:";
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(pool.charAt((i * 13 + 10) % pool.length()));
        }
        return sb.toString();
    }

    private static String digits(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append((char) ('0' + (i * 3 + 1) % 10));
        }
        return sb.toString();
    }

    private static String sentence(int length) {
        String base = "the quick brown fox jumps over 13 lazy dogs; it costs $4.50. ";
        StringBuilder sb = new StringBuilder(length);
        while (sb.length() < length) {
            sb.append(base);
        }
        return sb.substring(0, length);
    }

    private static void expectMode(QrCode code, QrCode.Mode wanted, String text) {
        if (code.mode != wanted) {
            throw new IllegalStateException("wanted " + wanted + " for " + text.length()
                    + " characters, got " + code.mode);
        }
    }

    private static String pad(int n) {
        return (n < 10 ? "0" : "") + n;
    }

    private static String pad4(int n) {
        return String.format("%04d", n);
    }

    /** Keeps the manifest one record per line whatever the payload contains. */
    private static String escape(String text) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                sb.append("\\\\");
            } else if (c == '\n') {
                sb.append("\\n");
            } else if (c == '\r') {
                sb.append("\\r");
            } else if (c == '\t') {
                sb.append("\\t");
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
