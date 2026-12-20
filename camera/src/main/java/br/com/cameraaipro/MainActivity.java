package br.com.cameraaipro;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.MediaStoreOutputOptions;
import androidx.camera.video.PendingRecording;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends ComponentActivity {
    private PreviewView previewView;
    private ImageCapture imageCapture;
    private VideoCapture<Recorder> videoCapture;
    private Recording videoRecording;
    private MediaRecorder audioRecorder;
    private boolean audioRecording = false;
    private boolean screenRecording = false;
    private CameraSelector selector = CameraSelector.DEFAULT_BACK_CAMERA;
    private TextView status;
    private Button videoButton, screenButton, audioButton;
    private final int SCREEN_REQUEST = 6102;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildInterface();
        if (hasPermissions()) startCamera();
        else ActivityCompat.requestPermissions(this,
                new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, 41);
    }

    private boolean hasPermissions() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void buildInterface() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF090A0D);

        LinearLayout header = new LinearLayout(this);
        header.setPadding(16, 12, 16, 8);
        header.setGravity(Gravity.CENTER);
        TextView title = new TextView(this);
        title.setText("CAMERA AI PRO STUDIO");
        title.setTextColor(0xFFD6B66A);
        title.setTextSize(18);
        header.addView(title);
        root.addView(header);

        previewView = new PreviewView(this);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        root.addView(previewView, new LinearLayout.LayoutParams(-1, 0, 1f));

        status = new TextView(this);
        status.setText("Preparando câmera...");
        status.setTextColor(0xFFEDEDED);
        status.setTextSize(12);
        status.setGravity(Gravity.CENTER);
        status.setPadding(8, 8, 8, 8);
        root.addView(status);

        LinearLayout row1 = new LinearLayout(this);
        row1.setGravity(Gravity.CENTER);
        videoButton = addButton(row1, "GRAVAR VÍDEO", v -> toggleVideo());
        addButton(row1, "FOTO", v -> takePhoto());
        addButton(row1, "VIRAR", v -> {
            if (videoRecording != null) return;
            selector = selector == CameraSelector.DEFAULT_BACK_CAMERA
                    ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA;
            startCamera();
        });
        root.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setGravity(Gravity.CENTER);
        screenButton = addButton(row2, "TELA + CÂMERA", v -> toggleScreenRecording());
        audioButton = addButton(row2, "GRAVAR ÁUDIO", v -> toggleAudioRecording());
        addButton(row2, "GALERIA", v -> openLibrary());
        root.addView(row2);

        LinearLayout row3 = new LinearLayout(this);
        row3.setGravity(Gravity.CENTER);
        addButton(row3, "ESTÚDIO DE VOZ", v -> showAudioStudio());
        addButton(row3, "EDITOR", v -> openEditor());
        addButton(row3, "BELEZA IA", v -> Toast.makeText(this,
                "O processamento de beleza IA será adicionado na próxima etapa.", Toast.LENGTH_LONG).show());
        root.addView(row3);
        setContentView(root);
    }

    private Button addButton(LinearLayout row, String label, android.view.View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(10);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF292B31));
        b.setOnClickListener(action);
        row.addView(b, new LinearLayout.LayoutParams(0, 52, 1f));
        return b;
    }

    private void startCamera() {
        final var future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build();
                Recorder recorder = new Recorder.Builder()
                        .setQualitySelector(QualitySelector.fromOrderedList(
                                Arrays.asList(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD),
                                QualitySelector.FALLBACK_STRATEGY_LOWER_QUALITY)).build();
                videoCapture = VideoCapture.withOutput(recorder);
                provider.unbindAll();
                provider.bindToLifecycle(this, selector, preview, imageCapture, videoCapture);
                status.setText(selector == CameraSelector.DEFAULT_BACK_CAMERA
                        ? "CÂMERA TRASEIRA • resolução máxima compatível"
                        : "CÂMERA FRONTAL • selfie e vídeo");
            } catch (Exception e) {
                status.setText("Erro ao iniciar câmera: " + e.getMessage());
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private String stamp() { return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()); }

    private void takePhoto() {
        if (imageCapture == null) return;
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, "CameraAI_" + stamp());
        values.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Camera AI Pro");
        ImageCapture.OutputFileOptions options = new ImageCapture.OutputFileOptions.Builder(
                getContentResolver(), MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values).build();
        imageCapture.takePicture(options, ContextCompat.getMainExecutor(this), new ImageCapture.OnImageSavedCallback() {
            @Override public void onImageSaved(ImageCapture.OutputFileResults result) {
                status.setText("Foto salva na galeria.");
            }
            @Override public void onError(ImageCaptureException error) {
                status.setText("Falha ao fotografar: " + error.getMessage());
            }
        });
    }

    private void toggleVideo() {
        if (videoCapture == null) return;
        if (videoRecording != null) {
            videoRecording.stop();
            videoRecording = null;
            videoButton.setText("GRAVAR VÍDEO");
            return;
        }
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, "CameraAI_" + stamp());
        values.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
        values.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Camera AI Pro");
        MediaStoreOutputOptions output = new MediaStoreOutputOptions.Builder(
                getContentResolver(), MediaStore.Video.Media.EXTERNAL_CONTENT_URI).setContentValues(values).build();
        PendingRecording pending = videoCapture.getOutput().prepareRecording(this, output);
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            pending = pending.withAudioEnabled();
        videoRecording = pending.start(ContextCompat.getMainExecutor(this), event -> {
            if (event instanceof VideoRecordEvent.Start) {
                videoButton.setText("PARAR VÍDEO");
                status.setText("Gravando vídeo com áudio.");
            } else if (event instanceof VideoRecordEvent.Finalize) {
                videoRecording = null;
                videoButton.setText("GRAVAR VÍDEO");
                status.setText("Vídeo salvo na galeria.");
            }
        });
    }

    private void toggleScreenRecording() {
        if (screenRecording) {
            Intent stop = new Intent(this, ScreenRecordService.class).setAction(ScreenRecordService.ACTION_STOP);
            startService(stop);
            screenRecording = false;
            screenButton.setText("TELA + CÂMERA");
            status.setText("Gravação de tela finalizada. Arquivo na pasta privada do app.");
            return;
        }
        MediaProjectionManager manager = (MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(manager.createScreenCaptureIntent(), SCREEN_REQUEST);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == SCREEN_REQUEST && resultCode == Activity.RESULT_OK && data != null) {
            Intent start = new Intent(this, ScreenRecordService.class);
            start.setAction(ScreenRecordService.ACTION_START);
            start.putExtra("resultCode", resultCode);
            start.putExtra("data", data);
            ContextCompat.startForegroundService(this, start);
            screenRecording = true;
            screenButton.setText("PARAR TELA");
            status.setText("Gravando tela e a prévia da câmera. O Android exibirá o indicador de captura.");
        }
    }

    private Uri audioUri;
    private ParcelFileDescriptor audioDescriptor;
    private void toggleAudioRecording() {
        try {
            if (audioRecording) {
                audioRecorder.stop();
                audioRecorder.reset();
                audioRecorder.release();
                audioRecorder = null;
                if (audioDescriptor != null) { audioDescriptor.close(); audioDescriptor = null; }
                if (audioUri != null) {
                    ContentValues done = new ContentValues();
                    if (android.os.Build.VERSION.SDK_INT >= 29) done.put(MediaStore.Audio.Media.IS_PENDING, 0);
                    getContentResolver().update(audioUri, done, null, null);
                    audioUri = null;
                }
                audioRecording = false;
                audioButton.setText("GRAVAR ÁUDIO");
                status.setText("Áudio salvo em Música/Camera AI Pro.");
                return;
            }
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, "Voz_" + stamp() + ".m4a");
            values.put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4");
            values.put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/Camera AI Pro");
            if (android.os.Build.VERSION.SDK_INT >= 29) values.put(MediaStore.Audio.Media.IS_PENDING, 1);
            audioUri = getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values);
            if (audioUri == null) throw new IllegalStateException("Não foi possível criar o arquivo de áudio.");
            audioDescriptor = getContentResolver().openFileDescriptor(audioUri, "w");
            if (audioDescriptor == null) throw new IllegalStateException("Não foi possível abrir o arquivo de áudio.");
            audioRecorder = new MediaRecorder();
            audioRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            audioRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            audioRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            audioRecorder.setAudioEncodingBitRate(192000);
            audioRecorder.setAudioSamplingRate(48000);
            audioRecorder.setOutputFile(audioDescriptor.getFileDescriptor());
            audioRecorder.prepare();
            audioRecorder.start();
            audioRecording = true;
            audioButton.setText("PARAR ÁUDIO");
            status.setText("Gravando áudio em AAC 48 kHz.");
        } catch (Exception e) {
            audioRecording = false;
            status.setText("Não foi possível gravar áudio: " + e.getMessage());
            if (audioRecorder != null) { try { audioRecorder.release(); } catch (Exception ignored) {} audioRecorder = null; }
        }
    }

    private void showAudioStudio() {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Estúdio de voz")
                .setMessage("Gravação de voz AAC 48 kHz / 192 kbps disponível. Auto-Tune por escala, correção de pitch, reverb, compressor e monitoramento serão implementados como processamento DSP dedicado; ainda não estão ativos nesta versão.")
                .setPositiveButton("OK", null).show();
    }

    private void openLibrary() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivity(i);
    }

    private void openEditor() {
        startActivity(new Intent(this, EditorActivity.class));
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 41 && hasPermissions()) startCamera();
        else Toast.makeText(this, "Autorize câmera e microfone para usar o estúdio.", Toast.LENGTH_LONG).show();
    }

    @Override protected void onDestroy() {
        if (videoRecording != null) videoRecording.stop();
        if (audioRecording && audioRecorder != null) {
            try { audioRecorder.stop(); } catch (Exception ignored) {}
            audioRecorder.release();
        }
        if (screenRecording) startService(new Intent(this, ScreenRecordService.class).setAction(ScreenRecordService.ACTION_STOP));
        super.onDestroy();
    }
}
