package br.com.cameraaipro;

import android.app.*;
import android.content.*;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.content.ContentValues;
import android.provider.MediaStore;
import android.net.Uri;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ScreenRecordService extends Service {
    public static final String ACTION_START = "br.com.cameraaipro.SCREEN_START";
    public static final String ACTION_STOP = "br.com.cameraaipro.SCREEN_STOP";
    private MediaProjection projection;
    private VirtualDisplay display;
    private MediaRecorder recorder;
    private Uri outputUri;
    private ParcelFileDescriptor outputDescriptor;
    private boolean recording = false;
    private final MediaProjection.Callback projectionCallback = new MediaProjection.Callback() {
        @Override public void onStop() {
            stopRecording();
        }
    };

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopRecording();
            return START_NOT_STICKY;
        }
        if (intent == null || !ACTION_START.equals(intent.getAction())) return START_NOT_STICKY;
        createChannel();
        startForeground(71, new Notification.Builder(this, "screen_capture")
                .setContentTitle("Câmera AI Pro Studio")
                .setContentText("Gravação de tela em andamento")
                .setSmallIcon(android.R.drawable.presence_video_online)
                .setOngoing(true).build(),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        int resultCode = intent.getIntExtra("resultCode", Activity.RESULT_CANCELED);
        Intent data = intent.getParcelableExtra("data");
        if (data == null || resultCode != Activity.RESULT_OK) {
            stopRecording();
            return START_NOT_STICKY;
        }
        try {
            startRecording(resultCode, data);
        } catch (Exception e) {
            stopRecording();
        }
        return START_NOT_STICKY;
    }

    private void startRecording(int resultCode, Intent data) throws Exception {
        MediaProjectionManager manager = (MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
        projection = manager.getMediaProjection(resultCode, data);
        if (projection == null) throw new IllegalStateException("Permissão de captura inválida.");
        projection.registerCallback(projectionCallback, new Handler(Looper.getMainLooper()));

        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm = (WindowManager)getSystemService(WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(metrics);
        int width = metrics.widthPixels & ~1;
        int height = metrics.heightPixels & ~1;
        int density = metrics.densityDpi;

        String fileName = "Tela_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".mp4";
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
        values.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Camera AI Pro");
        if (Build.VERSION.SDK_INT >= 29) values.put(MediaStore.Video.Media.IS_PENDING, 1);
        outputUri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
        if (outputUri == null) throw new IllegalStateException("Não foi possível criar o arquivo de vídeo.");
        outputDescriptor = getContentResolver().openFileDescriptor(outputUri, "w");
        if (outputDescriptor == null) throw new IllegalStateException("Não foi possível abrir o arquivo de vídeo.");

        recorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setOutputFile(outputDescriptor.getFileDescriptor());
        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        recorder.setVideoEncodingBitRate(8_000_000);
        recorder.setVideoFrameRate(30);
        recorder.setVideoSize(width, height);
        recorder.prepare();

        display = projection.createVirtualDisplay("CameraAIProScreen", width, height, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, recorder.getSurface(), null, new Handler(Looper.getMainLooper()));
        recorder.start();
        recording = true;
    }

    private void stopRecording() {
        if (display != null) {
            display.release();
            display = null;
        }
        if (recording && recorder != null) {
            try { recorder.stop(); } catch (RuntimeException ignored) {}
        }
        recording = false;
        if (recorder != null) {
            try { recorder.reset(); } catch (Exception ignored) {}
            try { recorder.release(); } catch (Exception ignored) {}
            recorder = null;
        }
        if (projection != null) {
            try { projection.unregisterCallback(projectionCallback); } catch (Exception ignored) {}
            try { projection.stop(); } catch (Exception ignored) {}
            projection = null;
        }
        if (outputDescriptor != null) {
            try { outputDescriptor.close(); } catch (Exception ignored) {}
            outputDescriptor = null;
        }
        if (outputUri != null) {
            ContentValues done = new ContentValues();
            if (Build.VERSION.SDK_INT >= 29) done.put(MediaStore.Video.Media.IS_PENDING, 0);
            try { getContentResolver().update(outputUri, done, null, null); } catch (Exception ignored) {}
            outputUri = null;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel("screen_capture", "Gravação de tela", NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        }
    }

    @Override public void onDestroy() {
        if (recorder != null || projection != null || outputDescriptor != null) stopRecording();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}