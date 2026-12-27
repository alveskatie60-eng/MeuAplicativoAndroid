package com.deviantart.bulkdownloader;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.net.URL;
import java.util.*;

public class MainActivity extends Activity {
    private EditText links;
    private CheckBox permission;
    private TextView status, preview;
    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }
    private GradientDrawable bg(int color,int radius) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private TextView label(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD); return t;
    }
    private void space(LinearLayout p,View v,int top) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(top); p.addView(v,lp);
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);
        LinearLayout root=new LinearLayout(this); root.setOrientation(1);
        root.setPadding(dp(20),dp(24),dp(20),dp(24));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{Color.rgb(20,25,48),Color.rgb(55,38,88)}));
        scroll.addView(root);
        TextView brand=label("DA  /  LOTE",15,Color.rgb(193,174,255),true);
        brand.setGravity(Gravity.CENTER); space(root,brand,0);
        TextView title=label("DeviantArt Bulk Downloader",27,Color.WHITE,true);
        title.setGravity(Gravity.CENTER); space(root,title,12);
        TextView intro=label("Organize e baixe imagens em lote a partir de links diretos de arquivos que você tem autorização para salvar.",14,Color.rgb(220,220,239),false);
        intro.setGravity(Gravity.CENTER); space(root,intro,8);
        LinearLayout card=new LinearLayout(this); card.setOrientation(1); card.setPadding(dp(16),dp(16),dp(16),dp(16)); card.setBackground(bg(Color.WHITE,20)); space(root,card,24);
        space(card,label("1. Cole os links diretos das imagens",18,Color.rgb(30,35,58),true),0);
        TextView hint=label("Um link por linha. Aceita arquivos de imagem hospedados em wixmp.com ou deviantart.net. Links de páginas de publicação não são links diretos.",13,Color.rgb(91,97,119),false);
        space(card,hint,8);
        links=new EditText(this); links.setGravity(Gravity.TOP|Gravity.START); links.setMinLines(7); links.setTextSize(13);
        links.setHint("https://images-wixmp-....wixmp.com/...jpg\nhttps://....deviantart.net/...png");
        links.setPadding(dp(12),dp(12),dp(12),dp(12)); links.setBackground(bg(Color.rgb(244,245,250),12));
        space(card,links,12);
        Button validate=new Button(this); validate.setText("VALIDAR E MOSTRAR FILA"); validate.setAllCaps(false);
        space(card,validate,12);
        preview=label("Nenhum link validado.",13,Color.rgb(62,69,91),false); space(card,preview,10);
        permission=new CheckBox(this); permission.setText("Confirmo que tenho autorização para baixar estes arquivos e que respeitarei a licença e os direitos dos artistas.");
        permission.setTextColor(Color.rgb(43,48,67)); permission.setTextSize(13); space(card,permission,12);
        Button start=new Button(this); start.setText("INICIAR DOWNLOAD EM LOTE"); start.setAllCaps(false);
        start.setTextColor(Color.WHITE); start.setBackground(bg(Color.rgb(105,78,190),14)); space(card,start,12);
        status=label("Pronto para validar links.",13,Color.rgb(220,220,239),false); space(root,status,18);
        TextView note=label("Limites: o app não raspa galerias, não contorna autenticação, paywalls ou limites do DeviantArt. Não baixa conteúdo premium ou protegido. Use apenas URLs diretas e arquivos cuja licença ou autorização permita o download. Os downloads são realizados pelo gerenciador nativo do Android.",12,Color.rgb(202,199,221),false);
        space(root,note,16);
        validate.setOnClickListener(v -> validateLinks());
        start.setOnClickListener(v -> startDownloads());
        setContentView(scroll);
    }
    private ArrayList<String> parseLinks(boolean showErrors) {
        LinkedHashSet<String> unique=new LinkedHashSet<>();
        String[] lines=links.getText().toString().split("\\r?\\n");
        int invalid=0;
        for(String raw:lines) {
            String s=raw.trim(); if(s.isEmpty())continue;
            try {
                Uri u=Uri.parse(s); String scheme=u.getScheme(); String host=u.getHost();
                boolean https="https".equalsIgnoreCase(scheme);
                boolean allowed=host!=null && (host.equalsIgnoreCase("wixmp.com") || host.toLowerCase(Locale.ROOT).endsWith(".wixmp.com") ||
                    host.equalsIgnoreCase("deviantart.net") || host.toLowerCase(Locale.ROOT).endsWith(".deviantart.net"));
                String path=u.getPath()==null?"":u.getPath().toLowerCase(Locale.ROOT);
                boolean image=path.matches(".*\\.(jpg|jpeg|png|gif|webp|bmp)$");
                if(https && allowed && image) unique.add(u.toString()); else invalid++;
            } catch(Exception e) { invalid++; }
        }
        if(showErrors) {
            preview.setText("Links válidos: "+unique.size()+"\nInválidos ou não diretos: "+invalid+"\nLimite por lote: 100 arquivos.");
        }
        return new ArrayList<>(unique);
    }
    private void validateLinks() {
        ArrayList<String> list=parseLinks(true);
        if(list.isEmpty()) status.setText("Nenhum link direto elegível. Cole URLs HTTPS terminadas em JPG, PNG, GIF ou WEBP.");
        else if(list.size()>100) status.setText("O lote excede 100 arquivos. Divida em lotes menores.");
        else status.setText("Validação concluída. "+list.size()+" arquivo(s) na fila.");
    }
    private void startDownloads() {
        ArrayList<String> list=parseLinks(true);
        if(!permission.isChecked()) { status.setText("Confirme a autorização para baixar os arquivos."); return; }
        if(list.isEmpty() || list.size()>100) { status.setText("A fila precisa conter entre 1 e 100 links diretos válidos."); return; }
        DownloadManager dm=(DownloadManager)getSystemService(Context.DOWNLOAD_SERVICE);
        int ok=0,fail=0;
        for(String s:list) {
            try {
                Uri uri=Uri.parse(s);
                String name=uri.getLastPathSegment();
                if(name==null || name.trim().isEmpty()) name="deviantart-image-"+(ok+1)+".jpg";
                name=name.replaceAll("[^A-Za-z0-9._-]","_");
                DownloadManager.Request req=new DownloadManager.Request(uri);
                req.setTitle(name);
                req.setDescription("DeviantArt • download em lote");
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,"DeviantArtBulk/"+name);
                req.setAllowedOverMetered(true); req.setAllowedOverRoaming(false);
                dm.enqueue(req); ok++;
            } catch(Exception e) { fail++; }
        }
        status.setText("Fila enviada ao Android: "+ok+" download(s). Falhas ao enfileirar: "+fail+". Acompanhe as notificações e a pasta Downloads/DeviantArtBulk.");
    }
}
