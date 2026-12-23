package es.diego.llamadas;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import java.io.File;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

public final class RecordingFiles {
    public static File directory(Context context) {
        File directory = new File(context.getFilesDir(), "recordings");
        if (!directory.exists() && !directory.mkdirs()) throw new IllegalStateException("No se pudo crear la carpeta de grabaciones");
        return directory;
    }
    public static String contact(Context context, String number, String fallback) {
        if (number == null || number.isBlank()) return "Número privado";
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
            try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst() && cursor.getString(0) != null) return cursor.getString(0);
            } catch (Exception ignored) {}
        }
        return fallback != null && !fallback.isBlank() ? fallback : number;
    }
    public static String safeLabel(String label) {
        String clean = label.replaceAll("[\\p{Cntrl}/\\\\:*?\"<>|]", "_").trim();
        if (clean.isBlank()) clean = "Llamada";
        return clean.length() <= 80 ? clean : clean.substring(0, 80);
    }
    public static File create(Context context, String label) throws java.io.IOException {
        String date = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date());
        String stem = date + "_" + safeLabel(label);
        for (int i = 0; i < 1000; i++) {
            File file = new File(directory(context), stem + (i == 0 ? "" : "_" + i) + ".wav");
            if (file.createNewFile()) return file;
        }
        throw new java.io.IOException("No se pudo crear un nombre único");
    }
    public static File[] list(Context context) {
        File[] files = directory(context).listFiles((dir, name) -> (name.endsWith(".wav") || name.endsWith(".mp3")));
        if (files == null) return new File[0];
        Arrays.sort(files, (a, b) -> b.getName().compareTo(a.getName()));
        return files;
    }
    /** Repair headers after a crash or force stop; do not touch an active file. */
    public static void recover(Context context, String activePath) {
        for (File file : list(context)) {
            if (!file.getName().endsWith(".wav") || file.getAbsolutePath().equals(activePath)) continue;
            if (file.length() <= 44) { file.delete(); continue; }
            long bytes = (file.length() - 44) / WavHeader.FRAME_BYTES * WavHeader.FRAME_BYTES;
            try (RandomAccessFile stream = new RandomAccessFile(file, "rw")) {
                stream.setLength(bytes + 44);
                stream.write(WavHeader.create(bytes));
                if (RecordingInfo.reason(context, file).equals("En curso"))
                    RecordingInfo.save(context, file, "Captura interrumpida; archivo recuperado al abrir la app", bytes * 1000 / 192000);
            } catch (Exception ignored) {}
        }
    }
    private RecordingFiles() {}
}
