package com.cmein.qrcode;

import java.io.UnsupportedEncodingException;

/**
 * A QR Code encoder, written from the ISO/IEC 18004 model: data encoding in
 * numeric, alphanumeric or byte mode, Reed Solomon error correction over
 * GF(256), the module matrix with its finder, alignment and timing patterns,
 * format and version information, and the eight data masks scored by penalty.
 *
 * <p>Pure Java with no Android types, so the same class runs under a plain JVM
 * and its output can be decoded by a real scanner in the self test.
 *
 * <p>Usage: {@code QrCode.encode("hello", QrCode.Ecc.MEDIUM).modules}, a square
 * grid where true means a dark module. The quiet zone is not included; whoever
 * draws the grid must leave at least four light modules on every side.
 */
public final class QrCode {

    /** How much of the code can be lost and still read: about 7, 15, 25, 30 percent. */
    public enum Ecc {
        LOW(1), MEDIUM(0), QUARTILE(3), HIGH(2);

        /** The two bits this level contributes to the format information. */
        final int formatBits;

        Ecc(int formatBits) {
            this.formatBits = formatBits;
        }
    }

    /** How the text was packed into bits. Chosen automatically, smallest first. */
    public enum Mode {
        NUMERIC(1, 10, 12, 14),
        ALPHANUMERIC(2, 9, 11, 13),
        BYTE(4, 8, 16, 16);

        final int indicator;
        private final int ccBitsSmall, ccBitsMedium, ccBitsLarge;

        Mode(int indicator, int small, int medium, int large) {
            this.indicator = indicator;
            this.ccBitsSmall = small;
            this.ccBitsMedium = medium;
            this.ccBitsLarge = large;
        }

        /** Width of the character count field, which grows with the version. */
        int charCountBits(int version) {
            if (version <= 9) {
                return ccBitsSmall;
            }
            return version <= 26 ? ccBitsMedium : ccBitsLarge;
        }
    }

    public static final int MIN_VERSION = 1, MAX_VERSION = 40;

    /** The characters alphanumeric mode can pack two to eleven bits. */
    private static final String ALPHANUMERIC = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:";

    /** Error correction codewords per block, indexed by [ecc ordinal][version]. */
    private static final byte[][] ECC_CODEWORDS_PER_BLOCK = {
            // version:  0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15  16  17  18  19  20  21  22  23  24  25  26  27  28  29  30  31  32  33  34  35  36  37  38  39  40
            /* LOW   */ {-1,  7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30},
            /* MEDIUM*/ {-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28},
            /* QUART */ {-1, 13, 22, 18, 26, 18, 24, 18, 22, 20, 24, 28, 26, 24, 20, 30, 24, 28, 28, 26, 30, 28, 30, 30, 30, 30, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30},
            /* HIGH  */ {-1, 17, 28, 22, 16, 22, 28, 26, 26, 24, 28, 24, 28, 22, 24, 24, 30, 28, 28, 26, 28, 30, 24, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30},
    };

    /** Number of error correction blocks, indexed by [ecc ordinal][version]. */
    private static final byte[][] NUM_ECC_BLOCKS = {
            // version:  0   1   2   3   4   5   6   7   8   9  10  11  12  13  14  15  16  17  18  19  20  21  22  23  24  25  26  27  28  29  30  31  32  33  34  35  36  37  38  39  40
            /* LOW   */ {-1,  1,  1,  1,  1,  1,  2,  2,  2,  2,  4,  4,  4,  4,  4,  6,  6,  6,  6,  7,  8,  8,  9,  9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25},
            /* MEDIUM*/ {-1,  1,  1,  1,  2,  2,  4,  4,  4,  5,  5,  5,  8,  9,  9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49},
            /* QUART */ {-1,  1,  1,  2,  2,  4,  4,  6,  6,  8,  8,  8, 10, 12, 16, 12, 17, 16, 18, 21, 20, 23, 23, 25, 27, 29, 34, 34, 35, 38, 40, 43, 45, 48, 51, 53, 56, 59, 62, 65, 68},
            /* HIGH  */ {-1,  1,  1,  2,  4,  4,  4,  5,  6,  8,  8, 11, 11, 16, 16, 18, 16, 19, 21, 25, 25, 25, 34, 30, 32, 35, 37, 40, 42, 45, 48, 51, 54, 57, 60, 63, 66, 70, 74, 77, 81},
    };

