package es.diego.llamadas;

import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.telecom.Call;
import android.telecom.InCallService;
import java.util.IdentityHashMap;
import java.util.Map;

/** Observes calls without replacing Google Phone or controlling the call itself. */
public final class CallMonitor extends InCallService {
    private final Map<Call, Call.Callback> callbacks = new IdentityHashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Call active;
    private RecorderApp app() { return (RecorderApp)getApplication(); }
    @Override public void onCallAdded(Call call) {
        Call.Callback callback = new Call.Callback() {
            @Override public void onStateChanged(Call c, int state) { update(); }
            @Override public void onDetailsChanged(Call c, Call.Details details) { update(); }
        };
        callbacks.put(call, callback);
        call.registerCallback(callback, handler);
        update();
    }
    private void update() {
        Call next = null;
        for (Call call : callbacks.keySet()) if (call.getDetails().getState() == Call.STATE_ACTIVE) { next = call; break; }
        boolean changed = next != active;
        RecorderApp app = app();
        if (changed && active != null && (app.recording || app.starting)) {
            int state = active.getDetails().getState();
            String reason = state == Call.STATE_HOLDING ? "Llamada puesta en espera"
                : state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING ? "La llamada ha terminado" : "Cambio de llamada activa";
            startService(new Intent(this, RecordingService.class).setAction(RecordingService.STOP_FOR_CALL).putExtra("reason", reason));
        }
        active = next;
        app.callActive = active != null;
        if (active == null) { app.callerToken = ""; app.callerNumber = ""; return; }
        Call.Details details = active.getDetails();
        String number = details.getHandle() == null ? "" : details.getHandle().getSchemeSpecificPart();
        String name = details.getContactDisplayName();
        if (name == null || name.isBlank()) name = details.getCallerDisplayName();
        app.callerNumber = number;
        app.callerLabel = RecordingFiles.contact(this, number, name);
        app.callerToken = Integer.toHexString(System.identityHashCode(active));
        if (!changed) return;
        if (app.automatic() && !ContactExclusions.contains(this, number) && !app.callerToken.equals(app.suppressedToken)) {
            try {
                startForegroundService(new Intent(this, RecordingService.class).setAction(RecordingService.START)
                    .putExtra("label", app.callerLabel).putExtra("token", app.callerToken).putExtra("automatic", true));
            } catch (Exception e) { app.captureError = "No se pudo iniciar automáticamente: " + e.getMessage(); }
        }
    }
    @Override public void onCallRemoved(Call call) {
        Call.Callback callback = callbacks.remove(call);
        if (callback != null) call.unregisterCallback(callback);
        update();
    }
    @Override public void onDestroy() {
        for (Map.Entry<Call, Call.Callback> item : callbacks.entrySet()) item.getKey().unregisterCallback(item.getValue());
        callbacks.clear();
        super.onDestroy();
    }
}
