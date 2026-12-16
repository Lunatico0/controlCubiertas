package com.codebypittana.tireops;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.provider.Settings;
import android.webkit.MimeTypeMap;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.core.content.FileProvider;
import androidx.core.content.pm.PackageInfoCompat;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import androidx.activity.result.ActivityResult;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lo que la app de escritorio resuelve con Electron, en Android:
 *
 *  - Actualizador propio: el frontend busca la versión en GitHub Releases (igual que escritorio)
 *    y acá se baja el APK y se le entrega al instalador del sistema.
 *  - Impresión: en el WebView de Android window.print() no hace nada. El comprobante llega como
 *    documento HTML completo, se carga en un WebView aparte y se manda al PrintManager, que abre
 *    el diálogo de impresión del sistema. Igual que en la web, no hay forma de saber si el papel
 *    salió: se responde "despachado", nunca "impreso".
 */
@CapacitorPlugin(name = "TireOpsNative")
public class TireOpsNativePlugin extends Plugin {

    private static final String UPDATES_DIR = "updates";
    private static final String APK_MIME = "application/vnd.android.package-archive";
    // Origen con el que Capacitor sirve la app. El comprobante se carga con esta base para que
    // las fuentes del bundle (https://localhost/assets/...) resuelvan sin internet.
    private static final String APP_ORIGIN = "https://localhost";

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    // El PrintDocumentAdapter vive mientras el WebView vive: si el GC se lo lleva a mitad del
    // diálogo, el trabajo de impresión queda vacío. Se guarda hasta el próximo comprobante.
    private WebView printWebView;
    // Handler propio: el WebView de impresión no está adjunto a ninguna ventana, y View.postDelayed
    // en una vista sin ventana queda encolado hasta que se adjunte (o sea, nunca).
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    // ---------------------------------------------------------------- versión

    @PluginMethod
    public void getVersion(PluginCall call) {
        try {
            Context ctx = getContext();
            PackageInfo info = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            JSObject res = new JSObject();
            res.put("version", info.versionName);
            res.put("versionCode", PackageInfoCompat.getLongVersionCode(info));
            call.resolve(res);
        } catch (PackageManager.NameNotFoundException e) {
            call.reject("No se pudo leer la versión instalada");
        }
    }

    // ---------------------------------------------------------------- actualizador

