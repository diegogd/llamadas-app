package es.diego.llamadas;

import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;

public class Mp3ExporterTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    private File wav() throws Exception {
        File file = temporary.newFile("input.wav");
        int frames = 48000 * 2;
        try (FileOutputStream stream = new FileOutputStream(file)) {
            stream.write(WavHeader.create(frames * 4));
            byte[] data = new byte[frames * 4];
            for (int i = 0; i < frames; i++) {
                short left = (short)(12000 * Math.sin(i * 2 * Math.PI * 440 / 48000));
                short right = (short)(10000 * Math.sin(i * 2 * Math.PI * 880 / 48000));
                data[4*i] = (byte)left; data[4*i+1] = (byte)(left >> 8);
                data[4*i+2] = (byte)right; data[4*i+3] = (byte)(right >> 8);
            }
            stream.write(data);
        }
        return file;
    }
    @Test public void archiveDeletesWavOnlyAfterValidatingMp3() throws Exception {
        File source = wav();
        File result = new File(temporary.getRoot(), "archive.mp3");
        long bytes = source.length() - 44;
        Mp3Archive.compress(source, result, p -> {}, () -> false);
        assertFalse(source.exists());
        Mp3Archive.validate(result, bytes);
    }
    @Test public void invalidExistingMp3KeepsOriginalWav() throws Exception {
        File source = wav();
        File result = temporary.newFile("invalid.mp3");
        Files.write(result.toPath(), new byte[]{1, 2, 3, 4});
        assertThrows(java.io.IOException.class, () -> Mp3Archive.compress(source, result, p -> {}, () -> false));
        assertTrue(source.exists());
    }
    @Test public void wrongDurationKeepsOriginalWav() throws Exception {
        File source = wav();
        File result = new File(temporary.getRoot(), "short.mp3");
        Mp3Exporter.convert(source, result, p -> {}, () -> false);
        try (java.io.RandomAccessFile file = new java.io.RandomAccessFile(source, "rw")) {
            file.setLength(source.length() * 2 - 44);
        }
        assertThrows(java.io.IOException.class, () -> Mp3Archive.compress(source, result, p -> {}, () -> false));
        assertTrue(source.exists());
    }
    @Test public void compressesWithoutChangingTheOriginal() throws Exception {
        File source = wav(); byte[] original = Files.readAllBytes(source.toPath());
        File result = new File(temporary.getRoot(), "output.mp3");
        AtomicInteger percent = new AtomicInteger();
        Mp3Exporter.convert(source, result, percent::set, () -> false);
        assertEquals(100, percent.get());
        assertTrue(result.length() > 1000);
        assertTrue(result.length() < source.length() / 8);
        assertArrayEquals(original, Files.readAllBytes(source.toPath()));
        byte[] mp3 = Files.readAllBytes(result.toPath());
        assertEquals(255, mp3[0] & 255); assertEquals(224, mp3[1] & 224);
        assertFalse(new File(result.getPath() + ".part").exists());
    }
    @Test public void cancellingRemovesPartialOutputAndKeepsTheWav() throws Exception {
        File source = wav(); long bytes = source.length();
        File result = new File(temporary.getRoot(), "cancelled.mp3");
        AtomicInteger percent = new AtomicInteger();
        assertThrows(InterruptedIOException.class, () -> Mp3Exporter.convert(source, result, percent::set, () -> percent.get() >= 25));
        assertTrue(percent.get() >= 25); assertEquals(bytes, source.length());
        assertFalse(result.exists()); assertFalse(new File(result.getPath() + ".part").exists());
    }
    @Test public void rejectsTruncatedWavWithoutSharingAResult() throws Exception {
        File source = wav();
        try (java.io.RandomAccessFile file = new java.io.RandomAccessFile(source, "rw")) { file.setLength(50); }
        File result = new File(temporary.getRoot(), "invalid.mp3");
        assertThrows(java.io.IOException.class, () -> Mp3Exporter.convert(source, result, p -> {}, () -> false));
        assertFalse(result.exists()); assertFalse(new File(result.getPath() + ".part").exists());
    }
}
