package com.rplbo.ukdw.todolistfix.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Foto profil: dipotong persegi, ditegakkan, dan bersih dari keterangan kamera. */
class ProfilePhotoTest {

    private static final int S = ProfilePhoto.SIZE;

    @TempDir
    Path tmp;

    /** Empat warna di bagian tengah yang persegi: merah, hijau, biru, kuning. Sisanya hitam. */
    private static BufferedImage sample(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        int half = Math.min(width, height) / 2, left = width / 2 - half, top = height / 2 - half;
        Color[] colors = {Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW};
        for (int i = 0; i < 4; i++) {
            g.setColor(colors[i]);
            g.fillRect(left + i % 2 * half, top + i / 2 * half, half, half);
        }
        g.dispose();
        return image;
    }

    /** Huruf warna di keempat sudut hasilnya: kiri atas, kanan atas, kiri bawah, kanan bawah. */
    private String corners(byte[] file) throws Exception {
        BufferedImage result = ImageIO.read(new ByteArrayInputStream(ProfilePhoto.read(Files.write(tmp.resolve("foto"), file))));
        assertEquals(S, result.getWidth());
        assertEquals(S, result.getHeight());
        StringBuilder found = new StringBuilder();
        for (int[] at : new int[][]{{4, 4}, {S - 5, 4}, {4, S - 5}, {S - 5, S - 5}}) {
            Color c = new Color(result.getRGB(at[0], at[1]));
            boolean red = c.getRed() > 128, green = c.getGreen() > 128, blue = c.getBlue() > 128;
            found.append(red && green ? 'K' : red ? 'M' : green ? 'H' : blue ? 'B' : '-');
        }
        return found.toString();
    }

    private static byte[] encode(BufferedImage image, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, format, out));
        return out.toByteArray();
    }

    /** Menyisipkan keterangan EXIF seperti yang ditulis kamera HP. */
    private static byte[] withOrientation(byte[] jpeg, int orientation, ByteOrder order) {
        ByteBuffer tiff = ByteBuffer.allocate(26).order(order);
        tiff.putShort((short) (order == ByteOrder.LITTLE_ENDIAN ? 0x4949 : 0x4D4D)).putShort((short) 42).putInt(8);
        tiff.putShort((short) 1).putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0).putInt(0);
        ByteBuffer file = ByteBuffer.allocate(jpeg.length + 36);
        file.put(jpeg, 0, 2).putShort((short) 0xFFE1).putShort((short) 34).put("Exif\0\0".getBytes(StandardCharsets.ISO_8859_1)).put(tiff.array());
        return file.put(jpeg, 2, jpeg.length - 2).array();
    }

    @Test
    void theMiddleOfThePhotoIsUsed() throws Exception {
        for (int[] size : new int[][]{{900, 600}, {600, 900}, {40, 40}, {4000, 3000}}) {
            assertEquals("MHBK", corners(encode(sample(size[0], size[1]), "png")), size[0] + "x" + size[1]);
        }
        for (String format : List.of("jpg", "bmp", "gif")) assertEquals("MHBK", corners(encode(sample(900, 600), format)), format);
    }

    @Test
    void photosFromAPhoneAreTurnedUpright() throws Exception {
        byte[] jpeg = encode(sample(900, 600), "jpg");
        Map<Integer, String> expected = Map.of(1, "MHBK", 2, "HMKB", 3, "KBHM", 4, "BKMH", 5, "MBHK", 6, "BMKH", 7, "KHBM", 8, "HKMB");
        for (var each : expected.entrySet()) {
            for (ByteOrder order : List.of(ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN)) {
                assertEquals(each.getValue(), corners(withOrientation(jpeg, each.getKey(), order)), "arah " + each.getKey() + " " + order);
            }
        }
    }

    @Test
    void damagedCameraNotesAreIgnored() throws Exception {
        byte[] jpeg = withOrientation(encode(sample(900, 600), "jpg"), 6, ByteOrder.BIG_ENDIAN);
        // Arahnya ditulis sampai byte ke-32; sebelum itu keterangannya belum lengkap.
        for (int length = 0; length < 32; length++) assertEquals(1, ProfilePhoto.orientation(Arrays.copyOf(jpeg, length)), "panjang " + length);
        byte[] farAway = jpeg.clone();
        ByteBuffer.wrap(farAway).putInt(16, Integer.MAX_VALUE); // letak daftarnya di luar file
        assertEquals(1, ProfilePhoto.orientation(farAway));
    }

    @Test
    void cameraNotesAreNotStored() throws Exception {
        byte[] jpeg = withOrientation(encode(sample(900, 600), "jpg"), 6, ByteOrder.BIG_ENDIAN);
        assertFalse(new String(ProfilePhoto.read(Files.write(tmp.resolve("foto.jpg"), jpeg)), StandardCharsets.ISO_8859_1).contains("Exif"));
    }

    @Test
    void otherFilesAreRefusedWithAReason() throws Exception {
        byte[] jpeg = encode(sample(900, 600), "jpg");
        for (byte[] file : List.of(new byte[0], "bukan foto".getBytes(StandardCharsets.UTF_8), Arrays.copyOf(jpeg, 300))) {
            ProfilePhoto.Unusable e = assertThrows(ProfilePhoto.Unusable.class, () -> ProfilePhoto.read(Files.write(tmp.resolve("rusak"), file)));
            assertTrue(e.getMessage().startsWith("File ini tidak bisa dibaca sebagai foto."), e.getMessage());
        }
        assertThrows(IOException.class, () -> ProfilePhoto.read(tmp.resolve("tidak-ada.jpg")));
    }
}
