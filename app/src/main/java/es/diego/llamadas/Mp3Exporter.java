package es.diego.llamadas;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Streaming conversion: no network, no changes to the source WAV, no partial MP3 shared. */
public final class Mp3Exporter {
    public static void convert(File source, File destination, IntConsumer progress, BooleanSupplier cancelled) throws IOException {
        if (destination.exists()) throw new IOException("El archivo de destino ya existe");
        File parent = destination.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) throw new IOException("No se pudo crear la copia para compartir");
        File partial = new File(parent, destination.getName() + ".part");
        if (!partial.createNewFile()) throw new IOException("Ya hay una conversión en curso");
        boolean complete = false;
        try {
            checkCancelled(cancelled);
            try (RandomAccessFile input = new RandomAccessFile(source, "r")) {
                byte[] header = new byte[44]; input.readFully(header);
                ByteBuffer fields = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
                long total = Integer.toUnsignedLong(fields.getInt(40));
                if (!ascii(header,0,4).equals("RIFF") || !ascii(header,8,4).equals("WAVE")
                    || !ascii(header,12,4).equals("fmt ") || !ascii(header,36,4).equals("data")
                    || fields.getInt(16) != 16 || fields.getShort(20) != 1 || fields.getShort(22) != 2
                    || fields.getInt(24) != 48000 || fields.getShort(34) != 16
                    || total == 0 || total % 4 != 0 || total != input.length() - 44)
                    throw new IOException("El WAV está incompleto o no tiene un formato compatible");
                if (parent.getUsableSpace() < total / 16 + 16L * 1024 * 1024)
                    throw new IOException("No hay espacio suficiente para preparar el MP3");
                try (Mp3Encoder encoder = new Mp3Encoder(); FileOutputStream output = new FileOutputStream(partial)) {
                    byte[] pcm = new byte[4096 * 4]; byte[] mp3 = new byte[147456];
                    int[] left = new int[4096], right = new int[4096];
                    long processed = 0; int previous = -1;
                    while (processed < total) {
                        checkCancelled(cancelled);
                        int size = (int)Math.min(pcm.length, total - processed);
                        input.readFully(pcm, 0, size);
                        int frames = size / 4;
                        for (int i = 0; i < frames; i++) {
                            int p = i * 4;
                            // jump3r's int API uses signed samples scaled to the full 32-bit range.
                            left[i] = ((short)((pcm[p] & 255) | ((pcm[p+1] & 255) << 8))) << 16;
                            right[i] = ((short)((pcm[p+2] & 255) | ((pcm[p+3] & 255) << 8))) << 16;
                        }
                        int count = encoder.encode(left, right, frames, mp3);
                        output.write(mp3, 0, count);
                        processed += size;
                        int percent = (int)(processed * 99 / total);
                        if (percent != previous) { progress.accept(percent); previous = percent; }
                    }
                    checkCancelled(cancelled);
                    int count = encoder.finish(mp3); output.write(mp3, 0, count);
                    output.getFD().sync();
                }
            }
            checkCancelled(cancelled);
            if (!partial.renameTo(destination)) throw new IOException("No se pudo guardar la copia MP3");
            complete = true; progress.accept(100);
        } finally { if (!complete) partial.delete(); }
    }
    private static String ascii(byte[] bytes, int from, int length) { return new String(bytes, from, length, StandardCharsets.US_ASCII); }
    private static void checkCancelled(BooleanSupplier cancelled) throws InterruptedIOException {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Conversión cancelada");
    }
    private Mp3Exporter() {}
}
