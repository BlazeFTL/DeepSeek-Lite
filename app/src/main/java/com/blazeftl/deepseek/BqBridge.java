package com.blazeftl.deepseek;

import android.app.Activity;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.Log;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Backs the + attach menu (assets/better_attach.js).
 * Serves two requests on the DeepSeek origin, both guarded by a random per-launch token that only the injected script knows:
 * /__bq/fetch reads a public URL for the page (GitHub, GitLab, Codeberg, HuggingFace, web pages), /__bq/file reads a file
 * from the folder the user picked. Also scans the picked folder.
 */
final class BqBridge {
    private static final String TAG = "DeepSeekLiteBq";
    private static final String HOST = "chat.deepseek.com";
    private static final int MAX_ENTRIES = 20000;
    private static final long DEFAULT_MAX = 60000000L;
    private static final int DEFAULT_TIMEOUT = 60000;
    private static final String UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36";
    private static final Set<String> SKIP_DIRS = new HashSet<>(Arrays.asList(
            "node_modules", ".git", ".idea", ".vscode", ".vs", "dist", "build", "out", "target", "bin", "obj",
            "__pycache__", ".next", ".nuxt", ".gradle", ".venv", "venv", "vendor", "Pods", ".cache", "coverage", ".dart_tool"));

    final String token = UUID.randomUUID().toString().replace("-", "");

    private final Activity activity;
    private final WebView web;
    private final ConcurrentHashMap<Integer, Uri> files = new ConcurrentHashMap<>();
    private final AtomicInteger ids = new AtomicInteger(0);

    BqBridge(Activity activity, WebView web) {
        this.activity = activity;
        this.web = web;
    }

    /** Returns a response for /__bq/ requests, or null so the request is handled as usual. */
    WebResourceResponse intercept(WebResourceRequest request) {
        Uri u = request.getUrl();
        if (!HOST.equals(u.getHost())) return null;
        String path = u.getPath();
        if (path == null || !path.startsWith("/__bq/")) return null;
        if (!"GET".equals(request.getMethod()) || !token.equals(u.getQueryParameter("t"))) return deny();
        if ("/__bq/fetch".equals(path)) return proxy(u);
        if ("/__bq/file".equals(path)) return localFile(u);
        return deny();
    }

    void folderCancelled() {
        js("window.__bqFolder && window.__bqFolder(null)");
    }

