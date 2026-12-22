import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import javax.imageio.ImageIO;

/** PNG를 4장씩 가로로 이어 붙인다: java Sheet.java <폴더> */
public class Sheet {
    public static void main(String[] a) throws Exception {
        File dir = new File(a[0]);
        for (String s : new String[]{"s13", "en"}) {
            File[] f = dir.listFiles((d, n) -> n.endsWith("-" + s + ".png"));
            Arrays.sort(f);
            for (int k = 0; k < f.length; k += 4) {
                BufferedImage[] im = new BufferedImage[Math.min(4, f.length - k)];
                StringBuilder names = new StringBuilder();
                int h = 0;
                for (int i = 0; i < im.length; i++) {
                    im[i] = ImageIO.read(f[k + i]);
                    h = Math.max(h, im[i].getHeight());
                    names.append(' ').append(f[k + i].getName());
                }
                BufferedImage out = new BufferedImage(550 * im.length, h, BufferedImage.TYPE_INT_RGB);
                Graphics g = out.getGraphics();
                for (int i = 0; i < im.length; i++) g.drawImage(im[i], i * 550, 0, null);
                File o = new File(dir, "sheet-" + s + "-" + k / 4 + ".png");
                ImageIO.write(out, "png", o);
                System.out.println(o + " :" + names);
            }
        }
    }
}
