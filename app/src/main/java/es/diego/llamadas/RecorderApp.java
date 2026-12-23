package es.diego.llamadas;

import android.app.Application;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import rikka.shizuku.Shizuku;

public final class RecorderApp extends Application {
    public volatile ICallRecorder recorder;
    public volatile String connectionError = "";
    public volatile boolean connecting;
    public volatile boolean recording;
    public volatile boolean starting;
    public volatile long startedAt;
    public volatile int peak;
    public volatile boolean silenced;
    public volatile String captureError = "";
    public volatile int mode;
    public volatile String currentFile = "";
    public volatile String callerLabel = "Llamada";
    public volatile String callerNumber = "";
    public volatile String callerToken = "";
    public volatile boolean callActive;
    public volatile String suppressedToken = "";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Shizuku.UserServiceArgs args;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            connecting = false;
            recorder = ICallRecorder.Stub.asInterface(binder);
            connectionError = "";
            if (automatic()) {
                new Thread(() -> {
                    try { recorder.enableCallMonitoring(); }
                    catch (Exception e) { connectionError = e.toString(); }
                }, "call-permission").start();
            }
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            connecting = false; recorder = null; mode = 0;
            connectionError = "Se ha desconectado Shizuku. Vuelve a conectarlo.";
        }
    };
    @Override public void onCreate() {
        super.onCreate();
        RecordingFiles.recover(this, "");
        args = new Shizuku.UserServiceArgs(new ComponentName(this, ShellRecorder.class))
            .daemon(false).processNameSuffix("capture").debuggable(BuildConfig.DEBUG).version(1);
        Shizuku.addBinderReceivedListenerSticky(() -> handler.post(this::connectIfAllowed));
        Shizuku.addBinderDeadListener(() -> handler.post(() -> {
            recorder = null; connecting = false; mode = 0;
            connectionError = "Shizuku se ha detenido. Abre Shizuku para iniciarlo.";
        }));
        Shizuku.addRequestPermissionResultListener((code, result) -> {
            if (result == PackageManager.PERMISSION_GRANTED) handler.post(this::connectIfAllowed);
        });
    }
    public boolean available() {
        try { return Shizuku.pingBinder(); } catch (Exception ignored) { return false; }
    }
    public boolean automatic() { return getSharedPreferences("settings", 0).getBoolean("automatic", true); }
    public void setAutomatic(boolean value) {
        getSharedPreferences("settings", 0).edit().putBoolean("automatic", value).apply();
    }
    public void connectIfAllowed() {
        if (recorder != null || connecting || !available()) return;
        try {
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return;
            connecting = true; connectionError = "";
            Shizuku.bindUserService(args, connection);
            handler.postDelayed(() -> {
                if (connecting) {
                    connecting = false;
                    connectionError = "El servicio no responde. Reinicia Shizuku y vuelve a conectar.";
                }
            }, 12000);
        } catch (Exception e) { connecting = false; connectionError = e.toString(); }
    }
    public JSONObject readStatus() throws Exception {
        ICallRecorder backend = recorder;
        if (backend == null) throw new IllegalStateException("Conecta Shizuku primero");
        JSONObject s = new JSONObject(backend.status());
        mode = s.optInt("mode"); peak = s.optInt("peak");
        silenced = s.optBoolean("silenced");
        startedAt = s.optLong("startedAt");
        captureError = s.optString("error");
        return s;
    }
}
