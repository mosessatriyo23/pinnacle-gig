package com.rplbo.ukdw.todolistfix.util;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;

/**
 * Mengubah foto pilihan pengguna menjadi PNG persegi kecil. Karena digambar ulang, keterangan di file aslinya
 * (misalnya lokasi pengambilan foto) tidak ikut tersimpan.
 */
public final class ProfilePhoto {

    static final int SIZE = 256;
    private static final long MAX_BYTES = 25L * 1024 * 1024;

    private ProfilePhoto() {}

    /** Foto tidak bisa dipakai; pesannya untuk pengguna. */
    public static final class Unusable extends Exception {
        private Unusable(String message, Throwable cause) { super(message, cause); }
    }

    /** Bagian tengah foto, dalam bentuk persegi. */
    public static byte[] read(Path file) throws IOException, Unusable {
        if (Files.size(file) > MAX_BYTES) throw new Unusable("Ukuran fotonya lebih dari 25 MB. Pilih foto yang lebih kecil.", null);
        byte[] data = Files.readAllBytes(file);
        BufferedImage photo;
        try {
            photo = decode(data);
        } catch (IOException | RuntimeException e) { // pembaca gambar bawaan Java melempar keduanya untuk file yang rusak
            throw new Unusable("File ini tidak bisa dibaca sebagai foto. Pilih foto JPG atau PNG lain.", e);
        }
        BufferedImage square = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = square.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.transform(upright(orientation(data)));
        g.drawImage(photo, 0, 0, SIZE, SIZE, null);
        g.dispose();
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(square, "png", png);
        return png.toByteArray();
    }

    /** Persegi di tengah foto, dibaca seperlunya supaya foto kamera yang besar tidak memenuhi memori. */
    private static BufferedImage decode(byte[] data) throws IOException {
        try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IOException("Format gambar tidak dikenal");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0), side = Math.min(width, height);
                int step = Math.max(1, side / (2 * SIZE));
                ImageReadParam part = reader.getDefaultReadParam();
                part.setSourceRegion(new Rectangle((width - side) / 2, (height - side) / 2, side, side));
                part.setSourceSubsampling(step, step, 0, 0);
                BufferedImage image = reader.read(0, part);
                // Diperkecil bertahap: sekali jalan dari ukuran yang jauh lebih besar membuat tepinya bergerigi.
                while (image.getWidth() > 2 * SIZE) image = half(image);
                return image;
            } finally {
                reader.dispose();
            }
        }
    }

    private static BufferedImage half(BufferedImage image) {
        int size = image.getWidth() / 2;
        BufferedImage smaller = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smaller.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(image, 0, 0, size, size, null);
        g.dispose();
        return smaller;
    }

    /** Kamera HP menyimpan foto apa adanya dan menulis arahnya di EXIF. Hasilnya 1 (tegak) sampai 8. */
    static int orientation(byte[] jpeg) {
        try {
            ByteBuffer file = ByteBuffer.wrap(jpeg);
            if (file.getShort(0) != (short) 0xFFD8) return 1;
            for (int at = 2; (file.get(at) & 0xFF) == 0xFF && file.get(at + 1) != (byte) 0xDA; at += 2 + (file.getShort(at + 2) & 0xFFFF)) {
                if (file.get(at + 1) != (byte) 0xE1 || !new String(jpeg, at + 4, 6, StandardCharsets.ISO_8859_1).equals("Exif\0\0")) continue;
                ByteBuffer tiff = file.slice(at + 10, jpeg.length - at - 10);
                if (tiff.getShort(0) == 0x4949) tiff.order(ByteOrder.LITTLE_ENDIAN);
                int directory = tiff.getInt(4), entries = tiff.getShort(directory) & 0xFFFF;
                for (int entry = directory + 2; entries > 0; entry += 12, entries--) {
                    if (tiff.getShort(entry) == 0x0112) return tiff.getShort(entry + 8);
                }
                return 1;
            }
        } catch (IndexOutOfBoundsException e) {
            // Keterangannya terpotong atau tidak ada: pakai fotonya apa adanya.
        }
        return 1;
    }

    /** Putaran atau pencerminan yang menegakkan foto persegi; angkanya dari spesifikasi EXIF. */
    private static AffineTransform upright(int orientation) {
        int s = SIZE;
        return switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, s, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, s, s);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, s);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, s, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, s, s);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, s);
            default -> new AffineTransform();
        };
    }
}
