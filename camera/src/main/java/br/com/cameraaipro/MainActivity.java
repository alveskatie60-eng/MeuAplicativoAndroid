package br.com.cameraaipro;

import android.Manifest;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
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

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends ComponentActivity {
    private PreviewView previewView;
    private ImageCapture imageCapture;
    private VideoCapture<Recorder> videoCapture;
    private Recording recording;
    private CameraSelector selector = CameraSelector.DEFAULT_BACK_CAMERA;
    private ExecutorService cameraExecutor;
    private Button recordButton;
    private TextView modeLabel;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        cameraExecutor = Executors.newSingleThreadExecutor();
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
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF090A0D);
        previewView = new PreviewView(this);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        root.addView(previewView, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(24, 24, 24, 28);
        panel.setBackgroundColor(0xCC090A0D);
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        root.addView(panel, pp);

        TextView brand = new TextView(this);
        brand.setText("CÂMERA AI PRO");
        brand.setTextColor(0xFFD6B66A);
        brand.setTextSize(18);
        brand.setGravity(Gravity.CENTER);
        panel.addView(brand);

        modeLabel = new TextView(this);
        modeLabel.setText("FOTO  •  QUALIDADE MÁXIMA DISPONÍVEL");
        modeLabel.setTextColor(0xFFFFFFFF);
        modeLabel.setGravity(Gravity.CENTER);
        modeLabel.setPadding(0, 12, 0, 16);
        panel.addView(modeLabel);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        panel.addView(controls);

        Button photo = makeButton("FOTO");
        photo.setOnClickListener(v -> takePhoto());
        controls.addView(photo, weighted());

        recordButton = makeButton("VÍDEO");
        recordButton.setOnClickListener(v -> toggleVideo());
        controls.addView(recordButton, weighted());

        Button flip = makeButton("GIRAR");
        flip.setOnClickListener(v -> {
            if (recording != null) return;
            selector = selector == CameraSelector.DEFAULT_BACK_CAMERA
                    ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA;
            startCamera();
        });
        controls.addView(flip, weighted());

        TextView audio = new TextView(this);
        audio.setText("ESTÚDIO DE VOZ • Auto-Tune, tonalidade, reverb e redução de ruído: módulo em desenvolvimento");
        audio.setTextColor(0xFFE7D7B0);
        audio.setTextSize(12);
        audio.setGravity(Gravity.CENTER);
        audio.setPadding(8, 18, 8, 0);
        panel.addView(audio);
        setContentView(root);
    }

    private LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, 54, 1f);
    }

    private Button makeButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(12);
        b.setAllCaps(false);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF292B31));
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
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .build();

                Recorder recorder = new Recorder.Builder()
                        .setQualitySelector(QualitySelector.fromOrderedList(
                                java.util.Arrays.asList(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD),
                                QualitySelector.FALLBACK_STRATEGY_LOWER))
                        .build();
                videoCapture = VideoCapture.withOutput(recorder);

                provider.unbindAll();
                provider.bindToLifecycle(this, selector, preview, imageCapture, videoCapture);
                modeLabel.setText(selector == CameraSelector.DEFAULT_BACK_CAMERA
                        ? "CÂMERA TRASEIRA • FOTO / VÍDEO" : "CÂMERA FRONTAL • SELFIE / VÍDEO");
            } catch (Exception e) {
                Toast.makeText(this, "Não foi possível iniciar a câmera: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void takePhoto() {
        if (imageCapture == null) return;
        String name = "CameraAI_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Camera AI Pro");
        ImageCapture.OutputFileOptions options = new ImageCapture.OutputFileOptions.Builder(
                getContentResolver(), MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values).build();
        imageCapture.takePicture(options, ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageSavedCallback() {
                    @Override public void onImageSaved(ImageCapture.OutputFileResults result) {
                        Toast.makeText(MainActivity.this, "Foto salva na galeria.", Toast.LENGTH_SHORT).show();
                    }
                    @Override public void onError(ImageCaptureException error) {
                        Toast.makeText(MainActivity.this, "Erro ao fotografar: " + error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void toggleVideo() {
        if (videoCapture == null) return;
        if (recording != null) {
            recording.stop();
            recording = null;
            recordButton.setText("VÍDEO");
            return;
        }
        String name = "CameraAI_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
        values.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Camera AI Pro");
        MediaStoreOutputOptions output = new MediaStoreOutputOptions.Builder(
                getContentResolver(), MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
                .setContentValues(values).build();
        PendingRecording pending = videoCapture.getOutput().prepareRecording(this, output);
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            pending = pending.withAudioEnabled();
        recording = pending.start(ContextCompat.getMainExecutor(this), event -> {
            if (event instanceof VideoRecordEvent.Start) {
                recordButton.setText("PARAR");
                Toast.makeText(this, "Gravando vídeo.", Toast.LENGTH_SHORT).show();
            } else if (event instanceof VideoRecordEvent.Finalize) {
                recording = null;
                recordButton.setText("VÍDEO");
                Toast.makeText(this, "Vídeo salvo na galeria.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 41 && hasPermissions()) startCamera();
        else Toast.makeText(this, "Autorize câmera e microfone para usar o aplicativo.", Toast.LENGTH_LONG).show();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (recording != null) recording.stop();
        cameraExecutor.shutdown();
    }
}
