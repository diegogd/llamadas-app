package es.diego.llamadas;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

public class RecordingFormatTest {
    @Test public void wavCanBeDecodedByAnIndependentReader() throws Exception {
        byte[] pcm = new byte[WavHeader.RATE * WavHeader.FRAME_BYTES];
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.write(WavHeader.create(pcm.length)); output.write(pcm);
        // The JVM has a real independent WAV decoder; access reflectively since the Android compile SDK omits desktop APIs.
        Class<?> system = Class.forName("javax.sound.sampled.AudioSystem");
        Class<?> streamType = Class.forName("javax.sound.sampled.AudioInputStream");
        Class<?> formatType = Class.forName("javax.sound.sampled.AudioFormat");
        try (java.io.InputStream input = (java.io.InputStream)system.getMethod("getAudioInputStream", java.io.InputStream.class)
            .invoke(null, new ByteArrayInputStream(output.toByteArray()))) {
            assertEquals(48000L, streamType.getMethod("getFrameLength").invoke(input));
            Object format = streamType.getMethod("getFormat").invoke(input);
            assertEquals(48000f, (Float)formatType.getMethod("getSampleRate").invoke(format), 0);
            assertEquals(2, formatType.getMethod("getChannels").invoke(format));
            assertEquals(16, formatType.getMethod("getSampleSizeInBits").invoke(format));
            assertEquals(false, formatType.getMethod("isBigEndian").invoke(format));
        }
    }
    @Test public void invalidLengthsCannotProduceBrokenWavFiles() {
        assertThrows(IllegalArgumentException.class, () -> WavHeader.create(3));
        assertThrows(IllegalArgumentException.class, () -> WavHeader.create(-4));
        assertThrows(IllegalArgumentException.class, () -> WavHeader.create(0xffffffffL));
    }
    @Test public void contactNamesCannotEscapeTheRecordingsDirectory() {
        assertFalse(RecordingFiles.safeLabel("../../Juan/Audio\\prueba\n").contains("/"));
        assertFalse(RecordingFiles.safeLabel("Juan\\Audio").contains("\\"));
        assertEquals("María Gómez", RecordingFiles.safeLabel("María Gómez"));
        assertEquals("Llamada", RecordingFiles.safeLabel("   "));
        assertEquals(80, RecordingFiles.safeLabel("a".repeat(200)).length());
    }
}
