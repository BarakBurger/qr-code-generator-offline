package com.cmein.qrcode;

import android.graphics.Bitmap;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Turns the module grid into a bitmap, and a bitmap into a PNG on disk.
 *
 * <p>Always dark modules on white with a four module quiet zone, in light theme
 * and dark alike. A scanner looks for a light border and for dark on light; an
 * inverted code, or one drawn to the edge of the image, is a code that does not
 * read. The image is built at a whole number of pixels per module so no module
 * is ever a pixel wider than its neighbour.
 */
final class QrImage {

    /** The light border the standard requires, in modules. */
    static final int QUIET_ZONE = 4;

    private static final int DARK = 0xFF000000, LIGHT = 0xFFFFFFFF;

    /**
     * @param scale pixels per module, at least 1
     */
    static Bitmap bitmap(QrCode code, int scale) {
        int span = code.size + QUIET_ZONE * 2;
        int pixels = span * Math.max(1, scale);
        int[] row = new int[pixels];
        Bitmap bitmap = Bitmap.createBitmap(pixels, pixels, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < pixels; y++) {
            int my = y / scale - QUIET_ZONE;
            for (int x = 0; x < pixels; x++) {
                int mx = x / scale - QUIET_ZONE;
                boolean dark = my >= 0 && mx >= 0 && my < code.size && mx < code.size
                        && code.modules[my][mx];
                row[x] = dark ? DARK : LIGHT;
            }
            bitmap.setPixels(row, 0, pixels, 0, y, pixels, 1);
        }
        return bitmap;
    }

    /** The scale that lands closest to the wanted width without going under it. */
    static int scaleFor(QrCode code, int wantedPixels) {
        int span = code.size + QUIET_ZONE * 2;
        return Math.max(1, (wantedPixels + span - 1) / span);
    }

    /** Writes a PNG and returns the file. The caller owns the directory. */
    static File writePng(Bitmap bitmap, File dir, String name) throws IOException {
        File file = new File(dir, name);
        OutputStream out = new FileOutputStream(file);
        try {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw new IOException("could not encode the PNG");
            }
            out.flush();
        } finally {
            out.close();
        }
        return file;
    }

    private QrImage() {
    }
}
