package es.diego.llamadas;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.StatFs;
import android.os.Build;
import org.json.JSONObject;
import java.io.File;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class RecordingService extends Service {
    public static final String START = "es.diego.llamadas.START";
    public static final String STOP = "es.diego.llamadas.STOP";
    public static final String STOP_FOR_CALL = "es.diego.llamadas.CALL_END";
    private static final String CHANNEL = "recording";
    private static final int NOTICE = 1;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean cancelled;
    private volatile boolean closing;
    private boolean automaticCapture;
    private volatile String stopReason = "";
    private File file;
    private RecorderApp app;

    @Override public void onCreate() {
        super.onCreate();
        app = (RecorderApp)getApplication();
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Grabación de llamadas", NotificationManager.IMPORTANCE_LOW));
        executor.scheduleWithFixedDelay(this::poll, 500, 500, TimeUnit.MILLISECONDS);
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? STOP_FOR_CALL : intent.getAction();
        if (START.equals(action)) {
            if (app.recording || app.starting) return START_NOT_STICKY;
            cancelled = false; closing = false; stopReason = ""; app.starting = true; app.captureError = "";
            String label = intent.getStringExtra("label");
            String token = intent.getStringExtra("token");
            if (Build.VERSION.SDK_INT >= 34)
                startForeground(NOTICE, notification("Preparando grabación…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(NOTICE, notification("Preparando grabación…"));
            main.post(app::connectIfAllowed);
            boolean automatic = intent.getBooleanExtra("automatic", false);
            automaticCapture = automatic;
            executor.execute(() -> begin(label, token, automatic));
        } else {
            if (STOP.equals(action)) app.suppressedToken = app.callerToken;
            stopReason = STOP.equals(action) ? "Detenida manualmente" : intent == null ? "Servicio reiniciado sin una llamada" : intent.getStringExtra("reason");
            if (stopReason == null) stopReason = "Cambio en el estado de la llamada";
            cancelled = true;
            executor.execute(() -> finish("", true));
        }
        return START_NOT_STICKY;
    }
    private void begin(String label, String token, boolean automatic) {
        try {
            for (int i = 0; app.recorder == null && i < 40 && !cancelled; i++) Thread.sleep(200);
            if (cancelled) { finish("", false); return; }
            if (app.recorder == null) throw new IllegalStateException("Shizuku no está disponible. Inícialo y conecta la app.");
            if (token != null && !token.isEmpty() && (!app.callActive || !token.equals(app.callerToken))) {
                finish("", false); return;
            }
            if (automatic && ContactExclusions.contains(this, app.callerNumber)) {
                finish("", false); return;
            }
            if (new StatFs(getFilesDir().getAbsolutePath()).getAvailableBytes() < 50L * 1024 * 1024)
                throw new IllegalStateException("Quedan menos de 50 MB libres. Libera espacio antes de grabar.");
            file = RecordingFiles.create(this, label == null ? "Llamada" : label);
            app.currentFile = file.getAbsolutePath();
            RecordingInfo.save(this, file, "En curso", 0);
            try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file,
                ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_TRUNCATE)) {
                app.recorder.start(descriptor);
            }
            app.readStatus();
            app.recording = true; app.starting = false;
            getSystemService(NotificationManager.class).notify(NOTICE, notification("Grabando · " + (label == null ? "Llamada" : label)));
        } catch (Exception e) { finish(readable(e), true); }
    }
    private void poll() {
        if (!app.recording || closing) return;
        try {
            if (automaticCapture && ContactExclusions.contains(this, app.callerNumber)) {
                stopReason = "Contacto excluido de la grabación automática";
                finish("", true); return;
            }
            JSONObject state = app.readStatus();
            if (!state.optBoolean("recording")) {
                stopReason = state.optString("reason", "");
                finish(state.optString("error"), false);
            }
        } catch (Exception e) { finish("Se ha perdido la conexión de captura. " + readable(e), true); }
    }
    private void finish(String failure, boolean stopBackend) {
        if (closing) return;
        closing = true;
        if (stopBackend && app.recorder != null) {
            try { app.recorder.stop(); }
            catch (Exception e) { if (failure.isEmpty()) failure = readable(e); }
        }
        app.recording = false; app.starting = false; app.peak = 0;
        app.captureError = failure;
        app.currentFile = "";
        RecordingFiles.recover(this, "");
        boolean saved = file != null && file.exists() && file.length() > 44;
        if (saved) {
            String reason = !failure.isEmpty() ? "Error: " + failure : stopReason.isEmpty() ? "Captura terminada sin motivo informado por Android" : stopReason;
            RecordingInfo.save(this, file, reason, RecordingInfo.duration(this, file));
            try { startForegroundService(new Intent(this, CompressionService.class)); }
            catch (Exception e) { RecordingInfo.compression(this, file, "Compresión pendiente; abre la app para reintentar"); }
        }
        main.post(() -> {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        });
        if (saved || !failure.isEmpty()) {
            String title = failure.isEmpty() ? "Grabación guardada" : "Revisa la grabación";
            String detail = failure.isEmpty() ? file.getName() : failure;
            Notification complete = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_record)
                .setContentTitle(title).setContentText(detail).setContentIntent(openApp())
                .setAutoCancel(true).build();
            getSystemService(NotificationManager.class).notify(2, complete);
        }
    }
    private PendingIntent openApp() {
        return PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private Notification notification(String title) {
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, RecordingService.class).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_record).setContentTitle(title)
            .setContentText("Guardado solo en este móvil").setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(openApp()).addAction(new Notification.Action.Builder(null, "Detener", stop).build())
            .setWhen(System.currentTimeMillis()).setUsesChronometer(app.recording).build();
    }
    @Override public void onDestroy() {
        cancelled = true;
        // A system stop must not leave the privileged capture running without its visible notification.
        executor.execute(() -> {
            if (app.recorder != null) try { app.recorder.stop(); } catch (Exception ignored) {}
            app.recording = false; app.starting = false; app.currentFile = "";
            RecordingFiles.recover(this, "");
            if (!closing && file != null && file.length() > 44) {
                RecordingInfo.save(this, file, "Servicio de grabación interrumpido por Android", RecordingInfo.duration(this, file));
            }
        });
        executor.shutdown();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
    private static String readable(Throwable e) {
        while (e.getCause() != null) e = e.getCause();
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
