package com.compilatudo.app;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class MainActivity extends Activity {
    private static final int PICK_ARCHIVE = 41;
    private LinearLayout results;
    private TextView status;
    private int filesFound = 0;
    private String latestReport = "";

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t;
    }
    private void addResult(String value) {
        TextView t = text(value, 14, Color.rgb(43,54,82), false);
        t.setPadding(dp(12),dp(10),dp(12),dp(10)); t.setBackground(shape(Color.rgb(241,244,252),12));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2); p.topMargin=dp(7); results.addView(t,p);
    }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this); root.setOrientation(1);
        root.setPadding(dp(20),dp(22),dp(20),dp(20));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{Color.rgb(16,23,42),Color.rgb(35,49,91)}));
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this); page.setOrientation(1);
        TextView logo = text("⌘",42,Color.rgb(132,153,255),true); logo.setGravity(Gravity.CENTER);
        page.addView(logo,new LinearLayout.LayoutParams(-1,dp(58)));
        TextView title = text("CompilaTudo",30,Color.WHITE,true); title.setGravity(Gravity.CENTER);
        page.addView(title);
        TextView sub = text("Importe. Analise. Prepare para compilar.",14,Color.rgb(190,202,231),false);
        sub.setGravity(Gravity.CENTER); LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2); sp.topMargin=dp(8); page.addView(sub,sp);
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(1); panel.setPadding(dp(17),dp(18),dp(17),dp(18)); panel.setBackground(shape(Color.WHITE,22));
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,-2); pp.topMargin=dp(25); page.addView(panel,pp);
        TextView heading=text("Seu projeto começa aqui",19,Color.rgb(28,39,67),true); panel.addView(heading);
        TextView desc=text("Selecione um arquivo ZIP com o código e as pastas do seu aplicativo ou jogo.",14,Color.rgb(90,101,126),false);
        LinearLayout.LayoutParams dp1=new LinearLayout.LayoutParams(-1,-2); dp1.topMargin=dp(8); panel.addView(desc,dp1);
        Button choose=new Button(this); choose.setText("SELECIONAR PROJETO ZIP"); choose.setTextColor(Color.WHITE); choose.setAllCaps(false); choose.setTextSize(14); choose.setBackground(shape(Color.rgb(83,109,254),14));
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(54)); bp.topMargin=dp(18); panel.addView(choose,bp);
        choose.setOnClickListener(v -> {
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/zip","application/x-zip-compressed","application/x-rar-compressed","application/vnd.rar","application/octet-stream"});
            startActivityForResult(i,PICK_ARCHIVE);
        });
        status=text("Nenhum projeto importado.",14,Color.rgb(190,202,231),false);
        LinearLayout.LayoutParams st=new LinearLayout.LayoutParams(-1,-2); st.topMargin=dp(18); page.addView(status,st);
        results=new LinearLayout(this); results.setOrientation(1);
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2); rp.topMargin=dp(10); page.addView(results,rp);
        TextView note=text("Nesta versão: importação e análise de ZIP. A compilação na nuvem está em desenvolvimento e ainda não está conectada ao app. O app nunca executa código importado automaticamente.",12,Color.rgb(170,184,216),false);
        LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2); np.topMargin=dp(18); page.addView(note,np);
        scroll.addView(page); root.addView(scroll,new LinearLayout.LayoutParams(-1,-1)); setContentView(root);
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=PICK_ARCHIVE || resultCode!=RESULT_OK || data==null || data.getData()==null) return;
        final Uri uri=data.getData();
        final String name=getName(uri);
        String lower=name.toLowerCase(Locale.ROOT);
        if(lower.endsWith(".rar")) {
            status.setText("RAR reconhecido: "+name+". A extração RAR ainda não está habilitada.");
            Toast.makeText(this,"Este formato ainda não é suportado.",Toast.LENGTH_LONG).show();
            return;
        }
        if(!lower.endsWith(".zip")) {
            status.setText("Formato não reconhecido. Selecione um arquivo .zip.");
            return;
        }
        results.removeAllViews();
        status.setText("Importando e analisando "+name+"…");
        new Thread(() -> {
            File dir=new File(getFilesDir(),"projects/"+System.currentTimeMillis());
            try {
                if(!dir.mkdirs() && !dir.isDirectory()) throw new IOException("Não foi possível criar a pasta do projeto.");
                int count=extractZip(uri,dir);
                runOnUiThread(() -> {
                    filesFound=count;
                    analyze(dir,name);
                });
            } catch(Exception e) {
                deleteTree(dir);
                final String message=e.getMessage()==null?"erro desconhecido":e.getMessage();
                runOnUiThread(() -> status.setText("Falha ao importar: "+message));
            }
        }).start();
    }
    private String getName(Uri uri) {
        String name="projeto.zip"; Cursor c=getContentResolver().query(uri,null,null,null,null);
        if(c!=null) { try { if(c.moveToFirst()) { int ix=c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if(ix>=0) name=c.getString(ix); } } finally { c.close(); } }
        return name;
    }
    private int extractZip(Uri uri,File root) throws IOException {
        byte[] buffer=new byte[8192]; long total=0; int entries=0; int extracted=0;
        InputStream raw=getContentResolver().openInputStream(uri);
        if(raw==null) throw new IOException("Arquivo vazio ou inacessível.");
        try(ZipInputStream zis=new ZipInputStream(new BufferedInputStream(raw))) {
            ZipEntry entry;
            while((entry=zis.getNextEntry())!=null) {
                if(++entries>10000) throw new IOException("Limite de 10.000 itens excedido.");
                File out=new File(root,entry.getName());
                String base=root.getCanonicalPath()+File.separator;
                if(!out.getCanonicalPath().startsWith(base)) throw new IOException("O ZIP contém um caminho inseguro.");
                if(entry.isDirectory()) {
                    if(!out.isDirectory() && !out.mkdirs()) throw new IOException("Não foi possível criar uma pasta do projeto.");
                    continue;
                }
                File parent=out.getParentFile();
                if(parent!=null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("Não foi possível criar uma pasta interna.");
                try(FileOutputStream fos=new FileOutputStream(out)) {
                    int n;
                    while((n=zis.read(buffer))!=-1) {
                        if(n==0) continue;
                        total+=n;
                        if(total>300L*1024L*1024L) throw new IOException("Projeto excede o limite de extração de 300 MB.");
                        fos.write(buffer,0,n);
                    }
                }
                extracted++;
            }
        }
        if(extracted==0) throw new IOException("O ZIP não contém arquivos.");
        return extracted;
    }
    private void deleteTree(File file) {
        if(file==null || !file.exists()) return;
        if(file.isDirectory()) {
            File[] children=file.listFiles();
            if(children!=null) for(File child:children) deleteTree(child);
        }
        file.delete();
    }
    private void analyze(File dir,String archive) {
        results.removeAllViews(); Set<String> langs=new TreeSet<>(); Set<String> builds=new TreeSet<>(); Set<String> engines=new TreeSet<>(); ArrayList<String> samples=new ArrayList<>();
        scan(dir,dir,langs,builds,engines,samples,0);
        status.setText("Importado: "+archive+" • "+filesFound+" arquivos analisados");
        boolean androidManifest=findNamedFile(dir,"AndroidManifest.xml",0);
        boolean gradleWrapper=findNamedFile(dir,"gradlew",0);
        boolean flutter=builds.contains("Flutter/Dart");
        boolean reactNative=builds.contains("Node.js/npm") && (findNamedFile(dir,"app.json",0) || findNamedFile(dir,"app.config.js",0) || findNamedFile(dir,"app.config.ts",0));
        boolean android=androidManifest && builds.contains("Gradle/Android");
        addResult("LINGUAGENS: "+(langs.isEmpty()?"Não identificadas":join(langs)));
        addResult("MOTORES / FRAMEWORKS: "+(engines.isEmpty()?"Não identificados":join(engines)));
        addResult("SISTEMAS DE BUILD: "+(builds.isEmpty()?"Nenhum manifesto conhecido":join(builds)));
        if(android) addResult("TIPO DE PROJETO: Android nativo (estrutura Android + Gradle).");
        else if(flutter) addResult("TIPO DE PROJETO: Flutter/Dart. A compilação Android exigirá Flutter SDK e Android SDK.");
        else if(reactNative) addResult("TIPO DE PROJETO: React Native/Expo provável. Confira package.json e scripts de build.");
        else if(builds.contains("Gradle/Android")) addResult("TIPO DE PROJETO: Gradle/JVM. AndroidManifest.xml não localizado.");
        if(gradleWrapper) addResult("GRADLE WRAPPER: encontrado. Será validado antes de qualquer execução.");
        if(android && !gradleWrapper) addResult("ATENÇÃO: Gradle Wrapper não encontrado; o executor precisará fornecer uma versão compatível.");
        addResult("PASTA PRIVADA: "+dir.getAbsolutePath());
        addResult("ARQUIVOS DE EXEMPLO: "+(samples.isEmpty()?"Nenhum":join(samples)));
        String recommendation = android ? "Próximo executor: Android Gradle (JDK 17 + Android SDK)." :
            flutter ? "Próximo executor: Flutter (Flutter SDK + Android SDK)." :
            reactNative ? "Próximo executor: Node.js + React Native/Expo + Android SDK." :
            "Próximo passo: identificar o executor compatível; este projeto ainda não pode ser compilado aqui.";
        addResult("RECOMENDAÇÃO: "+recommendation);
        addResult("SEGURANÇA: nenhum script, Gradle task ou código importado foi executado.");
        latestReport = "RELATÓRIO COMPILATUDO\\nProjeto: "+archive+"\\nArquivos extraídos: "+filesFound+
            "\\nLinguagens: "+joinOrNone(langs)+"\\nFrameworks: "+joinOrNone(engines)+
            "\\nSistemas de build: "+joinOrNone(builds)+"\\nAndroid nativo: "+android+
            "\\nFlutter: "+flutter+"\\nReact Native/Expo provável: "+reactNative+
            "\\nGradle Wrapper: "+gradleWrapper+"\\nPasta privada: "+dir.getAbsolutePath()+
            "\\nRecomendação: "+recommendation+"\\nNenhum código importado foi executado.";
        Button share=new Button(this); share.setText("COMPARTILHAR RELATÓRIO"); share.setAllCaps(false);
        share.setOnClickListener(v -> shareReport());
        LinearLayout.LayoutParams shareParams=new LinearLayout.LayoutParams(-1,dp(50)); shareParams.topMargin=dp(12);
        results.addView(share,shareParams);
    }
    private boolean findNamedFile(File dir,String target,int depth) {
        if(depth>16 || dir==null || !dir.isDirectory()) return false;
        File[] files=dir.listFiles();
        if(files==null) return false;
        for(File file:files) {
            if(file.isFile() && file.getName().equalsIgnoreCase(target)) return true;
            if(file.isDirectory() && findNamedFile(file,target,depth+1)) return true;
        }
        return false;
    }
    private String join(Collection<String> c) { StringBuilder b=new StringBuilder(); for(String s:c){if(b.length()>0)b.append(", ");b.append(s);} return b.toString(); }
    private String joinOrNone(Collection<String> c) { return c.isEmpty() ? "Não identificados" : join(c); }
    private void shareReport() {
        if(latestReport.isEmpty()) return;
        Intent send=new Intent(Intent.ACTION_SEND); send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT,"Relatório técnico - CompilaTudo");
        send.putExtra(Intent.EXTRA_TEXT,latestReport);
        startActivity(Intent.createChooser(send,"Compartilhar relatório"));
    }
    private void scan(File root,File dir,Set<String> langs,Set<String> builds,Set<String> engines,List<String> samples,int depth) {
        if(depth>16)return; File[] fs=dir.listFiles(); if(fs==null)return;
        for(File f:fs) {
            if(f.isDirectory()){ if(f.getName().equalsIgnoreCase("Assets") && new File(root,"ProjectSettings").exists()) engines.add("Unity"); scan(root,f,langs,builds,engines,samples,depth+1);continue;}
            String n=f.getName().toLowerCase(Locale.ROOT); String ext=n.contains(".")?n.substring(n.lastIndexOf('.')+1):"";
            if(samples.size()<8)samples.add(f.getName());
            if(Arrays.asList("java","kt","kts").contains(ext))langs.add(ext.equals("java")?"Java":ext.startsWith("kt")?"Kotlin":"");
            if(Arrays.asList("js","jsx","ts","tsx").contains(ext))langs.add("JavaScript/TypeScript");
            if(Arrays.asList("py","pyw").contains(ext))langs.add("Python");
            if(Arrays.asList("c","h").contains(ext))langs.add("C");
            if(Arrays.asList("cpp","cc","cxx","hpp").contains(ext))langs.add("C++");
            if(Arrays.asList("cs").contains(ext))langs.add("C#");
            if(Arrays.asList("go").contains(ext))langs.add("Go");
            if(Arrays.asList("rs").contains(ext))langs.add("Rust");
            if(Arrays.asList("rb").contains(ext))langs.add("Ruby");
            if(Arrays.asList("php").contains(ext))langs.add("PHP");
            if(Arrays.asList("swift").contains(ext))langs.add("Swift");
            if(Arrays.asList("dart").contains(ext))langs.add("Dart");
            if(Arrays.asList("lua").contains(ext))langs.add("Lua");
            if(Arrays.asList("html","css").contains(ext))langs.add("Web (HTML/CSS)");
            if(n.equals("project.godot")) engines.add("Godot Engine");
            if(n.endsWith(".csproj")||n.endsWith(".sln")) builds.add("C#/.NET");
            if(n.equals("export_presets.cfg") && new File(root,"project.godot").exists()) engines.add("Godot Engine");
            if(n.equals("build.gradle")||n.equals("build.gradle.kts")||n.equals("settings.gradle"))builds.add("Gradle/Android");
            if(n.equals("pom.xml"))builds.add("Maven");
            if(n.equals("package.json"))builds.add("Node.js/npm");
            if(n.equals("requirements.txt")||n.equals("pyproject.toml")||n.equals("setup.py"))builds.add("Python/pip");
            if(n.equals("cargo.toml"))builds.add("Rust/Cargo");
            if(n.equals("go.mod"))builds.add("Go Modules");
            if(n.equals("cmakelists.txt")||n.equals("makefile"))builds.add("C/C++ (CMake/Make)");
            if(n.equals("pubspec.yaml"))builds.add("Flutter/Dart");
            if(n.equals("composer.json"))builds.add("PHP/Composer");
        }
    }
}