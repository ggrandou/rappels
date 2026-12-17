// Writes Datamatrix test images for a few drug boxes, with the text printed on French boxes:
// (01) GTIN-14 = 0 + CIP13, (17) expiry, (10) batch, GS, (21) serial. The codes carry public CIP13 numbers and
// made-up batch and serial numbers: they are for testing the scanner only.
// Limit: ZXing cannot write the FNC1 that starts a real GS1 Datamatrix, so these are plain Datamatrix (]d1)
// with the same text. The app reads the text, not that prefix; another scanner may not see a GS1 code.
//
//   java -cp <zxing core jar> scripts/MakeTestDatamatrix.java <output folder>
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.datamatrix.DataMatrixWriter;
import com.google.zxing.datamatrix.encoder.SymbolShapeHint;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

public class MakeTestDatamatrix {
    static final char GS = (char) 29; // separates a variable-length field from the next one, FNC1 once printed
    static final String[][] BOXES = {
        {"multicrom", "3400934053290", "MULTICROM 2 %, collyre"},
        {"econazole-creme", "3400933863593", "ECONAZOLE TEVA 1 %, crème"},
        {"pevaryl-poudre", "3400933576943", "PEVARYL 1 %, flacon"},
        {"doliprane-1000", "3400935955838", "DOLIPRANE 1000 mg, 8 comprimés"},
        {"pantoprazole-40", "3400939389653", "PANTOPRAZOLE ALMUS 40 mg, 14 comprimés"},
        {"ventoline-100", "3400934438738", "VENTOLINE 100, inhalation"},
    };

    public static void main(String[] args) throws Exception {
        File out = new File(args[0]);
        out.mkdirs();
        int n = 0;
        for (String[] b : BOXES) {
            String serial = String.format("%012d", 100000000000L + 7919L * (++n));
            String text = "01" + "0" + b[1] + "17301231" + "10TEST" + n + GS + "21" + serial;
            Map<EncodeHintType, Object> hints = new HashMap<>();
            hints.put(EncodeHintType.DATA_MATRIX_SHAPE, SymbolShapeHint.FORCE_SQUARE);
            BitMatrix m = new DataMatrixWriter().encode(text, BarcodeFormat.DATA_MATRIX, 0, 0, hints);
            // The writer gives the bare symbol: add the quiet zone (4 modules of white) around it
            int quiet = 4, side = m.getWidth() + 2 * quiet;
            int scale = Math.max(1, 640 / side);
            BufferedImage img = new BufferedImage(side * scale, side * scale, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < img.getHeight(); y++)
                for (int x = 0; x < img.getWidth(); x++) {
                    int mx = x / scale - quiet, my = y / scale - quiet;
                    boolean dark = mx >= 0 && my >= 0 && mx < m.getWidth() && my < m.getHeight() && m.get(mx, my);
                    img.setRGB(x, y, dark ? 0x000000 : 0xFFFFFF);
                }
            File f = new File(out, b[0] + ".png");
            ImageIO.write(img, "png", f);
            // Read it back: the file must decode to the same GS1 text, FNC1 read as the GS character
            var src = new BufferedImageLuminance(img);
            var result = new com.google.zxing.datamatrix.DataMatrixReader()
                .decode(new BinaryBitmap(new GlobalHistogramBinarizer(src)));
            if (!result.getText().equals(text))
                throw new IllegalStateException(b[0] + ": read back " + result.getText().replace(GS, '|'));
            System.out.println(f.getName() + "  " + b[1] + "  " + b[2] + "  " + result.getText().replace(GS, '|'));
        }
    }

    static class BufferedImageLuminance extends LuminanceSource {
        final BufferedImage img;
        BufferedImageLuminance(BufferedImage img) { super(img.getWidth(), img.getHeight()); this.img = img; }
        public byte[] getRow(int y, byte[] row) {
            if (row == null || row.length < getWidth()) row = new byte[getWidth()];
            for (int x = 0; x < getWidth(); x++) row[x] = (byte) (img.getRGB(x, y) & 0xFF);
            return row;
        }
        public byte[] getMatrix() {
            byte[] all = new byte[getWidth() * getHeight()];
            for (int y = 0; y < getHeight(); y++)
                for (int x = 0; x < getWidth(); x++) all[y * getWidth() + x] = (byte) (img.getRGB(x, y) & 0xFF);
            return all;
        }
        public boolean isCropSupported() { return false; }
    }
}