    private static final int PENALTY_RUN = 3, PENALTY_BOX = 3, PENALTY_FINDER = 40,
            PENALTY_BALANCE = 10;

    /** 1 to 40. The grid is 17 + 4 * version modules on a side. */
    public final int version;

    /** Width and height of {@link #modules}, in modules. */
    public final int size;

    /** Which error correction level this code was built with. */
    public final Ecc ecc;

    /** Which of the eight masks scored lowest and was applied. */
    public final int mask;

    /** How the text was packed. */
    public final Mode mode;

    /** modules[y][x], true where the module is dark. Do not modify. */
    public final boolean[][] modules;

    /** Marks the modules that carry patterns rather than data, during drawing. */
    private final boolean[][] isFunction;

    // --- the public entry points ---------------------------------------------

    /**
     * Encodes text at the smallest version that holds it, picking numeric,
     * alphanumeric or byte mode by what the text contains.
     *
     * @throws IllegalArgumentException if the text is too long for version 40 at
     *                                  this error correction level
     */
    public static QrCode encode(String text, Ecc ecc) {
        if (text == null) {
            throw new IllegalArgumentException("no text");
        }
        Mode mode = bestMode(text);
        byte[] bytes = utf8(text);
        int version = smallestVersion(text, bytes, mode, ecc);
        BitBuffer bits = new BitBuffer();
        int count = mode == Mode.BYTE ? bytes.length : text.length();
        bits.append(mode.indicator, 4);
        bits.append(count, mode.charCountBits(version));
        writeData(bits, text, bytes, mode);
        return new QrCode(version, ecc, mode, finishCodewords(bits, version, ecc));
    }

