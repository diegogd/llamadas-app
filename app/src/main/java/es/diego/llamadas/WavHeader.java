package es.diego.llamadas;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** PCM, 48 kHz, stereo, 16 bits. Also usable in the recovery of an interrupted recording. */
public final class WavHeader {
    public static final int RATE = 48000;
    public static final int CHANNELS = 2;
    public static final int FRAME_BYTES = 4;
    public static byte[] create(long bytes) {
        if (bytes < 0 || bytes > 0xffffffffL - 36 || bytes % FRAME_BYTES != 0)
            throw new IllegalArgumentException("Invalid PCM data size");
        ByteBuffer b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt((int)(bytes + 36));
        b.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
        b.putShort((short)1).putShort((short)CHANNELS).putInt(RATE);
        b.putInt(RATE * FRAME_BYTES).putShort((short)FRAME_BYTES).putShort((short)16);
        b.put("data".getBytes(StandardCharsets.US_ASCII)).putInt((int)bytes);
        return b.array();
    }
    private WavHeader() {}
}
