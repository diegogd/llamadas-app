package es.diego.llamadas;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.AttributionSource;
import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Binder;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import org.json.JSONObject;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

/** Instantiated by Shizuku as UID 2000. It never opens a file by path supplied by another process. */
public final class ShellRecorder extends ICallRecorder.Stub {
    private final Context shellContext;
    private final AudioManager audioManager;
    private volatile boolean recording;
    private volatile boolean stopping;
    private volatile String error = "";
    private volatile String reason = "";
    private volatile long bytes;
    private volatile long startedAt;
    private volatile int peak;
    private volatile boolean silenced;
    private AudioRecord audio;
    private Thread worker;

    public ShellRecorder() {
        try {
            Class<?> type = Class.forName("android.app.ActivityThread");
            Object thread = type.getMethod("currentActivityThread").invoke(null);
            if (thread == null) thread = type.getMethod("systemMain").invoke(null);
            Context system = (Context) type.getMethod("getSystemContext").invoke(thread);
            // A system context can still report package "android" after createPackageContext in app_process.
            // Supply the actual shell attribution explicitly, as required by Android's audio service.
            shellContext = new ContextWrapper(system) {
                @Override public String getPackageName() { return "com.android.shell"; }
                public String getOpPackageName() { return "com.android.shell"; }
                @Override public Context getApplicationContext() { return this; }
                @Override public AttributionSource getAttributionSource() {
                    return new AttributionSource.Builder(android.os.Process.myUid()).setPackageName("com.android.shell").build();
                }
            };
            audioManager = (AudioManager)shellContext.getSystemService(Context.AUDIO_SERVICE);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo preparar el servicio de captura", e);
        }
    }
    public ShellRecorder(Context ignored) { this(); }

    @Override public void enableCallMonitoring() {
        long identity = Binder.clearCallingIdentity();
        try {
            Process process = new ProcessBuilder("/system/bin/cmd", "appops", "set",
                "es.diego.llamadas", "MANAGE_ONGOING_CALLS", "allow").redirectErrorStream(true).start();
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            int count;
            while ((count = process.getInputStream().read(buffer)) != -1) output.write(buffer, 0, count);
            String result = output.toString("UTF-8");
            if (process.waitFor() != 0) throw new IllegalStateException(result);
        } catch (Exception e) { throw new IllegalStateException("No se pudo habilitar la detección de llamadas", e); }
        finally { Binder.restoreCallingIdentity(identity); }
    }

    @Override public String status() {
        long identity = Binder.clearCallingIdentity();
        try {
            return new JSONObject().put("recording", recording).put("error", error)
                .put("reason", reason).put("bytes", bytes).put("peak", peak)
                .put("silenced", silenced).put("startedAt", startedAt)
                .put("mode", audioManager.getMode()).toString();
        } catch (Exception e) { throw new IllegalStateException(e); }
        finally { Binder.restoreCallingIdentity(identity); }
    }