    /** The mode that packs this text most tightly. */
    public static Mode bestMode(String text) {
        boolean numeric = true, alphanumeric = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                numeric = false;
            }
            if (ALPHANUMERIC.indexOf(c) < 0) {
                alphanumeric = false;
            }
        }
        if (numeric && text.length() > 0) {
            return Mode.NUMERIC;
        }
        return alphanumeric ? Mode.ALPHANUMERIC : Mode.BYTE;
    }

    /** Data codewords available at this version and level, after error correction. */
    public static int dataCodewords(int version, Ecc ecc) {
        return rawDataModules(version) / 8
                - ECC_CODEWORDS_PER_BLOCK[ecc.ordinal()][version]
                * NUM_ECC_BLOCKS[ecc.ordinal()][version];
    }

    // --- choosing a version ---------------------------------------------------

    private static int smallestVersion(String text, byte[] bytes, Mode mode, Ecc ecc) {
        int count = mode == Mode.BYTE ? bytes.length : text.length();
        long dataBits = dataBitLength(text, bytes, mode);
        for (int version = MIN_VERSION; version <= MAX_VERSION; version++) {
            long needed = 4 + mode.charCountBits(version) + dataBits;
            if (count < (1 << mode.charCountBits(version))
                    && needed <= dataCodewords(version, ecc) * 8L) {
                return version;
            }
        }
        throw new IllegalArgumentException("too long for a QR code at this error correction level");
    }

    private static long dataBitLength(String text, byte[] bytes, Mode mode) {
        switch (mode) {
            case NUMERIC: {
                int whole = text.length() / 3, rest = text.length() % 3;
                return whole * 10L + (rest == 0 ? 0 : rest == 1 ? 4 : 7);
            }
            case ALPHANUMERIC: {
                int pairs = text.length() / 2, rest = text.length() % 2;
                return pairs * 11L + rest * 6L;
            }
            default:
                return bytes.length * 8L;
        }
    }

    // --- data to bits ---------------------------------------------------------

    private static void writeData(BitBuffer bits, String text, byte[] bytes, Mode mode) {
        switch (mode) {
            case NUMERIC:
                for (int i = 0; i < text.length(); ) {
                    int run = Math.min(3, text.length() - i);
                    bits.append(Integer.parseInt(text.substring(i, i + run)), run * 3 + 1);
                    i += run;
                }
                return;
            case ALPHANUMERIC:
                for (int i = 0; i < text.length(); ) {
                    int first = ALPHANUMERIC.indexOf(text.charAt(i));
                    if (i + 1 < text.length()) {
                        int second = ALPHANUMERIC.indexOf(text.charAt(i + 1));
                        bits.append(first * 45 + second, 11);
                        i += 2;
                    } else {
                        bits.append(first, 6);
                        i++;
                    }
                }
                return;
            default:
                for (byte b : bytes) {
                    bits.append(b & 0xFF, 8);
                }
        }
    }

    /** Terminator, byte alignment, the two pad bytes, then error correction. */
    private static byte[] finishCodewords(BitBuffer bits, int version, Ecc ecc) {
        int capacityBits = dataCodewords(version, ecc) * 8;
        bits.append(0, Math.min(4, capacityBits - bits.length()));
        bits.append(0, (8 - bits.length() % 8) % 8);
        for (int pad = 0xEC; bits.length() < capacityBits; pad ^= 0xEC ^ 0x11) {
            bits.append(pad, 8);
        }
        return addEccAndInterleave(bits.toBytes(), version, ecc);
    }

    // --- Reed Solomon ---------------------------------------------------------

    /**
     * Splits the data into the blocks this version calls for, appends each
     * block's Reed Solomon remainder, then interleaves the blocks the way the
     * standard lays them out in the matrix.
     */
    private static byte[] addEccAndInterleave(byte[] data, int version, Ecc ecc) {
        int blocks = NUM_ECC_BLOCKS[ecc.ordinal()][version];
        int eccLen = ECC_CODEWORDS_PER_BLOCK[ecc.ordinal()][version];
        int rawCodewords = rawDataModules(version) / 8;
        int shortBlocks = blocks - rawCodewords % blocks;
        int shortLen = rawCodewords / blocks - eccLen;

        byte[] generator = rsGenerator(eccLen);
        byte[][] built = new byte[blocks][];
        for (int i = 0, at = 0; i < blocks; i++) {
            int dataLen = shortLen + (i < shortBlocks ? 0 : 1);
            byte[] block = new byte[dataLen + eccLen];
            System.arraycopy(data, at, block, 0, dataLen);
            at += dataLen;
            byte[] remainder = rsRemainder(block, dataLen, generator);
            System.arraycopy(remainder, 0, block, dataLen, eccLen);
            built[i] = block;
        }

        byte[] out = new byte[rawCodewords];
        int at = 0;
        // Data codewords first, one from each block in turn. The longer blocks
        // have one extra data codeword, which comes after the short ones are done.
        for (int i = 0; i <= shortLen; i++) {
            for (int b = 0; b < blocks; b++) {
                if (i < shortLen || b >= shortBlocks) {
                    out[at++] = built[b][i];
                }
            }
        }
        for (int i = 0; i < eccLen; i++) {
            for (int b = 0; b < blocks; b++) {
                out[at++] = built[b][built[b].length - eccLen + i];
            }
        }
        return out;
    }

    /** The divisor polynomial for a remainder of this degree, as coefficients. */
    private static byte[] rsGenerator(int degree) {
        byte[] result = new byte[degree];
        result[degree - 1] = 1;
        // Multiply out (x - a^0)(x - a^1) ... (x - a^(degree-1)) over GF(256).
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < degree; j++) {
                result[j] = (byte) gfMultiply(result[j] & 0xFF, root);
                if (j + 1 < degree) {
                    result[j] ^= result[j + 1];
                }
            }
            root = gfMultiply(root, 0x02);
        }
        return result;
    }

    private static byte[] rsRemainder(byte[] block, int dataLen, byte[] generator) {
        byte[] result = new byte[generator.length];
        for (int i = 0; i < dataLen; i++) {
            int factor = (block[i] ^ result[0]) & 0xFF;
            System.arraycopy(result, 1, result, 0, result.length - 1);
            result[result.length - 1] = 0;
            for (int j = 0; j < result.length; j++) {
                result[j] ^= (byte) gfMultiply(generator[j] & 0xFF, factor);
            }
        }
        return result;
    }

    /** Product in GF(256) modulo the QR Code primitive polynomial x^8+x^4+x^3+x^2+1. */
    private static int gfMultiply(int x, int y) {
        int product = 0;
        for (int i = 7; i >= 0; i--) {
            product = (product << 1) ^ ((product >>> 7) * 0x11D);
            product ^= ((y >>> i) & 1) * x;
        }
        return product & 0xFF;
    }

    // --- the matrix -----------------------------------------------------------

    private QrCode(int version, Ecc ecc, Mode mode, byte[] codewords) {
        this.version = version;
        this.ecc = ecc;
        this.mode = mode;
        this.size = version * 4 + 17;
        this.modules = new boolean[size][size];
        this.isFunction = new boolean[size][size];

        drawFunctionPatterns();
        drawCodewords(codewords);
        this.mask = applyBestMask();
    }

    private void drawFunctionPatterns() {
        for (int i = 0; i < size; i++) {
            setFunction(6, i, i % 2 == 0);
            setFunction(i, 6, i % 2 == 0);
        }
        drawFinder(3, 3);
        drawFinder(size - 4, 3);
        drawFinder(3, size - 4);

        int[] aligns = alignmentPositions(version);
        for (int i = 0; i < aligns.length; i++) {
            for (int j = 0; j < aligns.length; j++) {
                boolean corner = (i == 0 && j == 0)
                        || (i == 0 && j == aligns.length - 1)
                        || (i == aligns.length - 1 && j == 0);
                if (!corner) {
                    drawAlignment(aligns[i], aligns[j]);
                }
            }
        }
        // Reserve the format and version areas. The real bits go in later, once
        // the mask is known.
        drawFormatBits(0);
        drawVersionBits();
    }

    private void drawFinder(int cx, int cy) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int ring = Math.max(Math.abs(dx), Math.abs(dy));
                int x = cx + dx, y = cy + dy;
                if (x >= 0 && x < size && y >= 0 && y < size) {
                    setFunction(x, y, ring != 2 && ring != 4);
                }
            }
        }
    }

    private void drawAlignment(int cx, int cy) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                setFunction(cx + dx, cy + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
            }
        }
    }

    /** Where the alignment patterns sit, evenly spread between the finders. */
    static int[] alignmentPositions(int version) {
        if (version == 1) {
            return new int[0];
        }
        int count = version / 7 + 2;
        int step = version == 32 ? 26
                : (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2;
        int[] result = new int[count];
        result[0] = 6;
        for (int i = result.length - 1, pos = version * 4 + 10; i >= 1; i--, pos -= step) {
            result[i] = pos;
        }
        return result;
    }

    /**
     * The 15 bit format information: error correction level and mask, protected
     * by a BCH(15,5) code and masked with 0x5412 so it is never all zero. It is
     * written twice, around the top left finder and split across the other two.
     */
    private void drawFormatBits(int mask) {
        int data = ecc.formatBits << 3 | mask;
        int rem = data;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        }
        int bits = (data << 10 | rem) ^ 0x5412;

        for (int i = 0; i <= 5; i++) {
            setFunction(8, i, bit(bits, i));
        }
        setFunction(8, 7, bit(bits, 6));
        setFunction(8, 8, bit(bits, 7));
        setFunction(7, 8, bit(bits, 8));
        for (int i = 9; i < 15; i++) {
            setFunction(14 - i, 8, bit(bits, i));
        }

        for (int i = 0; i < 8; i++) {
            setFunction(size - 1 - i, 8, bit(bits, i));
        }
        for (int i = 8; i < 15; i++) {
            setFunction(8, size - 15 + i, bit(bits, i));
        }
        setFunction(8, size - 8, true);  // the always dark module
    }

    /** From version 7 up, the version number is written twice as a BCH(18,6) code. */
    private void drawVersionBits() {
        if (version < 7) {
            return;
        }
        int rem = version;
        for (int i = 0; i < 12; i++) {
            rem = (rem << 1) ^ ((rem >>> 11) * 0x1F25);
        }
        int bits = version << 12 | rem;
        for (int i = 0; i < 18; i++) {
            boolean dark = bit(bits, i);
            int a = size - 11 + i % 3, b = i / 3;
            setFunction(a, b, dark);
            setFunction(b, a, dark);
        }
    }

    /** Lays the codewords out in the zigzag the standard prescribes. */
    private void drawCodewords(byte[] data) {
        int i = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) {
                right = 5;  // column 6 is the vertical timing pattern
            }
            for (int step = 0; step < size; step++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - step : step;
                    if (!isFunction[y][x] && i < data.length * 8) {
                        modules[y][x] = bit(data[i >>> 3] & 0xFF, 7 - (i & 7));
                        i++;
                    }
                }
            }
        }
    }

    /** Tries all eight masks, keeps the one with the lowest penalty. */
    private int applyBestMask() {
        int best = 0;
        long bestPenalty = Long.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            applyMask(mask);
            drawFormatBits(mask);
            long penalty = penalty();
            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                best = mask;
            }
            applyMask(mask);  // XOR again to undo
        }
        applyMask(best);
        drawFormatBits(best);
        return best;
    }

    /** XORs the mask over the data modules. Applying it twice undoes it. */
    private void applyMask(int mask) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (isFunction[y][x]) {
                    continue;
                }
                boolean invert;
                switch (mask) {
                    case 0: invert = (x + y) % 2 == 0; break;
                    case 1: invert = y % 2 == 0; break;
                    case 2: invert = x % 3 == 0; break;
                    case 3: invert = (x + y) % 3 == 0; break;
                    case 4: invert = (x / 3 + y / 2) % 2 == 0; break;
                    case 5: invert = x * y % 2 + x * y % 3 == 0; break;
                    case 6: invert = (x * y % 2 + x * y % 3) % 2 == 0; break;
                    case 7: invert = ((x + y) % 2 + x * y % 3) % 2 == 0; break;
                    default: throw new IllegalArgumentException("mask " + mask);
                }
                modules[y][x] ^= invert;
            }
        }
    }

    // --- penalty scoring ------------------------------------------------------

    /** The four penalty rules, summed. Lower is easier for a scanner to read. */
    private long penalty() {
        long score = 0;
        int dark = 0;

        for (int y = 0; y < size; y++) {
            score += runPenalty(y, true);
        }
        for (int x = 0; x < size; x++) {
            score += runPenalty(x, false);
        }
        for (int y = 0; y < size - 1; y++) {
            for (int x = 0; x < size - 1; x++) {
                boolean c = modules[y][x];
                if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) {
                    score += PENALTY_BOX;
                }
            }
        }
        for (boolean[] row : modules) {
            for (boolean module : row) {
                if (module) {
                    dark++;
                }
            }
        }
        // Rule four: ten points for every 5 percent the dark share strays from half.
        int total = size * size;
        int steps = (Math.abs(dark * 20 - total * 10) + total - 1) / total;
        return score + (long) steps * PENALTY_BALANCE;
    }

    /**
     * Rules one and three along a single row or column: long same coloured runs,
     * and the 1:1:3:1:1 finder shape with four light modules beside it, which a
     * scanner can mistake for a real finder.
     */
    private long runPenalty(int index, boolean horizontal) {
        long score = 0;
        boolean runDark = false;
        int runLength = 0;
        int[] history = new int[7];

        for (int i = 0; i < size; i++) {
            boolean dark = horizontal ? modules[index][i] : modules[i][index];
            if (dark == runDark) {
                runLength++;
                if (runLength == 5) {
                    score += PENALTY_RUN;
                } else if (runLength > 5) {
                    score++;
                }
            } else {
                addRun(history, runLength);
                if (!runDark) {
                    score += finderCount(history) * (long) PENALTY_FINDER;
                }
                runDark = dark;
                runLength = 1;
            }
        }

        // Close the line off. Beyond either edge lies the quiet zone, which
        // counts as light, so a finder shape touching the edge still scores.
        if (runDark) {
            addRun(history, runLength);
            runLength = 0;
        }
        addRun(history, runLength + size);
        return score + finderCount(history) * (long) PENALTY_FINDER;
    }

    /** Pushes one run onto the history, the first one widened by the quiet zone. */
    private void addRun(int[] history, int runLength) {
        if (history[0] == 0) {
            runLength += size;
        }
        System.arraycopy(history, 0, history, 1, history.length - 1);
        history[0] = runLength;
    }

    /**
     * Counts the finder lookalikes ending at this point: a dark run three times
     * the unit, fenced by single units, with four or more light modules on one
     * side or the other.
     */
    private static int finderCount(int[] history) {
        int unit = history[1];
        boolean core = unit > 0 && history[2] == unit && history[3] == unit * 3
                && history[4] == unit && history[5] == unit;
        if (!core) {
            return 0;
        }
        int count = 0;
        if (history[0] >= unit * 4 && history[6] >= unit) {
            count++;
        }
        if (history[6] >= unit * 4 && history[0] >= unit) {
            count++;
        }
        return count;
    }

    // --- small helpers --------------------------------------------------------

    private void setFunction(int x, int y, boolean dark) {
        modules[y][x] = dark;
        isFunction[y][x] = true;
    }

    private static boolean bit(int value, int index) {
        return ((value >>> index) & 1) != 0;
    }

    /** Data modules before error correction is taken out, for this version. */
    private static int rawDataModules(int version) {
        int result = (16 * version + 128) * version + 64;
        if (version >= 2) {
            int aligns = version / 7 + 2;
            result -= (25 * aligns - 10) * aligns - 55;
            if (version >= 7) {
                result -= 36;
            }
        }
        return result;
    }

    private static byte[] utf8(String text) {
        try {
            return text.getBytes("UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException("UTF-8 is always available", e);
        }
    }

    /** A growable run of bits, written most significant first. */
    private static final class BitBuffer {
        private byte[] bytes = new byte[64];
        private int bitLength;

        void append(int value, int width) {
            for (int i = width - 1; i >= 0; i--) {
                if (bitLength == bytes.length * 8) {
                    byte[] bigger = new byte[bytes.length * 2];
                    System.arraycopy(bytes, 0, bigger, 0, bytes.length);
                    bytes = bigger;
                }
                if (((value >>> i) & 1) != 0) {
                    bytes[bitLength >>> 3] |= (byte) (1 << (7 - (bitLength & 7)));
                }
                bitLength++;
            }
        }

        int length() {
            return bitLength;
        }

        byte[] toBytes() {
            byte[] out = new byte[(bitLength + 7) / 8];
            System.arraycopy(bytes, 0, out, 0, out.length);
            return out;
        }
    }
}
