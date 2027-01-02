package si.domyostrail.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.UiModeManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONObject;

/**
 * Trakorama (prej Domyos Trail) za Android TV: stran (trakorama.html) teče v vgrajenem brskalniku (WebView).
 * Stran se naloži z varnega naslova https://appassets.androidplatform.net/, zato delujejo shranjevanje
 * in ploščice OpenStreetMap. Bluetooth (WebView ga nima) in govor priskrbi aplikacija sama.
 */
public class MainActivity extends Activity implements NativePlayer.Host {
    static final String HOST = "appassets.androidplatform.net";
    static final String ORIGIN = "https://" + HOST;
    static final int REQ_FILE = 11, REQ_MEDIA = 12, REQ_SAVE_AS = 13, REQ_PERM_BLE = 21, REQ_PERM_FILES = 22, REQ_PERM_SAVE = 23, REQ_PERM_ALL = 24, REQ_PERM_GPS = 25;

    WebView web;
    BleBridge ble;
    TtsBridge tts;
    MediaServer media;
    NativePlayer player;                                                  // video neposredno na zaslon (pod stranjo)
    FrameLayout root;
    SurfaceView videoView;
    int videoW, videoH;
    ValueCallback<Uri[]> fileCb;
    boolean fileVideo;
    boolean fileJson;                                                     // varnostna kopija
    static final File ALLOW = new File("/?dovoli");                        // vrstica »Dovoli dostop« na seznamu map
    boolean pickingHtml;                                                  // izbira nove različice strani (HTML)
    volatile boolean en = true;                                                    // jezik sporočil aplikacije
    String mediaCall;                                                     // izbira videa za stran (zapomni si ga)
    Runnable pendingSave;                                                 // izvoz, ki čaka na dovoljenje (Android 6–9)
    boolean waitAllFiles;                                                 // uporabnik je v nastavitvah »Dostop do vseh datotek«
    byte[] saveAsData;                                                    // podatki za »Shrani kot …«

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);   // zaslon med tekom ne ugasne
        hideSystemUi();

        WebView.setWebContentsDebuggingEnabled((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (r - l != or - ol || b - t != ob - ot) root.post(this::fitVideo); });
        setContentView(root);
        web.requestFocus();

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);   // video z lokalnega strežnika (http://127.0.0.1)
        media = new MediaServer(this);
        try { media.start(); } catch (Exception e) { media = null; }

        ble = new BleBridge(this, web);
        tts = new TtsBridge(this);
        web.addJavascriptInterface(ble, "AndroidBle");
        web.addJavascriptInterface(tts, "AndroidTts");
        web.addJavascriptInterface(new AppBridge(), "AndroidApp");
        player = new NativePlayer(this, this);
        web.addJavascriptInterface(player, "AndroidPlayer");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                pageCrashed(view);
                return true;                                                  // sicer Android zapre celo aplikacijo
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equals(u.getHost()) && "/__media".equals(u.getPath())) return serveMedia(req);
                if ("geohub.gov.si".equals(u.getHost()) || ("ipi.eprostor.gov.si".equals(u.getHost()) && (String.valueOf(u.getPath()).startsWith("/javne-datoteke/") || String.valueOf(u.getPath()).startsWith("/wfs-si-gurs-kn/") || String.valueOf(u.getPath()).startsWith("/wms-si-gurs-dts/")))) return openData(u, req);
                return serve(u);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                return chooseFile(cb, p);
            }

            /** Gumb »Moja lokacija«: dovolimo le svoji strani in šele, ko uporabnik dovoli Androidu. */
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                if (origin == null || !HOST.equals(Uri.parse(origin).getHost())) { cb.invoke(origin, false, false); return; }
                if (gpsOk()) { cb.invoke(origin, true, false); return; }
                if (gpsCb != null) gpsCb.invoke(gpsOrigin, false, false);
                gpsCb = cb; gpsOrigin = origin;
                requestPermissions(gpsPerms(), REQ_PERM_GPS);
            }

            @Override
            public Bitmap getDefaultVideoPoster() {                       // brez sivega znaka »predvajaj« pred začetkom videa
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            }
        });

        dropOldHtml();                                                    // pred nalaganjem, sicer se po posodobitvi še enkrat odpre stara stran
        if (state == null || web.restoreState(state) == null) web.loadUrl(ORIGIN + "/index.html");
    }

    /** Stran se je sesula (npr. premalo pomnilnika pri 4K videu): opozori na trak in ponudi ponovni zagon. Vadba je shranjena sproti (vsako minuto). */
    void pageCrashed(WebView view) {
        if (view != web || web == null) return;
        if (fileCb != null) fileCb = null;
        mediaCall = null;
        web = null;
        ble.shutdown();
        if (player != null) player.close();
        root.removeView(view);
        view.destroy();
        if (isFinishing()) return;
        tts.speak(t("Pozor. Aplikacija se je ustavila. Če trak teče, pritisni tipko Stop na konzoli.", "Warning. The app has stopped. If the belt is running, press the Stop key on the console."), en ? "en-US" : "sl-SI", 1f);
        new AlertDialog.Builder(this)
                .setTitle(t("⚠ Prikaz se je ustavil", "⚠ The display has stopped"))
                .setMessage(t("Aplikacija nima več povezave s stezo. Če trak teče, pritisni tipko Stop na konzoli.", "The app is no longer connected to the treadmill. If the belt is running, press the Stop key on the console."))
                .setCancelable(false)
                .setPositiveButton(t("Znova odpri", "Reopen"), (d, w) -> recreate())
                .show();
    }

    // ------------------------------------------------------------------ vgrajen predvajalnik: slika pod prosojno stranjo
    @Override
    public void showVideo(int w, int h) {
        runOnUiThread(() -> {
            videoW = w; videoH = h;
            if (videoView == null) {
                videoView = new SurfaceView(this);
                videoView.setFocusable(false);
                videoView.getHolder().addCallback(player);
                root.addView(videoView, 0, new FrameLayout.LayoutParams(1, 1, Gravity.CENTER));
            }
            fitVideo();
            if (web != null) web.setBackgroundColor(Color.TRANSPARENT);
        });
    }

    @Override
    public void hideVideo() {
        runOnUiThread(() -> {
            if (videoView != null) { root.removeView(videoView); videoView = null; }
            if (web != null) web.setBackgroundColor(Color.BLACK);
        });
    }

    /** Cela slika na sredini, brez obrezovanja. */
    void fitVideo() {
        int W = root.getWidth(), H = root.getHeight();
        if (videoView == null || W <= 0 || H <= 0 || videoW <= 0 || videoH <= 0) return;
        double k = Math.min((double) W / videoW, (double) H / videoH);
        videoView.setLayoutParams(new FrameLayout.LayoutParams((int) Math.round(videoW * k), (int) Math.round(videoH * k), Gravity.CENTER));
    }

    boolean isTv() {
        UiModeManager m = (UiModeManager) getSystemService(Context.UI_MODE_SERVICE);
        return m != null && m.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    /** Datoteke strani iz assets/www; v index.html vstavimo most za Bluetooth in govor. */
    WebResourceResponse serve(Uri u) {
        if (!HOST.equals(u.getHost())) return null;                      // vse ostalo (npr. ploščice zemljevida) gre na splet
        String path = u.getPath();
        if (path == null || path.isEmpty() || path.equals("/")) path = "/index.html";
        try {
            File custom = customHtml();
            InputStream in = path.equals("/index.html") && custom.exists()
                    ? new java.io.FileInputStream(custom) : getAssets().open("www" + path);
            String mime = mimeOf(path);
            if (path.equals("/index.html")) {
                String html = new String(readAll(in), StandardCharsets.UTF_8);
                int i = html.toLowerCase(Locale.ROOT).indexOf("<head>");
                String tag = "<script src=\"/android-bridge.js\"></script>";
                html = i >= 0 ? html.substring(0, i + 6) + tag + html.substring(i + 6) : tag + html;
                in = new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8));
            }
            WebResourceResponse r = new WebResourceResponse(mime, "utf-8", in);
            Map<String, String> h = new HashMap<>();
            h.put("Cache-Control", "no-cache");
            r.setResponseHeaders(h);
            return r;
        } catch (IOException e) {
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", new HashMap<>(), new ByteArrayInputStream(new byte[0]));
        }
    }

    // ------------------------------------------------------------------ video: neposredno z ključa ali mape (brez kopiranja), po delih (Range)
    /** Tok, ki se ustavi po n bajtih (šteto od začetka datoteke, tudi preskočene). */
    static class Limited extends FilterInputStream {
        long left;
        Limited(InputStream in, long n) { super(in); left = n; }
        @Override public long skip(long n) throws IOException { long k = super.skip(Math.min(n, Math.max(left, 0))); if (k > 0) left -= k; return k; }
        @Override public int available() throws IOException { return (int) Math.min(super.available(), Math.max(left, 0)); }
        @Override public int read() throws IOException { if (left <= 0) return -1; int b = super.read(); if (b >= 0) left--; return b; }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (left <= 0) return -1;
            int n = super.read(b, off, (int) Math.min(len, left));
            if (n > 0) left -= n;
            return n;
        }
    }

    /**
     * Del datoteke s strežnika, prikazan kot tok od začetka datoteke: prvih "gap" bajtov je praznih.
     * WebView pri zahtevi Range sam preskoči začetek obsega, zato bi bil pri golem odgovoru 206 preskočen dvakrat.
     */
    static class Shifted extends FilterInputStream {
        long gap, left;
        Shifted(InputStream in, long gap, long end) { super(in); this.gap = gap; left = end; }          // end: dolžina skupaj s praznim začetkom
        @Override public int available() { return (int) Math.min(Math.max(left, 0), Integer.MAX_VALUE); }
        @Override public long skip(long n) throws IOException {
            long done = 0;
            if (gap > 0) { done = Math.min(n, gap); gap -= done; left -= done; }
            byte[] b = new byte[16384];
            while (done < n) { int k = read(b, 0, (int) Math.min(b.length, n - done)); if (k < 0) break; done += k; }
            return done;
        }
        @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 255; }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            if (left <= 0) return -1;
            int n = (int) Math.min(len, left);
            if (gap > 0) { n = (int) Math.min(n, gap); java.util.Arrays.fill(b, off, off + n, (byte) 0); gap -= n; left -= n; return n; }
            n = super.read(b, off, n);
            if (n > 0) left -= n;
            return n;
        }
        @Override public boolean markSupported() { return false; }
    }

    WebResourceResponse serveMedia(WebResourceRequest req) {
        Map<String, String> h = new HashMap<>();
        try {
            Uri u = Uri.parse(req.getUrl().getQueryParameter("u"));
            FileInputStream fis;
            long size;
            if ("file".equals(u.getScheme())) {
                File f = new File(u.getPath());
                size = f.length();
                fis = new FileInputStream(f);
            } else {
                ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(u, "r");
                if (pfd == null) throw new IOException("no file");
                size = pfd.getStatSize();
                fis = new ParcelFileDescriptor.AutoCloseInputStream(pfd);
            }
            String mime = mediaMime(u);
            h.put("Accept-Ranges", "bytes");
            h.put("Cache-Control", "no-store");
            Map<String, String> rq = req.getRequestHeaders();
            String range = rq == null ? null : (rq.containsKey("Range") ? rq.get("Range") : rq.get("range"));
            if (range != null && range.startsWith("bytes=") && size > 0) {
                String[] p = range.substring(6).split(",")[0].trim().split("-", -1);
                long start, end = size - 1;
                if (p[0].isEmpty()) { start = Math.max(0, size - Long.parseLong(p[1])); }
                else { start = Long.parseLong(p[0]); if (p.length > 1 && !p[1].isEmpty()) end = Math.min(end, Long.parseLong(p[1])); }
                if (start >= size || start > end) {
                    fis.close();
                    h.put("Content-Range", "bytes */" + size);
                    return new WebResourceResponse(mime, null, 416, "Range Not Satisfiable", h, new ByteArrayInputStream(new byte[0]));
                }
                // Pozor: WebView sam preskoči začetek obsega (start) v vrnjenem toku, zato tok vrnemo od začetka datoteke
                // in ga le omejimo na konec obsega. Če bi ga tudi mi premaknili na start, bi bil začetek preskočen dvakrat.
                long len = end - start + 1;
                h.put("Content-Range", "bytes " + start + "-" + end + "/" + size);
                h.put("Content-Length", String.valueOf(len));
                return new WebResourceResponse(mime, null, 206, "Partial Content", h, new Limited(fis, end + 1));
            }
            if (size > 0) h.put("Content-Length", String.valueOf(size));
            return new WebResourceResponse(mime, null, 200, "OK", h, fis);
        } catch (Exception e) {
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", h, new ByteArrayInputStream(new byte[0]));
        }
    }

    String mediaMime(Uri u) {
        String t = null;
        try { if (!"file".equals(u.getScheme())) t = getContentResolver().getType(u); } catch (Exception ignored) { }
        if (t != null && t.startsWith("video/")) return t;
        String n = String.valueOf(u.getLastPathSegment()).toLowerCase(Locale.ROOT);
        if (n.endsWith(".webm")) return "video/webm";
        if (n.endsWith(".mkv")) return "video/x-matroska";
        if (n.endsWith(".mov")) return "video/quicktime";
        return "video/mp4";
    }

    void pickMedia(String callId) {
        if (mediaCall != null) resolveMedia(null, null, 0, false);
        if (fileCb != null) { fileCb.onReceiveValue(null); fileCb = null; }
        mediaCall = callId;
        pickingHtml = false;
        fileVideo = true;
        fileJson = false;
        if (isTv()) { browseFiles(); return; }                               // na TV vgrajen izbirnik: sistemskega (Datoteke) ni mogoče upravljati z daljincem
        if (!systemMediaPicker()) browseFiles();                              // vgrajen izbirnik: pot do datoteke ostane veljavna
    }

    /** Izbira videa prek sistema ali druge aplikacije; false, če na napravi ni nobene. */
    boolean systemMediaPicker() {
        Intent o = new Intent(Intent.ACTION_OPEN_DOCUMENT);                 // trajno dovoljenje: video se naloži tudi po ponovnem zagonu
        o.addCategory(Intent.CATEGORY_OPENABLE);
        o.setType("*/*");                                                    // tudi .lrf (DJI), ki ga sistem ne pozna kot video
        o.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"video/*", "application/octet-stream"});
        if (!isTv() && o.resolveActivity(getPackageManager()) != null) {     // na TV raje GET_CONTENT: ponudi tudi druge aplikacije (npr. File Manager+)
            try { startActivityForResult(o, REQ_MEDIA); return true; } catch (ActivityNotFoundException ignored) { }
        }
        Intent g = new Intent(Intent.ACTION_GET_CONTENT);
        g.addCategory(Intent.CATEGORY_OPENABLE);
        g.setType("video/*");
        if (g.resolveActivity(getPackageManager()) != null) {
            try { startActivityForResult(Intent.createChooser(g, t("Izberi video", "Choose video")), REQ_MEDIA); return true; } catch (ActivityNotFoundException ignored) { }
        }
        return false;
    }

    void mediaChosen(Uri u) {
        if (u == null) { resolveMedia(null, null, 0, false); return; }
        boolean persist = false;
        try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); persist = true; } catch (Exception ignored) { }
        String name = null;
        long size = 0;
        try (Cursor c = getContentResolver().query(u, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME), si = c.getColumnIndex(OpenableColumns.SIZE);
                if (ni >= 0) name = c.getString(ni);
                if (si >= 0 && !c.isNull(si)) size = c.getLong(si);
            }
        } catch (Exception ignored) { }
        if (name == null) name = u.getLastPathSegment();
        resolveMedia(u.toString(), name, size, persist);
    }

    void resolveMedia(String uri, String name, long size, boolean persist) {
        String id = mediaCall;
        mediaCall = null;
        if (id == null) return;
        String data = "null";
        if (uri != null) {
            JSONObject o = new JSONObject();
            try { o.put("uri", uri); o.put("name", name == null ? "video" : name); o.put("size", size); o.put("persist", persist); } catch (Exception ignored) { }
            data = o.toString();
        }
        final String js = "window.__app&&window.__app._res(" + JSONObject.quote(id) + ",true," + data + ")";
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript(js, null); });
    }

    /** Državni ortofoto in lidar: prenesemo ju tu, da prenos ni odvisen od pravil strežnika za spletne strani. */
    WebResourceResponse openData(Uri u, WebResourceRequest req) {
        java.util.Map<String, String> hd = new java.util.HashMap<>();
        hd.put("Access-Control-Allow-Origin", "*");
        hd.put("Access-Control-Allow-Headers", "Range");
        if ("OPTIONS".equals(req.getMethod())) return new WebResourceResponse("text/plain", null, 200, "OK", hd, new java.io.ByteArrayInputStream(new byte[0]));
        if (!"GET".equals(req.getMethod())) return null;
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u.toString()).openConnection();
            c.setConnectTimeout(12000); c.setReadTimeout(30000);
            long a = -1, b = -1;                                                  // zahtevani obseg bajtov
            for (java.util.Map.Entry<String, String> e : req.getRequestHeaders().entrySet()) if ("Range".equalsIgnoreCase(e.getKey())) {
                c.setRequestProperty("Range", e.getValue());
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("bytes=(\\d+)-(\\d+)").matcher(e.getValue().trim());
                if (m.matches()) { a = Long.parseLong(m.group(1)); b = Long.parseLong(m.group(2)); }
            }
            int code = c.getResponseCode();
            java.io.InputStream in = code >= 400 ? new java.io.ByteArrayInputStream(new byte[0]) : c.getInputStream();
            if (a >= 0 && (code == 206 || code == 200)) {                          // 200: strežnik je poslal celo datoteko
                in = new Shifted(in, code == 206 ? a : 0, b + 1);
                code = 206;
                hd.put("Content-Range", "bytes " + a + "-" + b + "/*");
            }
            String type = c.getContentType();
            return new WebResourceResponse(type == null ? "application/octet-stream" : type.split(";")[0], null, code, code >= 400 ? "Error" : code == 206 ? "Partial Content" : "OK", hd, in);
        } catch (Exception e) { return null; }                                   // null: poskusi spletni pogled sam
    }

    /** Datoteka za naslov videa; tudi za sistemski izbirnik, kadar je video v pomnilniku ali na ključku. */
    File fileOf(Uri u) {
        if ("file".equals(u.getScheme())) return new File(u.getPath());
        if (!"com.android.externalstorage.documents".equals(u.getAuthority())) return null;
        String id = android.provider.DocumentsContract.getDocumentId(u);      // npr. primary:Movies/tek.mp4 ali 1A2B-3C4D:tek.mp4
        int c = id.indexOf(':');
        if (c < 0) return null;
        return new File("primary".equals(id.substring(0, c)) ? Environment.getExternalStorageDirectory() : new File("/storage/" + id.substring(0, c)), id.substring(c + 1));
    }

    String siblingRoute(String us) {
        try {
            File v = fileOf(Uri.parse(us));
            File dir = v == null ? null : v.getParentFile();
            File[] fs = dir == null ? null : dir.listFiles();
            String base = v == null ? "" : v.getName().replaceAll("\\.[^.]+$", "");
            if (fs != null) for (String ext : new String[]{".gpx", ".tcx", ".kml"}) for (File f : fs) {
                if (!f.isFile() || !f.getName().equalsIgnoreCase(base + ext) || f.length() > 30000000L) continue;
                byte[] b = new byte[(int) f.length()];
                try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(f))) { in.readFully(b); }
                return new JSONObject().put("name", f.getName()).put("text", new String(b, "UTF-8")).toString();
            }
            return Build.VERSION.SDK_INT >= 30 && !allFiles() ? "{\"blocked\":true}" : "";
        } catch (Exception e) { return ""; }
    }

    boolean mediaOk(String us) {
        try {
            Uri u = Uri.parse(us);
            if ("file".equals(u.getScheme())) { File f = new File(u.getPath()); return f.isFile() && f.canRead(); }
            ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(u, "r");
            if (pfd == null) return false;
            pfd.close();
            return true;
        } catch (Exception e) { return false; }
    }

    // ------------------------------------------------------------------ izvoz: Prenosi, Deli, Shrani kot (npr. na USB ključek)
    static String safeName(String n) {
        String s = n == null ? "" : n.replaceAll("[^A-Za-z0-9._-]", "_");
        if (s.isEmpty() || s.startsWith(".")) s = "trakorama" + s;
        return s;
    }

    /** Shrani v Prenosi/Trakorama in ponudi Deli ali Shrani kot. Vrne opis mesta ali null. */
    String saveToDownloads(String name, String mime, byte[] data) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
                cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Trakorama");
                Uri u = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (u == null) return null;
                try (java.io.OutputStream o = getContentResolver().openOutputStream(u)) { if (o == null) return null; o.write(data); }
                return "Download/Trakorama/" + name;
            }
            if (canWriteDownloads()) {                                          // Android 6–9: javna mapa Prenosi, ostane tudi po odstranitvi aplikacije
                File p = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Trakorama");
                p.mkdirs();
                File f = new File(p, name);
                try (FileOutputStream o = new FileOutputStream(f)) {
                    o.write(data);
                    android.media.MediaScannerConnection.scanFile(this, new String[]{f.getAbsolutePath()}, new String[]{mime}, null);
                    return f.getAbsolutePath();
                } catch (IOException ignored) { }                               // ni uspelo: zasebna mapa spodaj
            }
            File d = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (d == null) return null;
            d.mkdirs();
            File f = new File(d, name);
            try (FileOutputStream o = new FileOutputStream(f)) { o.write(data); }
            return f.getAbsolutePath();
        } catch (Exception e) { return null; }
    }

    boolean canWriteDownloads() {
        return Build.VERSION.SDK_INT >= 29 || checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    void saveFile(String name, String mime, String text) {
        if (canWriteDownloads()) { saveFileNow(name, mime, text); return; }
        pendingSave = () -> saveFileNow(name, mime, text);
        requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM_SAVE);
    }

    void saveFileNow(String name, String mime, String text) {
        final String n = safeName(name);
        final byte[] data = text.getBytes(StandardCharsets.UTF_8);
        String where = saveToDownloads(n, mime, data);
        try (FileOutputStream o = new FileOutputStream(new File(ShareProvider.dir(this), n))) { o.write(data); }
        catch (Exception ignored) { }
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(where != null ? t("Shranjeno", "Saved") : t("Datoteka je pripravljena", "File ready"))
                .setMessage((where != null ? where : n) + (where != null && where.contains("/Android/data/")
                        ? t("\n\nPozor: ta mapa se izbriše, če aplikacijo odstraniš. Uporabi »Deli« ali »Shrani kot«.", "\n\nNote: this folder is deleted if you uninstall the app. Use Share or Save as.") : ""))
                .setPositiveButton(t("Deli …", "Share …"), (d, w) -> share(n, mime))
                .setNeutralButton(t("Shrani kot …", "Save as …"), (d, w) -> saveAs(n, mime, data))
                .setNegativeButton(t("V redu", "OK"), null);
        b.show();
    }

    void share(String name, String mime) {
        Uri u = Uri.parse("content://" + ShareProvider.AUTHORITY + "/" + Uri.encode(name));
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(mime.endsWith("json") ? "application/json" : "application/octet-stream");   // več aplikacij (Strava, Garmin) sprejme splošen tip
        i.putExtra(Intent.EXTRA_STREAM, u);
        i.putExtra(Intent.EXTRA_SUBJECT, name);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(i, t("Deli z …", "Share with …"))); }
        catch (Exception e) { toast(t("Ni aplikacije za deljenje.", "No app to share with.")); }
    }

    void saveAs(String name, String mime, byte[] data) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(mime);
        i.putExtra(Intent.EXTRA_TITLE, name);
        if (i.resolveActivity(getPackageManager()) == null) { toast(t("Na tej napravi ni izbirnika za shranjevanje; datoteka je v mapi Prenosi.", "No save dialog on this device; the file is in Downloads.")); return; }
        saveAsData = data;
        try { startActivityForResult(i, REQ_SAVE_AS); } catch (Exception e) { saveAsData = null; }
    }

    // ------------------------------------------------------------------ naložena različica strani (HTML z USB ključka ali iz mape)
    File customHtml() { return new File(getFilesDir(), "page.html"); }

    int versionCode() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; } catch (Exception e) { return 0; }
    }

    /** Ob novi različici aplikacije (APK) ima prednost vgrajena stran, ker je verjetno novejša. */
    void dropOldHtml() {
        android.content.SharedPreferences sp = getSharedPreferences("page", MODE_PRIVATE);
        if (customHtml().exists() && sp.getInt("apk", 0) != versionCode()) {
            customHtml().delete();
            sp.edit().clear().apply();
        }
    }

    String t(String sl, String enText) { return en ? enText : sl; }

    void toast(String msg) { runOnUiThread(() -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show()); }

    void pickHtml() {
        if (fileCb != null) { fileCb.onReceiveValue(null); fileCb = null; }
        if (mediaCall != null) resolveMedia(null, null, 0, false);
        pickingHtml = true;
        fileVideo = false;
        fileJson = false;
        openPicker();
    }

    void loadHtmlFrom(Uri u) {
        pickingHtml = false;
        if (u == null) return;
        try {
            InputStream in = "file".equals(u.getScheme()) ? new java.io.FileInputStream(new File(u.getPath())) : getContentResolver().openInputStream(u);
            byte[] b = readAll(in);
            String html = new String(b, StandardCharsets.UTF_8);
            String low = html.toLowerCase(Locale.ROOT);
            if (b.length > 8 * 1024 * 1024 || !low.contains("<html") || !low.contains("domyoslink")) {
                toast(t("To ni datoteka Trakorama (trakorama.html).", "This is not a Trakorama file (trakorama.html)."));
                return;
            }
            FileOutputStream o = new FileOutputStream(customHtml());
            o.write(b);
            o.close();
            String name = u.getLastPathSegment();
            if (name != null && name.contains("/")) name = name.substring(name.lastIndexOf('/') + 1);
            getSharedPreferences("page", MODE_PRIVATE).edit()
                    .putInt("apk", versionCode()).putString("name", name == null ? "trakorama.html" : name)
                    .putLong("time", System.currentTimeMillis()).apply();
            toast(t("Nova različica strani je naložena.", "The new page version is loaded."));
            web.clearCache(false);
            web.loadUrl(ORIGIN + "/index.html");
        } catch (Exception e) {
            toast(t("Datoteke ni mogoče prebrati: ", "Cannot read the file: ") + e.getMessage());
        }
    }

    void resetHtml() {
        customHtml().delete();
        getSharedPreferences("page", MODE_PRIVATE).edit().clear().apply();
        toast(t("Vrnjena je vgrajena različica strani.", "The built-in page version is restored."));
        web.clearCache(false);
        web.loadUrl(ORIGIN + "/index.html");
    }

    static String mimeOf(String p) {
        p = p.toLowerCase(Locale.ROOT);
        if (p.endsWith(".html")) return "text/html";
        if (p.endsWith(".js")) return "text/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".json")) return "application/json";
        return "application/octet-stream";
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close();
        return o.toByteArray();
    }

    // ------------------------------------------------------------------ izbira datotek
    boolean chooseFile(ValueCallback<Uri[]> cb, WebChromeClient.FileChooserParams p) {
        if (fileCb != null) fileCb.onReceiveValue(null);
        fileCb = cb;
        fileVideo = false;
        fileJson = false;
        pickingHtml = false;
        if (mediaCall != null) resolveMedia(null, null, 0, false);
        String[] acc = p.getAcceptTypes();
        if (acc != null) for (String a : acc) if (a != null) { if (a.contains("video")) fileVideo = true; else if (a.contains("json")) fileJson = true; }
        openPicker();
        return true;
    }

    /** Na TV vgrajen seznam map (sistemskega ni mogoče upravljati z daljincem), na telefonu in tablici sistemski izbirnik. */
    void openPicker() {
        if (isTv() || !otherPicker()) browseFiles();
    }

    String pickTitle() {
        return pickingHtml ? t("Izberi trakorama.html", "Choose trakorama.html") : fileVideo || mediaCall != null ? t("Izberi video", "Choose video")
                : fileJson ? t("Izberi varnostno kopijo (.json)", "Choose a backup (.json)") : t("Izberi GPX", "Choose GPX");
    }

    /** Sistemski izbirnik ali druga aplikacija; false, če na napravi ni nobene. */
    boolean otherPicker() {
        if (mediaCall != null) return systemMediaPicker();
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(fileVideo ? "video/*" : "*/*");
        if (i.resolveActivity(getPackageManager()) == null) return false;
        try { startActivityForResult(Intent.createChooser(i, pickTitle()), REQ_FILE); return true; }
        catch (ActivityNotFoundException e) { return false; }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_MEDIA) { mediaChosen(res == RESULT_OK && data != null ? data.getData() : null); return; }
        if (req == REQ_SAVE_AS) {
            byte[] b = saveAsData; saveAsData = null;
            if (res == RESULT_OK && data != null && data.getData() != null && b != null) {
                try (java.io.OutputStream o = getContentResolver().openOutputStream(data.getData())) { if (o != null) o.write(b); toast(t("Shranjeno.", "Saved.")); }
                catch (Exception e) { toast(t("Shranjevanje ni uspelo: ", "Saving failed: ") + e.getMessage()); }
            }
            return;
        }
        if (req != REQ_FILE) return;
        if (pickingHtml) { loadHtmlFrom(res == RESULT_OK && data != null ? data.getData() : null); return; }
        if (fileCb == null) return;
        Uri[] r = (res == RESULT_OK && data != null && data.getData() != null) ? new Uri[]{data.getData()} : null;
        fileCb.onReceiveValue(r);
        fileCb = null;
    }

    String[] filePerms() {
        if (Build.VERSION.SDK_INT >= 33) return new String[]{"android.permission.READ_MEDIA_VIDEO"};
        return new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
    }

    boolean granted(String[] perms) {
        if (Build.VERSION.SDK_INT < 23) return true;
        for (String x : perms) if (checkSelfPermission(x) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    /** Preprost izbirnik datotek (mape na napravi in USB ključkih). */
    void browseFiles() {
        boolean useless = Build.VERSION.SDK_INT >= 33 && !fileVideo;         // Android 13+: dovoljenje za video pri GPX ne pomaga, pomaga le dostop do vseh datotek
        if (!allFiles() && !useless && !granted(filePerms()) && Build.VERSION.SDK_INT >= 23) {
            requestPermissions(filePerms(), REQ_PERM_FILES);
            return;
        }
        List<File> roots = new ArrayList<>();
        File ext = Environment.getExternalStorageDirectory();
        if (ext != null) roots.add(ext);
        File storage = new File("/storage");
        File[] vols = storage.listFiles();
        if (vols != null) for (File v : vols) {
            String n = v.getName();
            if (!n.equals("self") && !n.equals("emulated") && v.canRead() && !roots.contains(v)) roots.add(v);
        }
        if (Build.VERSION.SDK_INT >= 30) {                                    // USB ključki in diski tudi, kadar mape /storage ni mogoče prebrati
            android.os.storage.StorageManager sm = (android.os.storage.StorageManager) getSystemService(Context.STORAGE_SERVICE);
            if (sm != null) for (android.os.storage.StorageVolume v : sm.getStorageVolumes()) {
                File d = v.getDirectory();
                if (d != null && d.canRead() && !roots.contains(d)) roots.add(d);
            }
        }
        String last = getSharedPreferences("files", MODE_PRIVATE).getString("dir", null);   // začnemo v mapi zadnje izbire (video in GPX sta pogosto skupaj)
        File ld = last == null ? null : new File(last);
        showDir(ld != null && ld.isDirectory() && ld.canRead() ? ld : null, roots);
    }

    /** Android 11+: ali aplikacija vidi vse datoteke (tudi GPX in .lrf), ne le medijskih. */
    boolean allFiles() { return Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager(); }

    void askAllFiles() { askAllFiles(true); }

    void askAllFiles(boolean browse) {
        waitAllFiles = true;
        for (Intent i : new Intent[]{ new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", Uri.parse("package:" + getPackageName())),
                new Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION") }) {
            try { startActivity(i); return; } catch (Exception ignored) { }     // na nekaterih TV tega zaslona ni
        }
        waitAllFiles = false;
        toast(t("Vklopi v nastavitvah naprave: Aplikacije → Poseben dostop → Dostop do vseh datotek → Trakorama.", "Turn it on in the device settings: Apps → Special app access → All files access → Trakorama."));
        if (browse) browseFiles();
    }

    void showDir(final File dir, List<File> rootList) {
        final List<File> items = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        final boolean needAll = Build.VERSION.SDK_INT >= 30 && !allFiles();
        if (needAll && !fileVideo) {                                          // brez tega Android v mapah skrije vse razen videa, slik in glasbe
            items.add(ALLOW);
            String k = pickingHtml ? ".html" : fileJson ? ".json" : "GPX";
            labels.add(t("🔓 Android skriva datoteke " + k + ". Dovoli dostop …", "🔓 Android hides " + k + " files. Allow access …"));
        }
        if (dir == null) {
            for (File r : rootList) { items.add(r); labels.add("📁 " + r.getAbsolutePath()); }
            if (needAll && fileVideo) { items.add(ALLOW); labels.add(t("🔓 Ne vidiš datoteke (npr. .lrf)? Dovoli dostop …", "🔓 File missing (e.g. .lrf)? Allow access …")); }
        } else {
            File parent = dir.getParentFile();
            items.add(parent != null && parent.canRead() ? parent : null);
            labels.add("⬆ ..");
            File[] fs = dir.listFiles();
            if (fs != null) {
                Arrays.sort(fs, (a, b) -> a.isDirectory() != b.isDirectory() ? (a.isDirectory() ? -1 : 1) : a.getName().compareToIgnoreCase(b.getName()));
                for (File f : fs) {
                    if (f.getName().startsWith(".")) continue;
                    if (f.isDirectory()) { items.add(f); labels.add("📁 " + f.getName()); }
                    else if (wanted(f.getName())) { items.add(f); labels.add(f.getName()); }
                }
            }
        }
        final List<File> roots = rootList;
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(dir == null ? pickTitle() : pickTitle() + "\n" + dir.getAbsolutePath())
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    File f = items.get(which);
                    if (f == ALLOW) { askAllFiles(); return; }
                    if (f == null) { showDir(null, roots); return; }
                    if (f.isDirectory()) { showDir(f, roots); return; }
                    if (f.getParent() != null) getSharedPreferences("files", MODE_PRIVATE).edit().putString("dir", f.getParent()).apply();
                    if (pickingHtml) loadHtmlFrom(Uri.fromFile(f));
                    else if (mediaCall != null) resolveMedia(Uri.fromFile(f).toString(), f.getName(), f.length(), true);
                    else if (fileCb != null) { fileCb.onReceiveValue(new Uri[]{Uri.fromFile(f)}); fileCb = null; }
                })
                .setNegativeButton(t("Prekliči", "Cancel"), (d, w) -> cancelFile())
                .setOnCancelListener(d -> cancelFile());
        if (isTv()) b.setNeutralButton(t("Druga aplikacija …", "Other app …"), (d, w) -> { if (!otherPicker()) { toast(t("Ni druge aplikacije za izbiro datotek.", "No other app to choose files with.")); browseFiles(); } });
        b.show();
    }

    boolean wanted(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (pickingHtml) return n.endsWith(".html") || n.endsWith(".htm");
        if (fileVideo) return n.endsWith(".mp4") || n.endsWith(".m4v") || n.endsWith(".mov") || n.endsWith(".webm") || n.endsWith(".mkv") || n.endsWith(".lrf");
        if (fileJson) return n.endsWith(".json");
        return n.endsWith(".gpx") || n.endsWith(".tcx") || n.endsWith(".kml") || n.endsWith(".xml");
    }

    void cancelFile() {
        pickingHtml = false;
        if (mediaCall != null) resolveMedia(null, null, 0, false);
        if (fileCb != null) { fileCb.onReceiveValue(null); fileCb = null; }
    }

    // ------------------------------------------------------------------ dovoljenja naenkrat (ob prvem zagonu in v nastavitvah)
    GeolocationPermissions.Callback gpsCb;
    String gpsOrigin;
    long permAt;
    boolean permAllNext;

    String[] gpsPerms() { return new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}; }

    /** Zadošča tudi približna lokacija. */
    boolean gpsOk() { return granted(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}) || granted(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}); }

    boolean permOk(String k) {
        switch (k) {
            case "bt": return granted(ble.perms());
            case "files": return allFiles() || granted(filePerms());
            case "gps": return gpsOk();
            default: return Build.VERSION.SDK_INT < 30 || allFiles();
        }
    }

    /** Dovoljenja, ki na tej napravi pridejo v poštev: [{k, ok}]. Na televizorju brez GPS. */
    String permState() {
        org.json.JSONArray a = new org.json.JSONArray();
        for (String k : new String[]{"bt", "files", "gps", "all"}) {
            if ((k.equals("all") && Build.VERSION.SDK_INT < 30) || (k.equals("gps") && isTv())) continue;
            try { a.put(new JSONObject().put("k", k).put("ok", permOk(k)).put("old", Build.VERSION.SDK_INT < 31)); } catch (Exception ignored) { }
        }
        return a.toString();
    }

    /** k: bt, files, gps, all (dostop do vseh datotek je stran v nastavitvah) ali * za vse, kar manjka. */
    void askPerms(String k) {
        boolean every = "*".equals(k);
        List<String> need = new ArrayList<>();
        if ((every || k.equals("bt")) && !permOk("bt")) need.addAll(Arrays.asList(ble.perms()));
        if ((every || k.equals("files")) && !permOk("files")) {
            need.addAll(Arrays.asList(filePerms()));
            if (Build.VERSION.SDK_INT <= 28) need.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        }
        if ((every && !isTv() || k.equals("gps")) && !permOk("gps")) for (String x : gpsPerms()) if (!need.contains(x)) need.add(x);
        permAllNext = (every || k.equals("all")) && !permOk("all");
        if (need.isEmpty()) { permsNext(); return; }
        permAt = every ? 0 : System.currentTimeMillis();
        requestPermissions(need.toArray(new String[0]), REQ_PERM_ALL);
    }

    void permsNext() {
        if (permAllNext) { permAllNext = false; askAllFiles(false); }
        permsChanged();
    }

    void permsChanged() { if (web != null) web.evaluateJavascript("window.__perms&&window.__perms()", null); }

    /** Če je uporabnik dovoljenje že dokončno zavrnil, Android okna ne pokaže več: odpremo stran aplikacije v nastavitvah. */
    void openAppSettings() {
        try { startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:" + getPackageName()))); }
        catch (Exception e) { toast(t("Dovoljenje vklopi v nastavitvah naprave: Aplikacije → Trakorama → Dovoljenja.", "Turn the permission on in the device settings: Apps → Trakorama → Permissions.")); }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        boolean ok = res.length > 0;
        for (int r : res) if (r != PackageManager.PERMISSION_GRANTED) ok = false;
        if (req == REQ_PERM_ALL) {
            if (!ok && permAt > 0 && res.length > 0 && System.currentTimeMillis() - permAt < 400) openAppSettings();
            permsNext();
            return;
        }
        if (req == REQ_PERM_GPS) {
            GeolocationPermissions.Callback cb = gpsCb;
            gpsCb = null;
            if (cb != null) cb.invoke(gpsOrigin, gpsOk(), false);
            permsChanged();
            return;
        }
        if (req == REQ_PERM_BLE) ble.onPermissionResult(ok);
        else if (req == REQ_PERM_SAVE) { Runnable r = pendingSave; pendingSave = null; if (r != null) r.run(); }   // brez dovoljenja: zasebna mapa z opozorilom
        else if (req == REQ_PERM_FILES) {
            if (ok) browseFiles();
            else {                                                            // brez dovoljenja: video še vedno lahko poda druga aplikacija
                boolean other = otherPicker();
                toast(other ? t("Brez dostopa do datotek izberi datoteko z drugo aplikacijo.", "Without file access, choose the file with another app.")
                        : t("Dostop do datotek ni dovoljen. Vklopi ga v nastavitvah naprave: Aplikacije → Trakorama → Dovoljenja.", "File access is not allowed. Turn it on in the device settings: Apps → Trakorama → Permissions."));
                if (!other) cancelFile();
            }
        }
    }

    // ------------------------------------------------------------------ zaslon, tipka Nazaj
    void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    /** Nazaj: stran ima svojo logiko (zgodovina brskalnika); šele ko je ni več, se aplikacija zapre. */
    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null) web.saveState(out);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        hideSystemUi();
        if (waitAllFiles) { waitAllFiles = false; if (mediaCall != null || fileCb != null || pickingHtml) browseFiles(); }
        permsChanged();                                                       // morda je bilo dovoljenje spremenjeno v nastavitvah
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (ble != null) ble.shutdown();
        if (tts != null) tts.shutdown();
        if (media != null) media.stop();
        if (player != null) player.close();
        if (web != null) web.destroy();
        super.onDestroy();
    }

    class AppBridge {
        @JavascriptInterface
        public String perms() { return permState(); }

        @JavascriptInterface
        public void askPerms(String k, String lang) { en = !"sl".equals(lang); runOnUiThread(() -> MainActivity.this.askPerms(k)); }

        @JavascriptInterface
        public void exit() { runOnUiThread(MainActivity.this::finish); }

        @JavascriptInterface
        public void pickHtml(String lang) { en = !"sl".equals(lang); runOnUiThread(MainActivity.this::pickHtml); }

        @JavascriptInterface
        public void resetHtml(String lang) { en = !"sl".equals(lang); runOnUiThread(MainActivity.this::resetHtml); }

        @JavascriptInterface
        public void pickMedia(String callId, String kind, String lang) { en = !"sl".equals(lang); runOnUiThread(() -> MainActivity.this.pickMedia(callId)); }

        /** Pot (GPX, TCX ali KML) z istim imenom v isti mapi kot video: {name, text}; {blocked:true}, če aplikacija takih datotek ne vidi; prazno, če je ni. */
        @JavascriptInterface
        public String siblingRoute(String uri) { return MainActivity.this.siblingRoute(uri); }

        @JavascriptInterface
        public boolean mediaOk(String uri) { return MainActivity.this.mediaOk(uri); }

        /** Naslov lokalnega strežnika za video (prazno, če ne teče). */
        @JavascriptInterface
        public String mediaBase() { return media == null ? "" : media.base(); }

        @JavascriptInterface
        public void saveFile(String name, String mime, String text, String lang) {
            en = !"sl".equals(lang);
            runOnUiThread(() -> MainActivity.this.saveFile(name, mime == null ? "application/octet-stream" : mime, text == null ? "" : text));
        }

        @JavascriptInterface
        public String htmlInfo() {
            JSONObject o = new JSONObject();
            try {
                android.content.SharedPreferences sp = getSharedPreferences("page", MODE_PRIVATE);
                boolean custom = customHtml().exists();
                o.put("custom", custom);
                if (custom) { o.put("name", sp.getString("name", "trakorama.html")); o.put("time", sp.getLong("time", 0)); }
            } catch (Exception ignored) { }
            return o.toString();
        }

        @JavascriptInterface
        public String version() {
            try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
            catch (Exception e) { return ""; }
        }
    }
}