    // This method runs inside the Shizuku shell process, not under the APK's UID.
    @SuppressLint("MissingPermission")
    @Override public synchronized void start(ParcelFileDescriptor output) {
        if (recording || (worker != null && worker.isAlive())) {
            close(output);
            throw new IllegalStateException("Ya hay una grabación en curso");
        }
        error = ""; reason = ""; bytes = 0; peak = 0; silenced = false;
        long identity = Binder.clearCallingIdentity();
        long source = Binder.clearCallingWorkSource();
        ParcelFileDescriptor owned = null;
        try {
            if (shellContext.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED
                || shellContext.checkSelfPermission("android.permission.CAPTURE_AUDIO_OUTPUT") != android.content.pm.PackageManager.PERMISSION_GRANTED)
                throw new SecurityException("Shizuku no dispone de los permisos de captura de audio");
            int mode = audioManager.getMode();
            if (mode != AudioManager.MODE_IN_CALL && mode != AudioManager.MODE_IN_COMMUNICATION)
                throw new IllegalStateException("Conecta una llamada antes de empezar a grabar");
            // Take our own descriptor before the Binder transaction returns.
            owned = ParcelFileDescriptor.dup(output.getFileDescriptor());
            AudioRecord.Builder builder = new AudioRecord.Builder();
            // setContext is a framework API hidden from the normal SDK. Attribution is the shell's own identity.
            AudioRecord.Builder.class.getMethod("setContext", Context.class).invoke(builder, shellContext);
            int channelMask = AudioFormat.CHANNEL_IN_STEREO;
            int buffer = AudioRecord.getMinBufferSize(WavHeader.RATE, channelMask, AudioFormat.ENCODING_PCM_16BIT);
            audio = builder.setAudioSource(MediaRecorder.AudioSource.VOICE_CALL)
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(WavHeader.RATE).setChannelMask(channelMask).build())
                .setBufferSizeInBytes(Math.max(buffer * 8, 32768)).build();
            audio.startRecording();
            if (audio.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                throw new IllegalStateException("Android no ha iniciado la captura");
            stopping = false;
            startedAt = SystemClock.elapsedRealtime();
            recording = true;
            ParcelFileDescriptor descriptor = owned;
            worker = new Thread(() -> capture(descriptor), "call-audio");
            worker.start();
            owned = null;
        } catch (Exception e) {
            if (audio != null) { audio.release(); audio = null; }
            error = message(e);
            android.util.Log.e("LlamadasCapture", "No se pudo iniciar la captura", e);
            throw new IllegalStateException(error, e);
        } finally {
            close(owned); close(output);
            Binder.restoreCallingWorkSource(source);
            Binder.restoreCallingIdentity(identity);
        }
    }

    private void capture(ParcelFileDescriptor descriptor) {
        try (FileOutputStream stream = new ParcelFileDescriptor.AutoCloseOutputStream(descriptor)) {
            FileChannel channel = stream.getChannel();
            stream.write(WavHeader.create(0));
            byte[] data = new byte[16384];
            try {
                while (!stopping) {
                    int count = audio.read(data, 0, data.length, AudioRecord.READ_BLOCKING);
                    if (count < 0) {
                        if (!stopping) throw new IllegalStateException("Error de captura: " + count);
                        break;
                    }
                    if (count == 0) continue;
                    count -= count % WavHeader.FRAME_BYTES;
                    stream.write(data, 0, count);
                    bytes += count;
                    int max = 0;
                    for (int i = 0; i + 1 < count; i += 2) {
                        short value = (short)((data[i] & 255) | ((data[i+1] & 255) << 8));
                        max = Math.max(max, Math.abs((int)value));
                    }
                    peak = max;
                    android.media.AudioRecordingConfiguration cfg = audio.getActiveRecordingConfiguration();
                    silenced = cfg != null && cfg.isClientSilenced();
                    int mode = audioManager.getMode();
                    if (mode != AudioManager.MODE_IN_CALL && mode != AudioManager.MODE_IN_COMMUNICATION) {
                        reason = "La llamada ha terminado"; break;
                    }
                    // Bound WAV sizes and provide a conservative maximum recording length of two hours.
                    if (SystemClock.elapsedRealtime() - startedAt >= 7200000L) {
                        reason = "Límite de dos horas alcanzado"; break;
                    }
                }
            } finally {
                channel.position(0);
                ByteBuffer header = ByteBuffer.wrap(WavHeader.create(bytes));
                while (header.hasRemaining()) channel.write(header);
                channel.force(true);
            }
        } catch (Exception e) { error = message(e); }
        finally {
            AudioRecord current = audio;
            if (current != null) {
                try { current.stop(); } catch (Exception ignored) {}
                current.release();
            }
            audio = null; peak = 0; recording = false;
        }
    }

    @Override public synchronized void stop() {
        stopping = true;
        AudioRecord current = audio;
        if (current != null) { try { current.stop(); } catch (Exception ignored) {} }
        Thread currentWorker = worker;
        if (currentWorker != null) {
            try { currentWorker.join(5000); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            if (currentWorker.isAlive()) throw new IllegalStateException("La captura sigue cerrando el archivo");
        }
    }
    @Override public void destroy() {
        try { stop(); } finally { System.exit(0); }
    }
    private static void close(ParcelFileDescriptor fd) { if (fd != null) try { fd.close(); } catch (Exception ignored) {} }
    private static String message(Throwable e) {
        while (e.getCause() != null) e = e.getCause();
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
