package es.diego.llamadas;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Validate every encoded frame and its duration before removing the source. */
public final class Mp3Archive {
    static void validate(File mp3, long pcmBytes) throws IOException {
        long frames = 0;
        try (RandomAccessFile input = new RandomAccessFile(mp3, "r")) {
            while (input.getFilePointer() < input.length()) {
                int header = input.readInt();
                // MPEG-1 Layer III, 96 kb/s, 48 kHz, stereo.
                if ((header & 0xfffe0000) != 0xfffa0000 || ((header >>> 12) & 15) != 7
                    || ((header >>> 10) & 3) != 1 || ((header >>> 6) & 3) == 3)
                    throw new IOException("MP3 no válido; se conserva el WAV");
                long end = input.getFilePointer() + 288 + ((header >>> 9) & 1) - 4;
                if (end > input.length()) throw new IOException("MP3 incompleto; se conserva el WAV");
                input.seek(end); frames++;
            }
        }
        if (frames == 0 || Math.abs(frames * 1152L - pcmBytes / 4) > 3456)
            throw new IOException("La duración del MP3 no coincide; se conserva el WAV");
    }
    public static void compress(File wav, File mp3, IntConsumer progress, BooleanSupplier cancelled) throws IOException {
        long bytes = wav.length() - 44;
        if (!mp3.exists()) Mp3Exporter.convert(wav, mp3, progress, cancelled);
        validate(mp3, bytes);
        if (cancelled.getAsBoolean()) throw new java.io.InterruptedIOException("Conversión cancelada");
        if (!wav.delete()) throw new IOException("MP3 verificado, pero no se pudo borrar el WAV");
    }
    private Mp3Archive() {}
}
