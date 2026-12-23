package es.diego.llamadas;

import android.content.Context;
import java.io.File;

final class RecordingInfo {
    static String key(File file) { return file.getName().replaceFirst("\\.(wav|mp3)$", ""); }
    static void save(Context context, File file, String reason, long millis) {
        context.getSharedPreferences("recording_info", 0).edit()
            .putString(key(file) + ".reason", reason).putLong(key(file) + ".duration", millis).commit();
    }
    static String reason(Context context, File file) {
        return context.getSharedPreferences("recording_info", 0).getString(key(file) + ".reason", "Motivo no disponible (grabación anterior)");
    }
    static long duration(Context context, File file) {
        if (file.getName().endsWith(".wav")) return Math.max(0, file.length() - 44) * 1000 / 192000;
        return context.getSharedPreferences("recording_info", 0).getLong(key(file) + ".duration", 0);
    }
    static String compression(Context context, File file) {
        return context.getSharedPreferences("recording_info", 0).getString(key(file) + ".compression", "");
    }
    static void compression(Context context, File file, String value) {
        context.getSharedPreferences("recording_info", 0).edit().putString(key(file) + ".compression", value).apply();
    }
}
