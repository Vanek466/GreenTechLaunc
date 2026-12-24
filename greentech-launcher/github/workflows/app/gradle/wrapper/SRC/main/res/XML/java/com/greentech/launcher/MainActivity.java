package com.greentech.launcher;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.ValueCallback;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class MainActivity extends AppCompatActivity {

    private static final String FILE_PROVIDER_AUTH = "com.greentech.launcher.provider";
    private static final String OBB_DEST =
            "/storage/emulated/0/Android/obb/com.rockstargames.gtasa/main.210.com.rockstargames.gtasa.obb";
    private static final String OBB_TARGET_DIR =
            "/storage/emulated/0/Android/obb/com.rockstargames.gtasa/";
    private static final String CR_MAP_PATH =
            "/storage/emulated/0/Android/data/com.crmp.mobile/files/CRMP/";
    private static final String[] GAME_PKGS = {
            "com.crmp.mobile", "com.crmp.android", "com.rockstargames.gtasa"
    };
    private static final String SERVER_IP = "185.169.134.3";
    private static final int SERVER_PORT = 7777;
    private static final String BASE_URL = "https://ВАШ_СЕРВЕР/files/";
    private static final String MANIFEST_URL = BASE_URL + "version.json";
    private static final long MAX_LOG_SIZE = 512 * 1024;
    private static final int LOG_TAIL_CHARS = 20000;

    private WebView webView;
    private volatile boolean cancelFlag = false;
    private File downloadDir;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        downloadDir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (downloadDir == null) downloadDir = getFilesDir();
        if (!downloadDir.exists()) downloadDir.mkdirs();

        requestStoragePermissions();
        logToFile("=== App start, SDK " + Build.VERSION.SDK_INT + " ===");

        webView = new WebView(this);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowContentAccess(true);

        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new Bridge(), "AndroidLauncher");
        setContentView(webView);

        webView.loadDataWithBaseURL("file:///android_asset/", buildHtml(),
                "text/html", "UTF-8", null);
    }

    private void requestStoragePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                } catch (Exception e) {
                    startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                }
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                }, 100);
            }
        }
    }

    // ===================== LOG =====================
    private synchronized void logToFile(String msg) {
        try {
            File logFile = new File(downloadDir, "launcher.log");
            if (logFile.exists() && logFile.length() > MAX_LOG_SIZE) {
                File old = new File(downloadDir, "launcher.old.log");
                if (old.exists()) old.delete();
                logFile.renameTo(old);
                logFile = new File(downloadDir, "launcher.log");
            }
            String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            FileWriter fw = new FileWriter(logFile, true);
            fw.write(ts + " | " + msg + "\n");
            fw.close();
        } catch (Exception ignored) {}
    }

    // ===================== HTML/JS =====================
    private String buildHtml() {
        String filesJson =
                "[{n:'gtasa.apk',u:'" + BASE_URL + "gtasa.apk',t:'apk',pkg:'com.rockstargames.gtasa'}," +
                "{n:'main.obb',u:'" + BASE_URL + "main.obb',t:'obb'}," +
                "{n:'crmp.apk',u:'" + BASE_URL + "crmp.apk',t:'apk',pkg:'com.crmp.mobile'}," +
                "{n:'cr_map.zip',u:'" + BASE_URL + "cr_map.zip',t:'zip'}]";

        return "<!DOCTYPE html><html lang='ru'><head><meta charset='UTF-8'>" +
                "<meta name='viewport' content='width=device-width,initial-scale=1.0,user-scalable=no'>" +
                "<style>" +
                "*{box-sizing:border-box;margin:0;padding:0;font-family:Roboto,sans-serif}" +
                "body{background:#0b0f0c;color:#e0eee4;display:flex;justify-content:center;align-items:center;min-height:100vh;padding:16px}" +
                ".box{width:100%;max-width:440px;background:#111a14;border:1px solid #1f3325;border-radius:12px;padding:20px}" +
                "h1{color:#2ecc71;font-size:22px;margin-bottom:4px;text-align:center}" +
                ".sub{color:#7a9482;font-size:12px;text-align:center;margin-bottom:16px}" +
                "label{font-size:11px;color:#6f8f7a;display:block;margin-bottom:4px;text-transform:uppercase}" +
                "input{width:100%;background:#131d16;border:1px solid #233b2b;color:#fff;padding:10px;border-radius:6px;margin-bottom:12px;font-size:14px}" +
                "button{width:100%;padding:12px;border:none;border-radius:6px;font-weight:700;font-size:14px;background:#2ecc71;color:#08100b;cursor:pointer}" +
                "button:disabled{opacity:.5}" +
                ".btn-sec{background:#1d2e22;color:#cde6d5;border:1px solid #2e4d38;margin-top:8px}" +
                ".pbar{width:100%;height:8px;background:#1b2b20;border-radius:4px;overflow:hidden;margin:14px 0 8px}" +
                ".pfill{height:100%;width:0%;background:#2ecc71;transition:width .15s linear}" +
                ".meta{display:flex;justify-content:space-between;font-size:12px;color:#9bb8a4;margin-bottom:10px}" +
                ".status{font-size:12px;color:#9ab5a3;text-align:center;min-height:18px}" +
                ".dot{display:inline-block;width:8px;height:8px;border-radius:50%;margin-right:6px;background:#555}" +
                ".dot.ok{background:#2ecc71}.dot.bad{background:#e74c3c}.dot.warn{background:#f1c40f}" +
                ".ver{font-size:10px;color:#4d6b58;text-align:center;margin-top:6px}" +
                ".modal{display:none;position:fixed;inset:0;background:rgba(0,0,0,.85);padding:16px;overflow:auto;z-index:999}" +
                ".modal-inner{background:#111a14;border:1px solid #2ecc71;border-radius:8px;padding:12px;max-width:640px;margin:0 auto}" +
                ".modal-head{display:flex;justify-content:space-between;align-items:center;margin-bottom:8px}" +
                ".modal-head span{color:#2ecc71;font-weight:bold;font-size:14px}" +
                ".modal-close{width:auto;padding:4px 12px;background:#1d2e22;color:#fff;font-size:14px}" +
                "pre{font-size:10px;color:#9ab5a3;white-space:pre-wrap;word-break:break-all;background:#0b0f0c;padding:8px;border-radius:4px;max-height:75vh;overflow:auto;line-height:1.4}" +
                "</style></head><body><div class='box'>" +
                "<h1>GREENTECH RP</h1>" +
                "<div class='sub'><span id='sdot' class='dot'></span>" +
                "Сервер: " + SERVER_IP + ":" + SERVER_PORT + " <span id='sping'></span></div>" +
                "<label>Никнейм</label><input id='nick' value='' maxlength='24' oninput='saveNick()'>" +
                "<button id='playBtn' onclick='start()'>ИГРАТЬ</button>" +
                "<button class='btn-sec' onclick='cancel()'>ОТМЕНА</button>" +
                "<div class='pbar'><div class='pfill' id='pf'></div></div>" +
                "<div class='meta'><span id='dtxt'>0 Б / 0 Б</span><span id='ptxt'>0%</span><span id='spd'>0 Б/с</span></div>" +
                "<div class='status' id='st'>Проверка обновлений...</div>" +
                "<div class='ver' id='ver'>—</div>" +
                "<button class='btn-sec' onclick='showLog()'>ПОКАЗАТЬ ЛОГ</button>" +
                "</div>" +
                "<div class='modal' id='logModal'><div class='modal-inner'>" +
                "<div class='modal-head'><span>ЛОГ</span>" +
                "<button class='modal-close' onclick='hideLog()'>✕</button></div>" +
                "<pre id='logContent'></pre></div></div>" +
                "<script>" +
                "const FILES=" + filesJson + ";" +
                "const retried={};" +
                "let MANIFEST={},idx=0,lastB=0,lastT=0,running=false,canceled=false;" +
                "const $=id=>document.getElementById(id);" +
                "function fmt(b){if(b<1024)return b+' Б';if(b<1048576)return (b/1024).toFixed(1)+' КБ';if(b<1073741824)return (b/1048576).toFixed(1)+' МБ';return (b/1073741824).toFixed(2)+' ГБ';}" +
                "function setStatus(t,c){const s=$('st');s.textContent=t;s.style.color=c==='ok'?'#2ecc71':c==='bad'?'#e74c3c':c==='warn'?'#f1c40f':'#9ab5a3';}" +
                "function setBar(p){$('pf').style.width=Math.max(0,Math.min(100,p))+'%';$('ptxt').textContent=Math.round(p)+'%';}" +
                "function setDot(c){$('sdot').className='dot '+(c||'');}" +
                "function saveNick(){try{AndroidLauncher.setNick($('nick').value);}catch(e){}}" +
                "function loadNick(){try{$('nick').value=AndroidLauncher.getNick()||'Player_GT';}catch(e){}}" +
                "function showLog(){try{$('logContent').textContent=AndroidLauncher.getLog();}catch(e){$('logContent').textContent='(ошибка: '+e+')';}$('logModal').style.display='block';}" +
                "function hideLog(){$('logModal').style.display='none';}" +
                "function ping(){try{AndroidLauncher.pingServer(function(r){try{const j=JSON.parse(r);setDot(j.ok?'ok':'bad');$('sping').textContent=j.ok?' ('+j.ms+' мс)':' (offline)';}catch(e){}});}catch(e){}}" +
                "function fetchManifest(cb){setStatus('Проверка обновлений...');AndroidLauncher.fetchManifest(function(r){try{const j=JSON.parse(r);if(j.error){MANIFEST={};setStatus('Манифест недоступен','warn');}else{MANIFEST=j;setStatus('Список версий получен','ok');}}catch(e){MANIFEST={};setStatus('Манифест: '+e,'warn');}if(cb)cb();});}" +
                "function isDone(f){try{if(f.t==='apk')return AndroidLauncher.isPackageInstalled(f.pkg);if(f.t==='obb')return AndroidLauncher.obbExists();if(f.t==='zip')return AndroidLauncher.crmpMapExists();}catch(e){}return false;}" +
                "function start(){if(running)return;canceled=false;running=true;$('playBtn').disabled=true;idx=0;setStatus('Проверка клиента...');if(!Object.keys(MANIFEST).length){fetchManifest(next);}else next();}" +
                "function cancel(){canceled=true;AndroidLauncher.cancel();setStatus('Отмена...','warn');setTimeout(()=>{running=false;$('playBtn').disabled=false;},800);}" +
                "function next(){" +
                "if(canceled){running=false;$('playBtn').disabled=false;setStatus('Отменено','warn');return;}" +
                "if(idx>=FILES.length){finish();return;}" +
                "const f=FILES[idx];" +
                "const info=MANIFEST[f.n]||{};" +
                "const remoteV=info.v||'';" +
                "const local=AndroidLauncher.getLocalVersion(f.n);" +
                "const done=isDone(f);" +
                "const exists=AndroidLauncher.fileExists(f.n);" +
                "$('ver').textContent=f.n+' | лок: '+(local||'—')+' | серв: '+(remoteV||'—');" +
                "if(done&&(!remoteV||local===remoteV)){setStatus(f.n+' актуален','ok');setBar(100);idx++;setTimeout(next,200);return;}" +
                "if(remoteV&&local&&local!==remoteV){setStatus('Обновление '+f.n+': '+local+' → '+remoteV,'warn');}" +
                "if(exists&&remoteV&&local===remoteV){setStatus(f.n+' уже скачан, применяю...','ok');setBar(100);placeOrInstall(f);return;}" +
                "if(exists&&!remoteV){setStatus(f.n+' уже скачан, применяю...','ok');setBar(100);placeOrInstall(f);return;}" +
                "if(exists&&remoteV&&local!==remoteV){AndroidLauncher.deleteDownload(f.n);delete retried[f.n];}" +
                "download(f);" +
                "}" +
                "function download(f){" +
                "setStatus('Скачивание '+f.n+'...');lastB=0;lastT=Date.now();" +
                "AndroidLauncher.download(f.u,f.n,function(r){try{" +
                "  const j=JSON.parse(r);" +
                "  if(j.p==='progress'){" +
                "    const p=j.t>0?(j.g/j.t*100):0;setBar(p);" +
                "    $('dtxt').textContent=fmt(j.g)+' / '+(j.t>0?fmt(j.t):'?');" +
                "    const now=Date.now();if(now-lastT>300){const sp=(j.g-lastB)/((now-lastT)/1000);$('spd').textContent=fmt(sp)+'/с';lastB=j.g;lastT=now;}" +
                "  }else if(j.p==='done'){" +
                "    setBar(100);$('spd').textContent='';setStatus(f.n+' скачан','ok');placeOrInstall(f);" +
                "  }else if(j.p==='error'){" +
                "    setStatus('Ошибка: '+j.e,'bad');running=false;$('playBtn').disabled=false;" +
                "  }" +
                "}catch(e){setStatus('Parse: '+e,'bad');running=false;$('playBtn').disabled=false;}});" +
                "}" +
                "function placeOrInstall(f){" +
                "const info=MANIFEST[f.n]||{};" +
                "if(info.sha256){" +
                "  setStatus('Проверка SHA-256 '+f.n+'...');" +
                "  AndroidLauncher.verifySha256(f.n,info.sha256,function(r){try{" +
                "    const j=JSON.parse(r);" +
                "    if(j.ok){setVersion(f.n);doInstallOrPlace(f);}" +
                "    else if(j.actual){" +
                "      if(!retried[f.n]){retried[f.n]=true;AndroidLauncher.deleteDownload(f.n);setStatus(f.n+': SHA-256 не совпадает, перекачиваю...','warn');download(f);}" +
                "      else{setStatus(f.n+': SHA-256 mismatch после повтора','bad');running=false;$('playBtn').disabled=false;}" +
                "    }" +
                "    else{setStatus('SHA error: '+j.e,'bad');running=false;$('playBtn').disabled=false;}" +
                "  }catch(e){setStatus('Parse: '+e,'bad');running=false;$('playBtn').disabled=false;}});" +
                "}else{setVersion(f.n);doInstallOrPlace(f);}" +
                "}" +
                "function doInstallOrPlace(f){" +
                "if(f.t==='apk'){" +
                "  setStatus('Установка '+f.n+'...');" +
                "  AndroidLauncher.installApk(f.n,function(r){try{const j=JSON.parse(r);if(j.ok){setStatus('Установка запущена','ok');setTimeout(()=>{idx++;next();},2000);}else{setStatus('Установка: '+j.e,'bad');running=false;$('playBtn').disabled=false;}}catch(e){setStatus('Parse: '+e,'bad');running=false;$('playBtn').disabled=false;}});" +
                "}else if(f.t==='obb'){" +
                "  setStatus('Копирование OBB...');" +
                "  AndroidLauncher.moveObb(f.n,function(r){try{const j=JSON.parse(r);if(j.ok){setStatus('OBB на месте','ok');setTimeout(()=>{idx++;next();},300);}else{setStatus('OBB: '+j.e,'bad');running=false;$('playBtn').disabled=false;}}catch(e){setStatus('Parse: '+e,'bad');running=false;$('playBtn').disabled=false;}});" +
                "}else if(f.t==='zip'){" +
                "  setStatus('Распаковка карты...');" +
                "  AndroidLauncher.unzipToCrmp(f.n,function(r){try{const j=JSON.parse(r);if(j.ok){setStatus('Карта распакована','ok');setTimeout(()=>{idx++;next();},300);}else{setStatus('ZIP: '+j.e,'bad');running=false;$('playBtn').disabled=false;}}catch(e){setStatus('Parse: '+e,'bad');running=false;$('playBtn').disabled=false;}});" +
                "}" +
                "}" +
                "function setVersion(n){const info=MANIFEST[n]||{};if(info.v)AndroidLauncher.setLocalVersion(n,info.v);}" +
                "function finish(){setStatus('Запуск игры...','ok');AndroidLauncher.launchGame(function(r){try{const j=JSON.parse(r);if(j.ok){setStatus('Игра запущена','ok');}else{setStatus('Не найдено: '+j.e,'bad');}}catch(e){setStatus('Parse: '+e,'bad');}running=false;$('playBtn').disabled=false;});}" +
                "window.onload=()=>{loadNick();ping();setInterval(ping,15000);fetchManifest(()=>{setStatus('Готово. Нажми ИГРАТЬ');});};" +
                "</script></body></html>";
    }

    // ===================== BRIDGE =====================
    public class Bridge {

        @JavascriptInterface public void toast(String msg) { runOnUiThread(() -> Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show()); }
        @JavascriptInterface public void log(String msg) { logToFile("JS: " + msg); }

        @JavascriptInterface public String getNick() {
            return getSharedPreferences("prefs", MODE_PRIVATE).getString("nick", "Player_GT");
        }
        @JavascriptInterface public void setNick(String nick) {
            getSharedPreferences("prefs", MODE_PRIVATE).edit().putString("nick", nick == null ? "" : nick).apply();
        }

        @JavascriptInterface public String getLocalVersion(String name) {
            return getSharedPreferences("versions", MODE_PRIVATE).getString(name, "");
        }
        @JavascriptInterface public void setLocalVersion(String name, String ver) {
            getSharedPreferences("versions", MODE_PRIVATE).edit().putString(name, ver == null ? "" : ver).apply();
            logToFile("version set " + name + " = " + ver);
        }

        @JavascriptInterface public boolean fileExists(String name) {
            File f = new File(downloadDir, name);
            return f.exists() && f.length() > 0;
        }
        @JavascriptInterface public void deleteDownload(String name) {
            File f = new File(downloadDir, name);
            if (f.exists()) f.delete();
            File p = new File(downloadDir, name + ".part");
            if (p.exists()) p.delete();
            logToFile("deleted " + name);
        }

        @JavascriptInterface public boolean isPackageInstalled(String pkg) {
            if (pkg == null || pkg.isEmpty()) return false;
            try { getPackageManager().getPackageInfo(pkg, 0); return true; }
            catch (PackageManager.NameNotFoundException e) { return false; }
        }
        @JavascriptInterface public boolean obbExists() {
            File f = new File(OBB_DEST);
            return f.exists() && f.length() > 0;
        }
        @JavascriptInterface public boolean crmpMapExists() {
            File f = new File(CR_MAP_PATH);
            if (!f.exists() || !f.isDirectory()) return false;
            String[] list = f.list();
            return list != null && list.length > 0;
        }

        @JavascriptInterface
        public String getLog() {
            try {
                File logFile = new File(downloadDir, "launcher.log");
                if (!logFile.exists()) return "(лог пуст)";
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new FileReader(logFile))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line).append("\n");
                }
                String all = sb.toString();
                if (all.length() > LOG_TAIL_CHARS) {
                    all = "...(начало обрезано, показаны последние " + LOG_TAIL_CHARS + " символов)...\n"
                            + all.substring(all.length() - LOG_TAIL_CHARS);
                }
                return all;
            } catch (Exception e) {
                return "(ошибка чтения лога: " + e.getMessage() + ")";
            }
        }

        @JavascriptInterface
        public void verifySha256(final String name, final String expected, final ValueCallback<String> cb) {
            new Thread(() -> {
                try {
                    File f = new File(downloadDir, name);
                    if (!f.exists()) throw new IOException("file not found");
                    MessageDigest md = MessageDigest.getInstance("SHA-256");
                    try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = in.read(buf)) != -1) md.update(buf, 0, n);
                    }
                    byte[] digest = md.digest();
                    StringBuilder hex = new StringBuilder();
                    for (byte b : digest) hex.append(String.format("%02x", b));
                    String actual = hex.toString();
                    boolean match = actual.equalsIgnoreCase(expected);
                    logToFile("sha256 " + name + " match=" + match + " actual=" + actual + " expected=" + expected);
                    runOnUiThread(() -> cb.onReceiveValue("{\"ok\":" + match + ",\"actual\":\"" + actual + "\"}"));
                } catch (Exception e) {
                    logToFile("sha256 error " + name + ": " + e.getMessage());
                    final String msg = e.getMessage() == null ? "unknown" : e.getMessage().replace("\"", "'");
                    runOnUiThread(() -> cb.onReceiveValue("{\"ok\":false,\"e\":\"" + msg + "\"}"));
                }
            }).start();
        }

        @JavascriptInterface
        public void pingServer(final ValueCallback<String> cb) {
            new Thread(() -> {
                boolean ok = false; long ms = 0;
                try (Socket s = new Socket()) {
                    long t0 = System.currentTimeMillis();
                    s.connect(new InetSocketAddress(SERVER_IP, SERVER_PORT), 2500);
                    ms = System.currentTimeMillis() - t0;
                    ok = true;
                } catch (Exception ignored) {}
                final boolean fok = ok; final long fms = ms;
                runOnUiThread(() -> cb.onReceiveValue("{\"ok\":" + fok + ",\"ms\":" + fms + "}"));
            }).start();
        }

        @JavascriptInterface
        public void fetchManifest(final ValueCallback<String> cb) {
            new Thread(() -> {
                HttpURLConnection conn = null;
                try {
                    URL url = new URL(MANIFEST_URL);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(10000);
                    conn.setInstanceFollowRedirects(true);
                    int code = conn.getResponseCode();
                    if (code != 200) throw new IOException("HTTP " + code);
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    String json = sb.toString().trim();
                    logToFile("manifest OK, len=" + json.length());
                    runOnUiThread(() -> cb.onReceiveValue(json));
                } catch (Exception e) {
                    logToFile("manifest error: " + e.getMessage());
                    final String msg = e.getMessage() == null ? "unknown" : e.getMessage().replace("\"", "'");
                    runOnUiThread(() -> cb.onReceiveValue("{\"error\":\"" + msg + "\"}"));
                } finally { if (conn != null) conn.disconnect(); }
            }).start();
        }

        @JavascriptInterface public void cancel() { cancelFlag = true; }

        @JavascriptInterface
        public void download(final String urlStr, final String name, final ValueCallback<String> cb) {
            cancelFlag = false;
            new Thread(() -> {
                File out = new File(downloadDir, name);
                File tmp = new File(downloadDir, name + ".part");
                HttpURLConnection conn = null;
                InputStream in = null;
                OutputStream os = null;
                long existing = tmp.exists() ? tmp.length() : 0;
                try {
                    URL url = new URL(urlStr);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(20000);
                    conn.setInstanceFollowRedirects(true);
                    if (existing > 0) conn.setRequestProperty("Range", "bytes=" + existing + "-");
                    conn.connect();
                    int code = conn.getResponseCode();

                    long total;
                    if (code == HttpURLConnection.HTTP_PARTIAL) {
                        total = existing + conn.getContentLengthLong();
                        logToFile("resume " + name + " from " + existing + " total=" + total);
                    } else if (code == HttpURLConnection.HTTP_OK) {
                        if (existing > 0) logToFile("server no Range support, restarting " + name);
                        existing = 0;
                        total = conn.getContentLengthLong();
                        if (tmp.exists()) tmp.delete();
                        logToFile("download " + name + " total=" + total);
                    } else {
                        throw new IOException("HTTP " + code);
                    }

                    in = new BufferedInputStream(conn.getInputStream(), 64 * 1024);
                    os = new BufferedOutputStream(new FileOutputStream(tmp, existing > 0), 64 * 1024);

                    byte[] buf = new byte[64 * 1024];
                    long got = existing;
                    int n;
                    long lastEmit = 0;
                    while ((n = in.read(buf)) != -1) {
                        if (cancelFlag) throw new IOException("canceled");
                        os.write(buf, 0, n);
                        got += n;
                        long now = System.currentTimeMillis();
                        if (now - lastEmit > 200) { lastEmit = now; emit(cb, "progress", got, total, null); }
                    }
                    os.flush(); os.close(); os = null;
                    in.close(); in = null;

                    if (out.exists()) out.delete();
                    if (!tmp.renameTo(out)) throw new IOException("rename failed");

                    logToFile("download done " + name + " size=" + got);
                    emit(cb, "done", got, total, null);
                } catch (Exception e) {
                    try { if (os != null) os.close(); } catch (Exception ignored) {}
                    try { if (in != null) in.close(); } catch (Exception ignored) {}
                    if (conn != null) conn.disconnect();
                    logToFile("download error " + name + ": " + e.getMessage());
                    emit(cb, "error", 0, 0, e.getMessage() == null ? "unknown" : e.getMessage());
                }
            }).start();
        }

        private void emit(final ValueCallback<String> cb, final String phase,
                          final long got, final long total, final String err) {
            final String js = "{\"p\":\"" + phase + "\",\"g\":" + got + ",\"t\":" + total +
                    ",\"e\":" + (err == null ? "null" : "\"" + err.replace("\"", "'") + "\"") + "}";
            runOnUiThread(() -> cb.onReceiveValue(js));
        }

        @JavascriptInterface
        public void installApk(final String name, final ValueCallback<String> cb) {
            try {
                File apk = new File(downloadDir, name);
                if (!apk.exists()) throw new IOException("APK not found");

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    if (!getPackageManager().canRequestPackageInstalls()) {
                        Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName()));
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                        logToFile("install: need unknown sources permission");
                        runOnUiThread(() -> cb.onReceiveValue("{\"ok\":false,\"e\":\"разреши установку из неизвестных источников и нажми ИГРАТЬ снова\"}"));
                        return;
                    }
                }

                Uri uri = FileProvider.getUriForFile(MainActivity.this, FILE_PROVIDER_AUTH, apk);
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(uri, "application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                logToFile("install intent fired: " + name);
                runOnUiThread(() -> cb.onReceiveValue("{\"ok\":true}"));
            } catch (Exception e) {
                logToFile("install error " + name + ": " + e.getMessage());
                final String msg = e.getMessage() == null ? "unknown" : e.getMessage().replace("\"", "'");
                runOnUiThread(() -> cb.onReceiveValue("{\"ok\":false,\"e\":\"" + msg + "\"}"));
            }
        }

        @JavascriptInterface
        public void moveObb(final String name, final ValueCallback<String> cb) {
            new Thread(() -> {
                try {
                    File src = new File(downloadDir, name);
                    if (!src.exists()) throw new IOException("OBB not found");
                    File dir = new File(OBB_TARGET_DIR);
                    if (!dir.exists()) dir.mkdirs();
                    File dst = new File(OBB_DEST);
                    if (dst.exists()) dst.delete();

                    InputStream in = new BufferedInputStream(new FileInputStream(src), 64 * 1024);
                    OutputStream out = new BufferedOutputStream(new FileOutputStream(dst), 64 * 1024);
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        if (cancelFlag) throw new IOException("canceled");
                        out.write(buf, 0, n);
                    }
                    out.flush(); out.close(); in.close();
                    logToFile("OBB placed: " + dst.length());
                    runOnUiThread(() -> cb.onReceiveValue("{\"ok\":true}"));
                } catch (Exception e) {
                    logToFile("OBB error: " + e.getMessage());
                    final String msg = e.getMessage() == null ? "unknown" : e.getMessage().replace("\"", "'");
                    runOnUiThread(() -> cb.onReceiveValue("{\"ok\":false,\"e\":\"" + msg + "\"}"));
                }
            }).start();
        }

        @JavascriptInterface
        public void unzipToCrmp(final String name, final ValueCallback<String> cb) {
            new Thread(() -> {
                try {
                    File zip = new File(downloadDir, name);
                    if (!zip.exists()) throw new IOException("ZIP not found");
                    File target = new File(CR_MAP_PATH);
                    if (!target.exists()) target.mkdirs();

                    int files = 0;
                    try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)))) {
                        ZipEntry ze;
                        byte[] buf = new byte[64 * 1024];
                        while ((ze = zis.getNextEntry()) != null) {
                            if (cancelFlag) throw new IOException("canceled");
                            File outFile = new File(target, ze.getName());
                            if (ze.isDirectory()) { outFile.mkdirs(); continue; }
                            File parent = outFile.getParentFile();
                            if (parent != null && !parent.exists()) parent.mkdirs();
                            try (OutputStream os = new BufferedOutputStream(new FileOutputStream(outFile))) {
                                int n;
                                while ((n = zis.read(buf)) != -1) os.write(buf, 0, n);
                            }
                            zis.closeEntry();
                            files++;
                        }
                    }
                    logToFile("ZIP extracted, files=" + files);
                    runOnUiThread(() -> cb.onReceiveValue("{\"ok\":true}"));
                } catch (Exception e) {
                    logToFile("ZIP error: " + e.getMessage());
                    final String msg = e.getMessage() == null ? "unknown" : e.getMessage().replace("\"", "'");
                    runOnUiThread(() -> cb.onReceiveValue("{\"ok\":false,\"e\":\"" + msg + "\"}"));
                }
            }).start();
        }

        @JavascriptInterface
        public void launchGame(final ValueCallback<String> cb) {
            PackageManager pm = getPackageManager();
            for (String p : GAME_PKGS) {
                Intent i = pm.getLaunchIntentForPackage(p);
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                    logToFile("launch: " + p);
                    runOnUiThread(() -> cb.onReceiveValue("{\"ok\":true}"));
                    return;
                }
            }
            logToFile("launch: no game package found");
            runOnUiThread(() -> cb.onReceiveValue("{\"ok\":false,\"e\":\"игра не установлена\"}"));
        }
    }
}