    void scanTree(final Uri tree) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                JSONArray out = new JSONArray();
                String rootName = "folder";
                try {
                    android.content.ContentResolver resolver = activity.getContentResolver();
                    String rootId = DocumentsContract.getTreeDocumentId(tree);
                    Uri rootUri = DocumentsContract.buildDocumentUriUsingTree(tree, rootId);
                    android.database.Cursor rc = resolver.query(rootUri,
                            new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
                    if (rc != null) {
                        try {
                            if (rc.moveToFirst() && rc.getString(0) != null) rootName = rc.getString(0);
                        } finally {
                            rc.close();
                        }
                    }
                    files.clear();
                    ArrayList<String[]> stack = new ArrayList<>();
                    stack.add(new String[]{rootId, ""});
                    while (!stack.isEmpty() && out.length() < MAX_ENTRIES) {
                        String[] top = stack.remove(stack.size() - 1);
                        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, top[0]);
                        android.database.Cursor c = resolver.query(children, new String[]{
                                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                                DocumentsContract.Document.COLUMN_MIME_TYPE,
                                DocumentsContract.Document.COLUMN_SIZE}, null, null, null);
                        if (c == null) continue;
                        try {
                            while (c.moveToNext()) {
                                String id = c.getString(0);
                                String name = c.getString(1);
                                if (id == null || name == null) continue;
                                String mime = c.getString(2);
                                long size = c.isNull(3) ? 0L : c.getLong(3);
                                String rel = top[1].isEmpty() ? name : top[1] + "/" + name;
                                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                                    if (!SKIP_DIRS.contains(name)) stack.add(new String[]{id, rel});
                                } else if (out.length() < MAX_ENTRIES) {
                                    int n = ids.incrementAndGet();
                                    files.put(n, DocumentsContract.buildDocumentUriUsingTree(tree, id));
                                    out.put(new JSONObject().put("id", n).put("path", rel).put("size", size));
                                }
                            }
                        } finally {
                            c.close();
                        }
                    }
                } catch (Exception e) {
                    Log.w(TAG, "[scanTree]", e);
                    toast("Folder scan failed: " + e.getMessage());
                }
                try {
                    String json = new JSONObject().put("name", rootName).put("files", out).toString();
                    js("window.__bqFolder && window.__bqFolder(" + json + ")");
                } catch (Exception e) {
                    folderCancelled();
                }
            }
        }).start();
    }

    private void toast(final String msg) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void js(final String code) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                web.evaluateJavascript(code, null);
            }
        });
    }

    private static InputStream empty() {
        return new ByteArrayInputStream(new byte[0]);
    }

    private static WebResourceResponse deny() {
        return new WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", new HashMap<String, String>(), empty());
    }

    private static WebResourceResponse failure(String msg) {
        Map<String, String> headers = new HashMap<>();
        headers.put("X-BQ-Error", Uri.encode(msg == null ? "Network error." : msg));
        headers.put("Cache-Control", "no-store");
        return new WebResourceResponse("application/octet-stream", null, 200, "OK", headers, empty());
    }

    private WebResourceResponse localFile(Uri u) {
        int id;
        try {
            id = Integer.parseInt(u.getQueryParameter("id"));
        } catch (Exception e) {
            return deny();
        }
        Uri uri = files.get(id);
        if (uri == null) return deny();
        InputStream stream;
        try {
            stream = activity.getContentResolver().openInputStream(uri);
        } catch (Exception e) {
            stream = null;
        }
        if (stream == null) return deny();
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-store");
        return new WebResourceResponse("application/octet-stream", null, 200, "OK", headers, stream);
    }

    //Public http(s) hosts only, so the page can never reach the phone itself or the local network
    private static String blockReason(String s) {
        try {
            URL url = new URL(s);
            String proto = url.getProtocol();
            if (!"https".equals(proto)) return "Only https:// links are supported.";
            String host = url.getHost().toLowerCase(Locale.US);
            if (host.isEmpty() || host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".localhost")) {
                return "URL not allowed.";
            }
            for (InetAddress a : InetAddress.getAllByName(host)) {
                if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()) {
                    return "URL not allowed.";
                }
                byte[] b = a.getAddress();
                if (b.length == 16 && (b[0] & 0xFE) == 0xFC) return "URL not allowed.";  //IPv6 unique local
            }
            return null;
        } catch (Exception e) {
            return "URL not allowed.";
        }
    }

    private static long parseLong(String s, long def) {
        try {
            return s == null ? def : Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private WebResourceResponse proxy(Uri u) {
        String target = u.getQueryParameter("u");
        if (target == null) return failure("Missing URL.");
        long max = parseLong(u.getQueryParameter("max"), DEFAULT_MAX);
        int timeout = (int) parseLong(u.getQueryParameter("to"), DEFAULT_TIMEOUT);
        JSONObject hdrs;
        try {
            hdrs = new JSONObject(u.getQueryParameter("h") == null ? "{}" : u.getQueryParameter("h"));
        } catch (Exception e) {
            hdrs = new JSONObject();
        }
        String originHost;
        try {
            originHost = new URL(target).getHost();
        } catch (Exception e) {
            return failure("Invalid URL.");
        }
        String current = target;
        try {
            for (int hop = 0; hop <= 8; hop++) {
                String reason = blockReason(current);
                if (reason != null) return failure(reason);
                URL url = new URL(current);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(timeout);
                conn.setRequestProperty("User-Agent", UA);
                conn.setRequestProperty("Accept", "*/*");
                if (url.getHost().equals(originHost)) {  //headers such as a token never follow a redirect to another host
                    Iterator<String> keys = hdrs.keys();
                    while (keys.hasNext()) {
                        String k = keys.next();
                        conn.setRequestProperty(k, hdrs.optString(k));
                    }
                }
                int code = conn.getResponseCode();
                if (code >= 300 && code <= 399 && code != 304) {
                    String loc = conn.getHeaderField("Location");
                    conn.disconnect();
                    if (loc == null) return failure("Bad redirect.");
                    current = new URL(url, loc).toString();
                    continue;
                }
                if (parseLong(conn.getHeaderField("Content-Length"), -1L) > max) {
                    conn.disconnect();
                    return failure("Response too large.");
                }
                InputStream stream = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
                if (stream == null) stream = empty();
                Map<String, String> headers = new HashMap<>();
                headers.put("X-BQ-Status", String.valueOf(code));
                headers.put("X-BQ-Url", Uri.encode(current));
                headers.put("X-BQ-Type", conn.getContentType() == null ? "" : conn.getContentType());
                headers.put("Cache-Control", "no-store");
                return new WebResourceResponse("application/octet-stream", null, 200, "OK", headers, new LimitedStream(stream, max));
            }
            return failure("Too many redirects.");
        } catch (Exception e) {
            Log.w(TAG, "[proxy] " + current, e);
            return failure(e.getMessage());
        }
    }

    private static final class LimitedStream extends InputStream {
        private final InputStream src;
        private long left;

        LimitedStream(InputStream src, long left) {
            this.src = src;
            this.left = left;
        }

        @Override
        public int read() throws IOException {
            if (left <= 0) {
                if (src.read() >= 0) throw new IOException("Response too large.");
                return -1;
            }
            int b = src.read();
            if (b >= 0) left--;
            return b;
        }

        @Override
        public int read(byte[] buf, int off, int len) throws IOException {
            if (left <= 0) {
                if (src.read() >= 0) throw new IOException("Response too large.");
                return -1;
            }
            int n = src.read(buf, off, (int) Math.min((long) len, left));
            if (n > 0) left -= n;
            return n;
        }

        @Override
        public void close() throws IOException {
            src.close();
        }
    }
}