    private File updatesDir() {
        File dir = new File(getContext().getCacheDir(), UPDATES_DIR);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    @PluginMethod
    public void downloadApk(PluginCall call) {
        final String url = call.getString("url");
        final String version = call.getString("version", "");
        if (url == null || !url.startsWith("https://")) {
            call.reject("URL de descarga inválida");
            return;
        }
        final String safeVersion = version.replaceAll("[^0-9.]", "");

        io.execute(() -> {
            File dir = updatesDir();
            // Un APK viejo ocupa 10 MB por versión: al bajar uno nuevo se limpian los anteriores.
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) f.delete();

            File out = new File(dir, "TireOps-" + (safeVersion.isEmpty() ? "update" : safeVersion) + ".apk");
            File tmp = new File(dir, out.getName() + ".part");
            HttpURLConnection conn = null;
            try {
                // GitHub redirige el asset a otro host https: HttpURLConnection sigue esa
                // redirección sola (mismo protocolo).
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.setRequestProperty("User-Agent", "TireOps-Updater");
                int code = conn.getResponseCode();
                if (code != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + code);
                if (!"https".equals(conn.getURL().getProtocol())) throw new IOException("La descarga dejó de ser segura");

                long total = conn.getContentLengthLong();
                long done = 0;
                int lastPct = -1;
                try (InputStream in = new BufferedInputStream(conn.getInputStream());
                     OutputStream os = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        os.write(buf, 0, n);
                        done += n;
                        if (total > 0) {
                            int pct = (int) (done * 100 / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                JSObject p = new JSObject();
                                p.put("percent", pct);
                                p.put("transferred", done);
                                p.put("total", total);
                                notifyListeners("downloadProgress", p);
                            }
                        }
                    }
                }
                if (total > 0 && done != total) throw new IOException("Descarga incompleta");
                if (!tmp.renameTo(out)) throw new IOException("No se pudo guardar el archivo");

                // Antes de ofrecerlo al instalador: que sea un APK legible y de ESTA app. La firma
                // la verifica Android al instalar (una firma distinta no puede pisar la app).
                PackageInfo pkg = getContext().getPackageManager().getPackageArchiveInfo(out.getPath(), 0);
                if (pkg == null || !getContext().getPackageName().equals(pkg.packageName)) {
                    out.delete();
                    throw new IOException("El archivo descargado no es una actualización de TireOps");
                }

                JSObject res = new JSObject();
                res.put("path", out.getAbsolutePath());
                call.resolve(res);
            } catch (Exception e) {
                tmp.delete();
                call.reject("No se pudo descargar la actualización: " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    @PluginMethod
    public void installApk(PluginCall call) {
        String path = call.getString("path");
        File apk;
        try {
            apk = path == null ? null : new File(path).getCanonicalFile();
            // Sólo se instala lo que bajó este plugin: nada fuera de cache/updates.
            if (apk == null || !apk.isFile() || !apk.getParentFile().equals(updatesDir().getCanonicalFile())) {
                call.reject("No se encontró la actualización descargada. Descargala de nuevo.");
                return;
            }
        } catch (IOException e) {
            call.reject("No se encontró la actualización descargada. Descargala de nuevo.");
            return;
        }

        Context ctx = getContext();
        // Android 8+: el permiso "instalar apps desconocidas" es por app y lo da el usuario en
        // Ajustes. Sin él, el intent de instalación falla en silencio.
        if (!ctx.getPackageManager().canRequestPackageInstalls()) {
            Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.getPackageName()));
            settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(settings);
            JSObject res = new JSObject();
            res.put("started", false);
            res.put("needsPermission", true);
            call.resolve(res);
            return;
        }

        Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", apk);
        // ACTION_INSTALL_PACKAGE con EXTRA_RETURN_RESULT (y no ACTION_VIEW) porque es el único que
        // devuelve resultado: si el usuario cancela o la instalación falla, el modal tiene que
        // salir de "Instalando". Si sale bien, Android reemplaza la app y este callback no llega.
        @SuppressWarnings("deprecation")
        Intent install = new Intent(Intent.ACTION_INSTALL_PACKAGE);
        install.setDataAndType(uri, APK_MIME);
        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        install.putExtra(Intent.EXTRA_RETURN_RESULT, true);
        startActivityForResult(call, install, "installResult");
    }

    @ActivityCallback
    private void installResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        JSObject res = new JSObject();
        res.put("started", true);
        if (result.getResultCode() == android.app.Activity.RESULT_OK) {
            res.put("installed", true);
        } else if (result.getResultCode() == android.app.Activity.RESULT_CANCELED) {
            res.put("cancelled", true);
        } else {
            res.put("failed", true);
        }
        call.resolve(res);
    }

    // ---------------------------------------------------------------- impresión

    @PluginMethod
    public void printHtml(PluginCall call) {
        final String html = call.getString("html");
        final String jobName = call.getString("jobName", "TireOps");
        if (html == null || html.isEmpty()) {
            call.reject("No hay nada para imprimir");
            return;
        }
        getActivity().runOnUiThread(() -> {
            try {
                WebView wv = new WebView(getActivity());
                // JS prendido sólo para el script que achica el comprobante a una hoja.
                wv.getSettings().setJavaScriptEnabled(true);
                wv.getSettings().setAllowFileAccess(false);
                wv.getSettings().setAllowContentAccess(false);
                wv.setWebViewClient(new PrintClient(call, jobName));
                printWebView = wv;
                wv.loadDataWithBaseURL(APP_ORIGIN + "/", html, "text/html", "UTF-8", null);
            } catch (Exception e) {
                call.reject("No se pudo preparar la impresión: " + e.getMessage());
            }
        });
    }

    private class PrintClient extends WebViewClient {
        private final PluginCall call;
        private final String jobName;
        private boolean started = false;

        PrintClient(PluginCall call, String jobName) {
            this.call = call;
            this.jobName = jobName;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return true; // el comprobante no navega a ningún lado
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri u = request.getUrl();
            if (!"https".equals(u.getScheme()) || !"localhost".equals(u.getHost())) return null;
            // Los assets del bundle (fuentes) los sirve el WebView del bridge, no éste: se leen
            // directo de assets/public, que es donde Capacitor copia el build.
            String p = u.getPath() == null ? "" : u.getPath();
            if (p.contains("..")) return notFound();
            try {
                InputStream in = getContext().getAssets().open("public" + p);
                String ext = MimeTypeMap.getFileExtensionFromUrl(p);
                String mime = "woff2".equals(ext) ? "font/woff2" : MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                return new WebResourceResponse(mime != null ? mime : "application/octet-stream", null, in);
            } catch (IOException e) {
                return notFound();
            }
        }

        private WebResourceResponse notFound() {
            return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, null);
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            if (started) return;
            started = true;
            waitFontsThenPrint(view, 0);
        }

        // Espera a que las fuentes terminen de cargar (y con ellas el ajuste a una hoja, que corre
        // en document.fonts.ready). Tope de ~3 s: sin fuentes igual se imprime.
        private void waitFontsThenPrint(WebView view, int tries) {
            view.evaluateJavascript("(document.fonts ? document.fonts.status : 'loaded')", value -> {
                if (value != null && value.contains("loading") && tries < 30) {
                    MAIN.postDelayed(() -> waitFontsThenPrint(view, tries + 1), 100);
                } else {
                    MAIN.postDelayed(() -> dispatch(view), 250);
                }
            });
        }

        private void dispatch(WebView view) {
            try {
                PrintManager pm = (PrintManager) getActivity().getSystemService(Context.PRINT_SERVICE);
                PrintDocumentAdapter adapter = view.createPrintDocumentAdapter(jobName);
                PrintAttributes attrs = new PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .build();
                pm.print(jobName, adapter, attrs);
                JSObject res = new JSObject();
                res.put("dispatched", true);
                call.resolve(res);
            } catch (Exception e) {
                call.reject("No se pudo abrir la impresión: " + e.getMessage());
            }
        }
    }
}
