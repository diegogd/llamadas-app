package es.diego.llamadas;
import android.os.ParcelFileDescriptor;
interface ICallRecorder {
    String status();
    void enableCallMonitoring();
    void start(in ParcelFileDescriptor output);
    void stop();
    void destroy();
}
