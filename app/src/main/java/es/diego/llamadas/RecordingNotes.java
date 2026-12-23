package es.diego.llamadas;

import android.content.Context;
import java.io.File;

final class RecordingNotes {
    static String read(Context context, File file) {
        return context.getSharedPreferences("descriptions", 0).getString(RecordingInfo.key(file) + ".wav", "");
    }
    static void save(Context context, File file, String note) {
        String text = note.trim();
        android.content.SharedPreferences.Editor edit = context.getSharedPreferences("descriptions", 0).edit();
        if (text.isEmpty()) edit.remove(RecordingInfo.key(file) + ".wav"); else edit.putString(RecordingInfo.key(file) + ".wav", text);
        edit.apply();
    }
    static void remove(Context context, File file) { context.getSharedPreferences("descriptions", 0).edit().remove(RecordingInfo.key(file) + ".wav").apply(); }
    private RecordingNotes() {}
}
