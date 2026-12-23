package br.com.cameraaipro;

import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class EditorActivity extends ComponentActivity {
    private Uri source;
    private TextView fileLabel, state;
    private EditText startSeconds, endSeconds;
    private ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<String[]> picker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    source = uri;
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    fileLabel.setText("Vídeo selecionado: " + uri.getLastPathSegment());
                    long duration = getDuration(uri) / 1000;
                    endSeconds.setText(String.valueOf(Math.max(1, duration)));
                    state.setText("Duração aproximada: " + duration + " segundos. Defina o trecho para exportar.");
                }
            });

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 30, 24, 24);
        root.setBackgroundColor(0xFF101116);
        TextView title = new TextView(this);
        title.setText("EDITOR • CORTE DE VÍDEO");
        title.setTextColor(0xFFD6B66A);
        title.setTextSize(20);
        root.addView(title);
        fileLabel = label("Nenhum vídeo selecionado");
        root.addView(fileLabel);
        Button choose = button("ESCOLHER VÍDEO");
        choose.setOnClickListener(v -> picker.launch(new String[]{"video/*"}));
        root.addView(choose);
        root.addView(label("Início do corte (segundos)"));
        startSeconds = new EditText(this); startSeconds.setSingleLine(true); startSeconds.setInputType(2); startSeconds.setText("0"); root.addView(startSeconds);
        root.addView(label("Fim do corte (segundos)"));
        endSeconds = new EditText(this); endSeconds.setSingleLine(true); endSeconds.setInputType(2); root.addView(endSeconds);
        Button auto = button("EDIÇÃO AUTOMÁTICA INTELIGENTE");
        auto.setOnClickListener(v -> autoEdit());
        root.addView(auto);
        Button export = button("EXPORTAR TRECHO");
        export.setOnClickListener(v -> exportTrim());
        root.addView(export);
        state = label("Corte sem recodificação quando o formato permitir; mantém a qualidade original.");
        root.addView(state);
        setContentView(root);
    }

    private TextView label(String text) {
        TextView t = new TextView(this); t.setText(text); t.setTextColor(0xFFEAEAEA); t.setPadding(0, 14, 0, 10); return t;
    }
    private Button button(String text) {
        Button b = new Button(this); b.setText(text); b.setTextColor(0xFFFFFFFF);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF343640)); return b;
    }
    private long getDuration(Uri uri) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try { r.setDataSource(this, uri); return Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)); }
        catch (Exception e) { return 0; } finally { r.release(); }
    }


    // Análise local de movimento: escolhe automaticamente uma janela dinâmica.
    private void autoEdit() {
        if (source == null) { state.setText("Escolha um vídeo primeiro."); return; }
        state.setText("Analisando movimento localmente...");
        worker.execute(() -> {
            try {
                long[] range = findDynamicSegment(source);
                runOnUiThread(() -> {
                    startSeconds.setText(String.valueOf(range[0] / 1000000L));
                    endSeconds.setText(String.valueOf(range[1] / 1000000L));
                    state.setText("Trecho sugerido: " + range[0] / 1000000L + "s–" + range[1] / 1000000L + "s. Revise e toque em EXPORTAR TRECHO.");
                });
            } catch (Exception e) {
                runOnUiThread(() -> state.setText("Análise não concluída: " + e.getMessage()));
            }
        });
    }

    private long[] findDynamicSegment(Uri uri) throws Exception {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(this, uri);
            String raw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            long duration = raw == null ? 0 : Long.parseLong(raw);
            if (duration < 1500) throw new IllegalStateException("Vídeo muito curto.");
            long window = Math.min(12000, duration);
            ArrayList<Long> times = new ArrayList<>();
            ArrayList<Double> scores = new ArrayList<>();
            android.graphics.Bitmap previous = null;
            for (long t = 0; t < duration; t += 700) {
                android.graphics.Bitmap frame = retriever.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST);
                if (frame == null) continue;
                android.graphics.Bitmap small = android.graphics.Bitmap.createScaledBitmap(frame, 32, 32, true);
                if (frame != small) frame.recycle();
                double score = 0;
                if (previous != null) {
                    int[] p = new int[1024], q = new int[1024];
                    previous.getPixels(p, 0, 32, 0, 0, 32, 32);
                    small.getPixels(q, 0, 32, 0, 0, 32, 32);
                    long diff = 0;
                    for (int i = 0; i < 1024; i++) {
                        int x = (((p[i] >> 16) & 255) * 30 + ((p[i] >> 8) & 255) * 59 + (p[i] & 255) * 11) / 100;
                        int y = (((q[i] >> 16) & 255) * 30 + ((q[i] >> 8) & 255) * 59 + (q[i] & 255) * 11) / 100;
                        diff += Math.abs(x - y);
                    }
                    score = diff / (1024.0 * 255.0);
                    previous.recycle();
                }
                previous = small;
                times.add(t);
                scores.add(score);
            }
            if (previous != null) previous.recycle();
            long best = 0;
            double bestScore = -1;
            for (long start = 0; start + window <= duration; start += 700) {
                double sum = 0;
                int n = 0;
                for (int i = 0; i < times.size(); i++) {
                    if (times.get(i) >= start && times.get(i) < start + window) {
                        sum += scores.get(i);
                        n++;
                    }
                }
                double average = n == 0 ? 0 : sum / n;
                if (average > bestScore) { bestScore = average; best = start; }
            }
            return new long[]{best * 1000, (best + window) * 1000};
        } finally {
            retriever.release();
        }
    }

    private void exportTrim() {
        if (source == null) { state.setText("Escolha um vídeo primeiro."); return; }
        final long startUs, endUs;
        try { startUs = Long.parseLong(startSeconds.getText().toString()) * 1_000_000L;
              endUs = Long.parseLong(endSeconds.getText().toString()) * 1_000_000L; }
        catch (Exception e) { state.setText("Informe os segundos corretamente."); return; }
        if (startUs < 0 || endUs <= startUs) { state.setText("O fim precisa ser maior que o início."); return; }
        state.setText("Exportando trecho...");
        worker.execute(() -> {
            try { trim(startUs, endUs); runOnUiThread(() -> state.setText("Trecho exportado em Filmes/Camera AI Pro.")); }
            catch (Exception e) { runOnUiThread(() -> state.setText("Falha ao editar: " + e.getMessage())); }
        });
    }

    private void trim(long startUs, long endUs) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        ParcelFileDescriptor input = getContentResolver().openFileDescriptor(source, "r");
        if (input == null) throw new IllegalStateException("Não foi possível abrir o vídeo.");
        extractor.setDataSource(input.getFileDescriptor());
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, "Editado_" + System.currentTimeMillis() + ".mp4");
        values.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
        values.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Camera AI Pro");
        if (android.os.Build.VERSION.SDK_INT >= 29) values.put(MediaStore.Video.Media.IS_PENDING, 1);
        Uri outputUri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
        if (outputUri == null) throw new IllegalStateException("Não foi possível criar o arquivo de saída.");
        ParcelFileDescriptor output = getContentResolver().openFileDescriptor(outputUri, "w");
        if (output == null) throw new IllegalStateException("Não foi possível abrir o arquivo de saída.");
        MediaMuxer muxer = new MediaMuxer(output.getFileDescriptor(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        ArrayList<Integer> map = new ArrayList<>();
        for (int i=0; i<extractor.getTrackCount(); i++) {
            MediaFormat f = extractor.getTrackFormat(i);
            String mime = f.getString(MediaFormat.KEY_MIME);
            if (mime != null && (mime.startsWith("video/") || mime.startsWith("audio/"))) {
                extractor.selectTrack(i);
                map.add(muxer.addTrack(f));
            }
        }
        if (map.isEmpty()) throw new IllegalStateException("O arquivo não contém trilhas de áudio ou vídeo compatíveis.");
        muxer.start();
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
        ByteBuffer buffer = ByteBuffer.allocate(2 * 1024 * 1024);
        android.media.MediaCodec.BufferInfo info = new android.media.MediaCodec.BufferInfo();
        while (true) {
            int track = extractor.getSampleTrackIndex();
            if (track < 0) break;
            long time = extractor.getSampleTime();
            if (time < 0 || time > endUs) break;
            int mapIndex = 0;
            for (int i=0; i<track; i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && (mime.startsWith("video/") || mime.startsWith("audio/"))) mapIndex++;
            }
            buffer.clear();
            int size = extractor.readSampleData(buffer, 0);
            if (size < 0) break;
            info.set(0, size, Math.max(0, time - startUs), extractor.getSampleFlags());
            muxer.writeSampleData(map.get(mapIndex), buffer, info);
            extractor.advance();
        }
        muxer.stop(); muxer.release(); extractor.release(); input.close(); output.close();
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            ContentValues done = new ContentValues(); done.put(MediaStore.Video.Media.IS_PENDING, 0);
            getContentResolver().update(outputUri, done, null, null);
        }
    }

    @Override protected void onDestroy() { worker.shutdown(); super.onDestroy(); }
}
