package com.deviantart.bulkdownloader;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.view.Gravity;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

public class MainActivity extends Activity {
    private static final String REDIRECT="deviantartbulk://oauth/callback";
    private static final String KEY_ALIAS="DALoteTokenKey";
    private EditText clientId, username;
    private TextView status, gallery;
    private String verifier="", state="";
    private String accessToken="";
    private final ArrayList<String> ids=new ArrayList<>();
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable bg(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
    private TextView label(String s,int z,int c,boolean b){TextView t=new TextView(this);t.setText(s);t.setTextSize(z);t.setTextColor(c);if(b)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private void add(LinearLayout p,android.view.View v,int top){LinearLayout.LayoutParams x=new LinearLayout.LayoutParams(-1,-2);x.topMargin=dp(top);p.addView(v,x);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(18),dp(22),dp(18),dp(22));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{Color.rgb(20,25,48),Color.rgb(55,38,88)}));
        ScrollView sc=new ScrollView(this);sc.addView(root);
        TextView title=label("DA / LOTE",25,Color.WHITE,true);title.setGravity(Gravity.CENTER);add(root,title,0);
        TextView intro=label("Conecte sua conta DeviantArt para consultar galerias e preparar downloads permitidos.",14,Color.LTGRAY,false);intro.setGravity(Gravity.CENTER);add(root,intro,10);
        LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(15),dp(15),dp(15),dp(15));card.setBackground(bg(Color.WHITE,18));add(root,card,20);
        add(card,label("1. Configuração da aplicação DeviantArt",17,Color.DKGRAY,true),0);
        add(card,label("Registre um aplicativo do tipo Public/Mobile no portal de desenvolvedores DeviantArt. Cadastre exatamente este Redirect URI:",13,Color.DKGRAY,false),8);
        TextView redirect=label(REDIRECT,12,Color.rgb(90,65,155),true);add(card,redirect,6);
        clientId=new EditText(this);clientId.setSingleLine(true);clientId.setHint("Client ID da sua aplicação DeviantArt");add(card,clientId,10);
        Button login=new Button(this);login.setText("CONECTAR COM DEVIANTART");login.setAllCaps(false);add(card,login,10);
        add(card,label("2. Consultar uma galeria pública",17,Color.DKGRAY,true),18);
        username=new EditText(this);username.setSingleLine(true);username.setHint("Nome de usuário do artista");add(card,username,8);
        Button browse=new Button(this);browse.setText("CARREGAR GALERIA");browse.setAllCaps(false);add(card,browse,8);
        gallery=label("A galeria aparecerá aqui após a conexão.",13,Color.DKGRAY,false);add(card,gallery,12);
        Button download=new Button(this);download.setText("BAIXAR ITENS ELEGÍVEIS");download.setAllCaps(false);add(card,download,10);
        status=label("Aguardando configuração.",13,Color.LTGRAY,false);add(root,status,18);
        TextView legal=label("O login ocorre no site oficial. O app usa OAuth 2.1 com PKCE e não solicita sua senha. Só serão baixados arquivos que a API indicar como disponíveis. Conteúdo premium, bloqueado ou sem permissão será ignorado.",12,Color.LTGRAY,false);add(root,legal,14);
        login.setOnClickListener(v->beginLogin());
        browse.setOnClickListener(v->loadGallery());
        download.setOnClickListener(v->downloadSelected());
        setContentView(sc);
        handleIntent(getIntent());
        accessToken=decrypt(getPreferences(0).getString("token",""));
        if(!accessToken.isEmpty())status.setText("Sessão salva. Você pode consultar galerias.");
    }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);handleIntent(i);}
    private String b64(byte[] b){return Base64.encodeToString(b,Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING);}
    private void beginLogin(){
        String id=clientId.getText().toString().trim();
        if(id.isEmpty()){status.setText("Informe o Client ID criado no portal DeviantArt.");return;}
        try{
            SecureRandom random=new SecureRandom();byte[] v=new byte[32],s=new byte[24];random.nextBytes(v);random.nextBytes(s);
            verifier=b64(v);state=b64(s);
            MessageDigest sha=MessageDigest.getInstance("SHA-256");String challenge=b64(sha.digest(verifier.getBytes("US-ASCII")));
            getPreferences(0).edit().putString("client",id).putString("verifier",verifier).putString("state",state).apply();
            Uri auth=Uri.parse("https://www.deviantart.com/oauth2/authorize").buildUpon()
                .appendQueryParameter("response_type","code").appendQueryParameter("client_id",id)
                .appendQueryParameter("redirect_uri",REDIRECT).appendQueryParameter("scope","browse")
                .appendQueryParameter("state",state).appendQueryParameter("code_challenge",challenge)
                .appendQueryParameter("code_challenge_method","S256").build();
            startActivity(new Intent(Intent.ACTION_VIEW,auth));status.setText("Autorize o aplicativo no site oficial do DeviantArt.");
        }catch(Exception e){status.setText("Não foi possível iniciar OAuth: "+e.getMessage());}
    }
    private void handleIntent(Intent i){
        if(i==null||i.getData()==null||!REDIRECT.equals(i.getData().getScheme()+"://"+i.getData().getHost()+i.getData().getPath()))return;
        Uri u=i.getData();String returned=u.getQueryParameter("state");
        String expected=getPreferences(0).getString("state","");
        if(returned==null||!returned.equals(expected)){status.setText("Falha de segurança: state OAuth não confere.");return;}
        String code=u.getQueryParameter("code");
        if(code==null){status.setText("Autorização não concluída: "+u.getQueryParameter("error"));return;}
        String v=getPreferences(0).getString("verifier","");
        String id=getPreferences(0).getString("client","");
        status.setText("Autorização recebida. Trocando código por token…");
        new Thread(()->exchangeToken(code,v,id)).start();
    }
    private void exchangeToken(String code,String v,String id){
        try{
            String body="grant_type=authorization_code&client_id="+enc(id)+"&redirect_uri="+enc(REDIRECT)+"&code="+enc(code)+"&code_verifier="+enc(v);
            JSONObject json=post("https://www.deviantart.com/oauth2/token",body);
            String token=json.optString("access_token","");
            if(token.isEmpty())throw new Exception(json.optString("error_description","Resposta OAuth sem access_token."));
            String encrypted=encrypt(token);
            getPreferences(0).edit().putString("token",encrypted).remove("verifier").remove("state").apply();
            accessToken=token;runOnUiThread(()->status.setText("Conta DeviantArt conectada com segurança."));
        }catch(Exception e){runOnUiThread(()->status.setText("Falha ao conectar: "+e.getMessage()));}
    }
    private String enc(String s)throws Exception{return java.net.URLEncoder.encode(s,"UTF-8");}
    private JSONObject post(String url,String body)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setRequestMethod("POST");c.setConnectTimeout(20000);c.setReadTimeout(20000);
        c.setDoOutput(true);c.setRequestProperty("Content-Type","application/x-www-form-urlencoded");c.setRequestProperty("User-Agent","DALoteAndroid/0.2");
        try(OutputStream o=c.getOutputStream()){o.write(body.getBytes("UTF-8"));}
        return response(c);
    }
    private JSONObject get(String url)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(20000);c.setReadTimeout(20000);
        c.setRequestProperty("Authorization","Bearer "+accessToken);c.setRequestProperty("User-Agent","DALoteAndroid/0.2");c.setRequestProperty("Accept-Encoding","gzip");
        return response(c);
    }
    private JSONObject response(HttpURLConnection c)throws Exception{
        int code=c.getResponseCode();InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        try(InputStream x=in){while((n=x.read(buf))>0)out.write(buf,0,n);}
        String data=out.toString("UTF-8");if(code<200||code>=300)throw new Exception("HTTP "+code+": "+data);
        return new JSONObject(data);
    }
    private void loadGallery(){
        if(accessToken.isEmpty()){status.setText("Conecte sua conta primeiro.");return;}
        String user=username.getText().toString().trim();if(user.isEmpty()){status.setText("Informe o nome do artista.");return;}
        status.setText("Consultando galeria pela API oficial…");ids.clear();gallery.setText("");
        new Thread(()->{
            try{
                String url="https://www.deviantart.com/api/v1/oauth2/gallery/all?username="+enc(user)+"&limit=24";
                JSONObject result=get(url);JSONArray arr=result.optJSONArray("results");StringBuilder text=new StringBuilder();
                if(arr!=null)for(int i=0;i<arr.length();i++){
                    JSONObject d=arr.optJSONObject(i);if(d==null)continue;
                    String id=d.optString("deviationid","");String title=d.optString("title","Sem título");
                    boolean allowed=d.optBoolean("is_downloadable",false);
                    if(!id.isEmpty()&&allowed){ids.add(id);text.append("✓  ").append(title).append("\n");}
                    else text.append("—  ").append(title).append(" (sem download disponível)\n");
                }
                String shown=text.length()==0?"Nenhum item retornado.":text.toString();
                runOnUiThread(()->{gallery.setText(shown);status.setText("Consulta concluída. "+ids.size()+" item(ns) indicados como baixáveis.");});
            }catch(Exception e){runOnUiThread(()->status.setText("Erro ao consultar galeria: "+e.getMessage()));}
        }).start();
    }
    private void downloadSelected(){
        if(accessToken.isEmpty()||ids.isEmpty()){status.setText("Carregue uma galeria com itens baixáveis primeiro.");return;}
        ArrayList<String> queue=new ArrayList<>(ids);status.setText("Preparando "+queue.size()+" downloads permitidos…");
        new Thread(()->{
            int ok=0,skip=0;
            for(String id:queue)try{
                JSONObject file=get("https://www.deviantart.com/api/v1/oauth2/deviation/download/"+enc(id));
                String src=file.optString("src","");String name=file.optString("filename","deviation-"+id+".jpg");
                if(src.isEmpty()){skip++;continue;}
                DownloadManager dm=(DownloadManager)getSystemService(Context.DOWNLOAD_SERVICE);
                DownloadManager.Request req=new DownloadManager.Request(Uri.parse(src));req.setTitle(name);
                req.setDescription("DeviantArt • download autorizado");
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,"DeviantArtBulk/"+name);
                dm.enqueue(req);ok++;
            }catch(Exception e){skip++;}
            final int done=ok,ignored=skip;
            runOnUiThread(()->status.setText("Fila enviada: "+done+" arquivo(s). Ignorados/indisponíveis: "+ignored+". Consulte Downloads/DeviantArtBulk."));
        }).start();
    }
    private SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(KEY_ALIAS)){
            KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            kg.generateKey();
        }
        return (SecretKey)ks.getKey(KEY_ALIAS,null);
    }
    private String encrypt(String value)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());
        byte[] encrypted=c.doFinal(value.getBytes("UTF-8"));byte[] iv=c.getIV();
        byte[] all=new byte[iv.length+encrypted.length];System.arraycopy(iv,0,all,0,iv.length);System.arraycopy(encrypted,0,all,iv.length,encrypted.length);
        return Base64.encodeToString(all,Base64.NO_WRAP);
    }
    private String decrypt(String value){
        if(value==null||value.isEmpty())return "";
        try{byte[] all=Base64.decode(value,Base64.NO_WRAP);byte[] iv=Arrays.copyOfRange(all,0,12);byte[] data=Arrays.copyOfRange(all,12,all.length);
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,iv));return new String(c.doFinal(data),"UTF-8");
        }catch(Exception e){return "";}
    }
}
