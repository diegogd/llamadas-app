package es.diego.llamadas;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.text.InputFilter;
import android.text.InputType;
import java.io.File;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.UUID;
import rikka.shizuku.Shizuku;

public final class MainActivity extends Activity {
    private static final int BG = Color.rgb(17,19,20), CARD = Color.rgb(28,31,32);
    private static final int WHITE = Color.rgb(246,242,233), MUTED = Color.rgb(157,165,165), ACCENT = Color.rgb(255,106,84);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService mp3Jobs = Executors.newSingleThreadExecutor();
    private AtomicBoolean exportCancellation;
    private boolean exporting;
    private RecorderApp app;
    private TextView status, description, clock, fileCount, error, autoHint;
    private Button connect, record, contacts, exclusions;
    private LinearLayout recordings;
    private Meter meter;
    private boolean statusBusy;
    private String listKey = "\u0000";
    private MediaPlayer player;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            if (app.recorder != null && !statusBusy) {
                statusBusy = true;
                io.execute(() -> {
                    try { app.readStatus(); }
                    catch (Exception e) { app.connectionError = "No responde el servicio de captura"; app.recorder = null; }
                    finally { handler.post(() -> statusBusy = false); }
                });
            }
            refresh();
            handler.postDelayed(this, 500);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        app = (RecorderApp)getApplication();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        LinearLayout root = column(); root.setPadding(dp(24), dp(24), dp(24), dp(32));
        scroll.addView(root);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom); return insets;
        });
        setContentView(scroll);
        add(root, text("SOLO EN TU MÓVIL", 11, ACCENT, true), 8);
        add(root, text("Llamadas", 38, WHITE, true), 4);
        add(root, text("Tus conversaciones, guardadas.", 15, MUTED, false), 28);

        LinearLayout card = card(); root.addView(card);
        add(card, text("CAPTURA DE LLAMADAS", 11, MUTED, true), 16);
        status = text("Conecta Shizuku", 24, WHITE, true); add(card, status, 8);
        description = text("", 14, MUTED, false); add(card, description, 18);
        LinearLayout display = new LinearLayout(this); display.setGravity(Gravity.CENTER_VERTICAL);
        clock = text("00:00", 38, WHITE, false); clock.setTypeface(Typeface.MONOSPACE);
        display.addView(clock, new LinearLayout.LayoutParams(0, dp(68), 1));
        meter = new Meter(); display.addView(meter, new LinearLayout.LayoutParams(dp(108), dp(44)));
        add(card, display, 16);
        record = button("Grabar llamada", true); record.setOnClickListener(v -> toggleRecording()); add(card, record, 8);
        connect = button("Conectar Shizuku", false); connect.setOnClickListener(v -> connect()); add(card, connect, 0);

        LinearLayout options = card(); LinearLayout.LayoutParams optionsParams = full(); optionsParams.topMargin = dp(16); root.addView(options, optionsParams);
        Switch automatic = new Switch(this);
        automatic.setText("Grabar automáticamente"); automatic.setTextSize(16); automatic.setTextColor(WHITE);
        automatic.setPadding(0, dp(4), 0, dp(4)); automatic.setChecked(app.automatic());
        add(options, automatic, 8);
        autoHint = text("", 13, MUTED, false); add(options, autoHint, 16);
        automatic.setOnCheckedChangeListener((view, enabled) -> {
            app.setAutomatic(enabled);
            if (enabled && app.recorder != null) io.execute(() -> {
                try { app.recorder.enableCallMonitoring(); }
                catch (Exception e) { app.connectionError = e.getMessage(); }
            });
            if (enabled && app.callActive && !app.recording && !app.starting
                && !ContactExclusions.contains(this, app.callerNumber)) startRecording(true);
            refresh();
        });
        contacts = button("Permitir nombres de contactos", false);
        contacts.setOnClickListener(v -> requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, 12));
        add(options, contacts, 6);
        add(options, text("Fecha, hora y nombre del contacto en cada archivo. Si no está guardado, se usa el número.", 13, MUTED, false), 0);
        exclusions = button("Contactos sin grabación automática", false);
        exclusions.setOnClickListener(v -> showExclusions()); add(options, exclusions, 8);
        add(options, text("Estos contactos solo se graban si pulsas Grabar llamada. Al añadirlos se guardan todos sus números actuales.", 13, MUTED, false), 0);
        error = text("", 13, ACCENT, false); add(root, error, 0);
        LinearLayout heading = new LinearLayout(this); heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("Grabaciones", 22, WHITE, true); heading.addView(title, new LinearLayout.LayoutParams(0, dp(64), 1));
        fileCount = text("0", 14, MUTED, false); heading.addView(fileCount); add(root, heading, 0);
        recordings = column(); root.addView(recordings);
        TextView info = text("Ayuda y privacidad", 13, MUTED, false); info.setPadding(0, dp(24), 0, dp(12));
        info.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Llamadas · " + BuildConfig.VERSION_NAME)
            .setMessage("Las grabaciones se guardan en la memoria privada de esta app. No hay conexión a Internet ni copias en la nube. Al desinstalarla se borran: comparte antes las que quieras conservar.\n\nLa captura requiere Shizuku activo. Después de reiniciar el móvil, abre Shizuku e inícialo de nuevo; después abre Llamadas.\n\nLa grabación automática funciona con las llamadas telefónicas del sistema. Wi-Fi y Bluetooth requieren una prueba adicional. Si una llamada se pone en espera, el archivo se cierra; al retomarla se crea otro.\n\nPuedes detener la grabación desde la notificación. No se reanudará sola en esa misma llamada. Cada archivo está limitado a dos horas.\n\nLa app no reproduce avisos de audio al interlocutor.\n\nShizuku API · MIT · Copyright RikkaW. Fuente de esta app: proyecto llamadas-app.")
            .setPositiveButton("Entendido", null).show());
        root.addView(info);
        app.connectIfAllowed();
        startForegroundService(new Intent(this, CompressionService.class));
    }
    @Override protected void onResume() { super.onResume(); handler.removeCallbacks(tick); handler.post(tick); }
    @Override protected void onPause() { handler.removeCallbacks(tick); super.onPause(); }
    @Override protected void onDestroy() {
        if (exportCancellation != null) exportCancellation.set(true);
        mp3Jobs.shutdownNow();
        handler.removeCallbacksAndMessages(null); releasePlayer(); io.shutdown(); super.onDestroy();
    }

    private void showExclusions() {
        java.util.List<ContactExclusions.Entry> entries = ContactExclusions.list(this);
        String[] labels = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            ContactExclusions.Entry entry = entries.get(i);
            labels[i] = entry.name + "\n" + String.join(", ", entry.numbers);
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle("Sin grabación automática")
            .setPositiveButton("Añadir contacto", (d, w) -> pickExcludedContact())
            .setNegativeButton("Cerrar", null);
        if (entries.isEmpty()) dialog.setMessage("Añade contactos para que sus llamadas solo se graben al pulsar Grabar llamada.");
        else dialog.setItems(labels, (d, index) -> {
            ContactExclusions.Entry entry = entries.get(index);
            new AlertDialog.Builder(this).setTitle("¿Quitar a " + entry.name + " del grupo?")
                .setMessage("Sus llamadas volverán a seguir el ajuste de grabación automática.")
                .setPositiveButton("Quitar", (confirm, which) -> {
                    ContactExclusions.remove(this, entry.id); refresh(); showExclusions();
                }).setNegativeButton("Cancelar", (confirm, which) -> showExclusions()).show();
        });
        dialog.show();
    }
    private void pickExcludedContact() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, 13); return;
        }
        try {
            startActivityForResult(new Intent(Intent.ACTION_PICK, android.provider.ContactsContract.Contacts.CONTENT_URI), 14);
        } catch (android.content.ActivityNotFoundException e) { toast("No hay una agenda disponible para elegir contactos."); }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 14 || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        io.execute(() -> {
            try {
                String id, name;
                try (android.database.Cursor cursor = getContentResolver().query(uri,
                    new String[]{android.provider.ContactsContract.Contacts._ID, android.provider.ContactsContract.Contacts.DISPLAY_NAME_PRIMARY}, null, null, null)) {
                    if (cursor == null || !cursor.moveToFirst()) throw new IllegalStateException("No se pudo leer el contacto");
                    id = cursor.getString(0); name = cursor.getString(1);
                }
                java.util.List<String> numbers = new ArrayList<>();
                try (android.database.Cursor cursor = getContentResolver().query(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER},
                    android.provider.ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?", new String[]{id}, null)) {
                    if (cursor != null) while (cursor.moveToNext()) {
                        String number = cursor.getString(0);
                        if (number != null && !number.isBlank() && !numbers.contains(number)) numbers.add(number);
                    }
                }
                if (numbers.isEmpty()) throw new IllegalStateException("Este contacto no tiene números de teléfono");
                ContactExclusions.save(this, new ContactExclusions.Entry(id, name == null ? numbers.get(0) : name, numbers));
                handler.post(() -> { if (!isDestroyed()) { refresh(); showExclusions(); } });
            } catch (Exception e) { handler.post(() -> { if (!isDestroyed()) toast(e.getMessage()); }); }
        });
    }

    private void connect() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CONTACTS}, 11);
            return;
        }
        if (!app.available()) { openShizuku(); return; }
        try {
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) Shizuku.requestPermission(7);
            else app.connectIfAllowed();
        } catch (Exception e) { toast(e.getMessage()); }
    }
    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == 13) {
            if (checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) pickExcludedContact();
            else toast("Necesitas permitir contactos para elegirlos de la agenda.");
        }
        if (code == 11) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) connect();
            else new AlertDialog.Builder(this).setTitle("Activa las notificaciones")
                .setMessage("Permiten ver cuándo se está grabando y detener la captura con la pantalla bloqueada.")
                .setPositiveButton("Abrir ajustes", (d, w) -> startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())))
                .setNegativeButton("Ahora no", null).show();
        }
        refresh();
    }
    private void openShizuku() {
        Intent launch = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
        if (launch != null) startActivity(launch);
        else new AlertDialog.Builder(this).setTitle("Necesitas Shizuku")
            .setMessage("Instala e inicia Shizuku para permitir la captura de las llamadas sin root.")
            .setPositiveButton("Abrir descarga oficial", (d,w) -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))))
            .setNegativeButton("Cerrar", null).show();
    }
    private void toggleRecording() {
        if (app.recording || app.starting) startService(new Intent(this, RecordingService.class).setAction(RecordingService.STOP));
        else startRecording();
    }
    private void startRecording() { startRecording(false); }
    private void startRecording(boolean automatic) {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) { connect(); return; }
        Intent intent = new Intent(this, RecordingService.class).setAction(RecordingService.START)
            .putExtra("label", app.callActive ? app.callerLabel : "Llamada")
            .putExtra("token", app.callerToken).putExtra("automatic", automatic);
        startForegroundService(intent);
    }
    private void refresh() {
        if (status == null) return;
        boolean ready = app.recorder != null;
        boolean busy = app.recording || app.starting;
        status.setText(app.recording ? "Grabando llamada" : app.starting ? "Preparando…" : ready ? "Listo para grabar" : app.connecting ? "Conectando…" : "Conecta Shizuku");
        description.setText(app.recording ? (app.silenced ? "Android está silenciando la captura. Revisa el archivo." : app.callerLabel)
            : ready ? (app.callActive ? "Llamada conectada" : "Esperando una llamada") : "Inicia Shizuku y autoriza la conexión para grabar.");
        clock.setText(app.recording ? duration((SystemClock.elapsedRealtime() - app.startedAt) / 1000) : "00:00");
        meter.level = app.recording ? app.peak / 32768f : 0; meter.invalidate();
        record.setText(busy ? "■  Detener grabación" : "●  Grabar llamada");
        record.setEnabled(busy || (ready && (app.mode == 2 || app.mode == 3)));
        record.setAlpha(record.isEnabled() ? 1f : .4f);
        connect.setVisibility(ready ? View.GONE : View.VISIBLE);
        connect.setEnabled(!app.connecting);
        contacts.setVisibility(checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED ? View.GONE : View.VISIBLE);
        exclusions.setText("Contactos sin grabación automática · " + ContactExclusions.list(this).size());
        autoHint.setText(app.callActive && ContactExclusions.contains(this, app.callerNumber)
            ? "Este contacto no se graba automáticamente. Puedes pulsar Grabar llamada." : app.automatic() ? "Se iniciará al conectarse cada llamada, siempre que Shizuku esté activo." : "Pulsa Grabar durante una llamada para iniciarla.");
        String problem = !app.captureError.isEmpty() ? app.captureError : app.connectionError;
        error.setText(problem); error.setVisibility(problem.isEmpty() ? View.GONE : View.VISIBLE); error.setPadding(0, dp(16), 0, 0);
        File[] files = RecordingFiles.list(this);
        StringBuilder key = new StringBuilder(app.currentFile);
        for (File file : files) if (!file.getAbsolutePath().equals(app.currentFile)) key.append(file.getName()).append(file.length()).append(RecordingInfo.compression(this, file)).append(RecordingInfo.reason(this, file));
        if (!key.toString().equals(listKey)) { listKey = key.toString(); renderFiles(files); }
    }
    private void renderFiles(File[] files) {
        recordings.removeAllViews();
        int count = 0;
        for (File file : files) {
            if (file.getAbsolutePath().equals(app.currentFile) || file.length() <= 44) continue;
            count++;
            LinearLayout row = card(); row.setPadding(dp(18), dp(18), dp(18), dp(18));
            String name = file.getName().replaceFirst("\\.(wav|mp3)$", "");
            String[] parts = name.split("_", 3);
            add(row, text(parts.length == 3 ? parts[2] : name, 17, WHITE, true), 6);
            String date = parts.length >= 2 ? parts[0] + " · " + parts[1].replace('-', ':') : "";
            long seconds = RecordingInfo.duration(this, file) / 1000;
            add(row, text(date + "   ·   " + duration(seconds) + "   ·   " + String.format(Locale.ROOT, "%.1f MB", file.length()/1048576d), 12, MUTED, false), 0);
            add(row, text("Parada: " + RecordingInfo.reason(this, file), 12, MUTED, false), 0);
            String compression = RecordingInfo.compression(this, file);
            if (!compression.isEmpty()) add(row, text(compression, 12, MUTED, false), 0);
            String note = RecordingNotes.read(this, file);
            if (!note.isEmpty()) {
                TextView preview = text(note, 13, MUTED, false); preview.setMaxLines(2);
                preview.setEllipsize(android.text.TextUtils.TruncateAt.END); preview.setPadding(0, dp(8), 0, 0); add(row, preview, 0);
            }
            row.setContentDescription("Reproducir " + name);
            SwipeDeleteRow swipe = new SwipeDeleteRow(this, row, () -> play(file), () -> confirmDelete(file));
            LinearLayout.LayoutParams params = full(); params.bottomMargin = dp(10); recordings.addView(swipe, params);
        }
        fileCount.setText(String.valueOf(count));
        if (count == 0) {
            LinearLayout empty = card(); add(empty, text("Aquí empieza tu archivo", 17, WHITE, true), 6);
            add(empty, text("Las llamadas grabadas aparecerán aquí con su fecha y contacto.", 14, MUTED, false), 0); recordings.addView(empty);
        }
    }
    private void play(File file) {
        releasePlayer();
        try {
            player = new MediaPlayer(); player.setDataSource(file.getAbsolutePath()); player.prepare();
            LinearLayout body = column(); body.setPadding(dp(24), dp(8), dp(24), 0);
            body.setFocusableInTouchMode(true);
            TextView time = text("", 14, MUTED, false); add(body, time, 8);
            SeekBar seek = new SeekBar(this); seek.setMax(player.getDuration()); add(body, seek, 8);
            Button toggle = button("Pausar", true); add(body, toggle, 0);
            TextView noteLabel = text("Descripción", 13, MUTED, true); noteLabel.setPadding(0, dp(18), 0, dp(4)); add(body, noteLabel, 0);
            EditText note = new EditText(this);
            note.setText(RecordingNotes.read(this, file)); note.setHint("Añade una nota sobre esta llamada…");
            note.setTextColor(WHITE); note.setHintTextColor(MUTED); note.setTextSize(15);
            note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            note.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
            note.setMinLines(2); note.setMaxLines(4); note.setGravity(Gravity.TOP | Gravity.START); add(body, note, 8);
            note.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
                public void onTextChanged(CharSequence value, int start, int before, int count) {}
                public void afterTextChanged(android.text.Editable value) { RecordingNotes.save(MainActivity.this, file, value.toString()); }
            });
            MediaPlayer current = player;
            toggle.setOnClickListener(v -> { if (current.isPlaying()) { current.pause(); toggle.setText("Reproducir"); } else { current.start(); toggle.setText("Pausar"); } });
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar s, int progress, boolean user) { if (user) current.seekTo(progress); }
                public void onStartTrackingTouch(SeekBar s) {}
                public void onStopTrackingTouch(SeekBar s) {}
            });
            AlertDialog dialog = new AlertDialog.Builder(this).setTitle(file.getName().replaceFirst("\\.(wav|mp3)$", ""))
                .setView(body).setPositiveButton("Cerrar", null)
                .setNeutralButton("Compartir", (d,w) -> share(file))
                .setNegativeButton("Borrar", (d,w) -> confirmDelete(file)).create();
            Runnable progress = new Runnable() {
                @Override public void run() {
                    if (player != current) return;
                    seek.setProgress(current.getCurrentPosition());
                    time.setText(duration(current.getCurrentPosition()/1000) + " / " + duration(current.getDuration()/1000));
                    handler.postDelayed(this, 250);
                }
            };
            current.setOnCompletionListener(p -> { toggle.setText("Reproducir"); p.seekTo(0); });
            dialog.setOnDismissListener(d -> {
                RecordingNotes.save(this, file, note.getText().toString());
                listKey = "\u0000";
                handler.removeCallbacks(progress); releasePlayer();
                if (!isDestroyed() && !isFinishing()) refresh();
            });
            dialog.show();
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            current.start(); handler.post(progress);
        } catch (Exception e) { releasePlayer(); toast("No se pudo abrir la grabación: " + e.getMessage()); }
    }
    private void share(File file) {
        if (file.getName().endsWith(".mp3")) {
            shareUri(new Uri.Builder().scheme("content").authority("es.diego.llamadas.recordings").appendPath(file.getName()).build(), "audio/mpeg"); return;
        }
        new AlertDialog.Builder(this).setTitle("Compartir audio")
            .setItems(new String[]{"MP3 comprimido · aprox. " + sizeLabel(Math.max(0, file.length()-44)/16),
                "WAV original · " + sizeLabel(file.length())}, (dialog, selected) -> {
                if (selected == 0) prepareMp3(file);
                else shareUri(new Uri.Builder().scheme("content").authority("es.diego.llamadas.recordings").appendPath(file.getName()).build(), "audio/wav");
            }).setNegativeButton("Cancelar", null).show();
    }
    private String sizeLabel(long bytes) {
        return bytes < 1048576 ? Math.max(1, Math.round(bytes/1024d)) + " KB"
            : String.format(Locale.ROOT, "%.1f MB", bytes/1048576d);
    }
    private void prepareMp3(File source) {
        if (exporting) { toast("Ya se está preparando un MP3"); return; }
        exporting = true;
        AtomicBoolean cancelled = new AtomicBoolean(false); exportCancellation = cancelled;
        LinearLayout body = column(); body.setPadding(dp(24), dp(12), dp(24), dp(16));
        TextView detail = text("Creando una copia. El original se conserva.", 14, MUTED, false); add(body, detail, 12);
        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); progress.setMax(100); add(body, progress, 0);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Preparando MP3 · 0 %").setView(body).setCancelable(false)
            .setNegativeButton("Cancelar", (d,w) -> cancelled.set(true)).create();
        dialog.show();
        mp3Jobs.execute(() -> {
            File destination = null;
            try {
                File root = new File(getCacheDir(), "exports");
                if (!root.isDirectory() && !root.mkdirs()) throw new java.io.IOException("No se pudo crear la copia para compartir");
                pruneExports(root);
                String id = UUID.randomUUID().toString();
                File directory = new File(root, id);
                destination = new File(directory, source.getName().replaceFirst("\\.wav$", ".mp3"));
                File result = destination;
                Mp3Exporter.convert(source, result, percent -> handler.post(() -> {
                    if (!isDestroyed() && !isFinishing() && !cancelled.get()) {
                        progress.setProgress(percent); dialog.setTitle("Preparando MP3 · " + percent + " %");
                    }
                }), cancelled::get);
                handler.post(() -> {
                    exporting = false;
                    if (isDestroyed() || isFinishing() || cancelled.get()) { result.delete(); return; }
                    dialog.dismiss();
                    Uri uri = new Uri.Builder().scheme("content").authority("es.diego.llamadas.recordings")
                        .appendPath("exports").appendPath(id).appendPath(result.getName()).build();
                    shareUri(uri, "audio/mpeg");
                });
            } catch (Exception e) {
                if (destination != null && cancelled.get()) destination.delete();
                handler.post(() -> {
                    exporting = false;
                    if (!isDestroyed() && !isFinishing()) {
                        dialog.dismiss();
                        if (!cancelled.get()) new AlertDialog.Builder(this).setTitle("No se pudo crear el MP3")
                            .setMessage(e.getMessage()).setPositiveButton("Cerrar", null).show();
                    }
                });
            }
        });
    }
    private static void pruneExports(File root) {
        File[] directories = root.listFiles(); if (directories == null) return;
        long cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000;
        for (File directory : directories) {
            if (directory.lastModified() >= cutoff) continue;
            File[] files = directory.listFiles();
            if (files != null) for (File file : files) file.delete();
            directory.delete();
        }
    }
    private void shareUri(Uri uri, String mimeType) {
        Intent send = new Intent(Intent.ACTION_SEND).setType(mimeType).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri("Grabación", uri));
        startActivity(Intent.createChooser(send, "Compartir grabación"));
    }
    private void confirmDelete(File file) {
        new AlertDialog.Builder(this).setTitle("¿Borrar la grabación?").setMessage(file.getName())
            .setPositiveButton("Borrar", (d,w) -> {
                if (!file.delete()) toast("No se pudo borrar el archivo");
                else RecordingNotes.remove(this, file);
                listKey = "\u0000"; refresh();
            })
            .setNegativeButton("Cancelar", null).show();
    }
    private void releasePlayer() { if (player != null) { player.release(); player = null; } }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
    private String duration(long seconds) { return seconds >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60) : String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60); }
    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + .5f); }
    private LinearLayout.LayoutParams full() { return new LinearLayout.LayoutParams(-1, -2); }
    private LinearLayout column() { LinearLayout view = new LinearLayout(this); view.setOrientation(LinearLayout.VERTICAL); return view; }
    private LinearLayout card() { LinearLayout view = column(); view.setPadding(dp(22), dp(22), dp(22), dp(22)); view.setBackground(shape(CARD, 20)); return view; }
    private GradientDrawable shape(int color, int radius) { GradientDrawable shape = new GradientDrawable(); shape.setColor(color); shape.setCornerRadius(dp(radius)); return shape; }
    private TextView text(String value, int size, int color, boolean bold) { TextView view = new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(color); view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL)); view.setLineSpacing(dp(2), 1); return view; }
    private Button button(String label, boolean primary) {
        Button button = new Button(this); button.setText(label); button.setAllCaps(false); button.setTextSize(15);
        button.setTextColor(primary ? BG : WHITE); button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setBackground(shape(primary ? ACCENT : Color.rgb(43,47,48), 12)); button.setMinHeight(dp(52));
        button.setPadding(dp(12), dp(12), dp(12), dp(12)); return button;
    }
    private void add(LinearLayout parent, View child, int bottom) { LinearLayout.LayoutParams params = full(); params.bottomMargin = dp(bottom); parent.addView(child, params); }
    private final class Meter extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float level;
        Meter() { super(MainActivity.this); setContentDescription("Nivel de audio"); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            for (int i = 0; i < 12; i++) {
                float height = getHeight() * (.25f + .7f * (float)Math.abs(Math.sin(i * 1.3 + .8)));
                paint.setColor(i / 12f < Math.min(1, Math.sqrt(level) * 2) ? ACCENT : Color.rgb(61,67,68));
                float left = getWidth() * i / 12f;
                canvas.drawRoundRect(left, (getHeight()-height)/2, left + dp(4), (getHeight()+height)/2, dp(2), dp(2), paint);
            }
        }
    }
}
