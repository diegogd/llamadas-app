package es.diego.llamadas;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CompressionService extends Service {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    @Override public int onStartCommand(Intent intent, int flags, int id) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("compression", "Compresión de grabaciones", NotificationManager.IMPORTANCE_LOW));
        Notification notice = new Notification.Builder(this, "compression").setSmallIcon(R.drawable.ic_record)
            .setContentTitle("Comprimiendo grabaciones…").setContentText("Guardando MP3 en este móvil")
            .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(3, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(3, notice);
        worker.execute(() -> {
            RecorderApp app = (RecorderApp)getApplication();
            for (File wav : RecordingFiles.list(this)) {
                if (!wav.getName().endsWith(".wav") || wav.getAbsolutePath().equals(app.currentFile) || wav.length() <= 44) continue;
                File mp3 = new File(wav.getParentFile(), RecordingInfo.key(wav) + ".mp3");
                try {
                    RecordingInfo.save(this, wav, RecordingInfo.reason(this, wav), RecordingInfo.duration(this, wav));
                    RecordingInfo.compression(this, wav, "Comprimiendo…");
                    new File(mp3.getPath() + ".part").delete();
                    Mp3Archive.compress(wav, mp3, p -> {}, () -> Thread.currentThread().isInterrupted());
                    RecordingInfo.compression(this, mp3, "");
                } catch (Exception e) {
                    RecordingInfo.compression(this, wav, "Se conserva el WAV: " + e.getMessage());
                }
            }
            stopSelfResult(id);
        });
        return START_NOT_STICKY;
    }
    @Override public void onDestroy() { worker.shutdownNow(); super.onDestroy(); }
    @Override public IBinder onBind(Intent intent) { return null; }
}
