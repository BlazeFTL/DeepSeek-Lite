/*
Copyright (c) 2017-2019 Divested Computing Group
This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.
This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
GNU General Public License for more details.
You should have received a copy of the GNU General Public License
along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/
package com.blazeftl.deepseek;

import static android.webkit.WebView.HitTestResult.IMAGE_TYPE;
import android.Manifest;
import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;

import android.media.MediaScannerConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Log;
import android.view.ContextMenu;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.MimeTypeMap;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import android.webkit.ValueCallback;
import android.net.Uri;

import androidx.core.content.FileProvider;
import androidx.webkit.URLUtilCompat;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONObject;


import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private WebView chatWebView = null;
    private static final String STATE_URL = "url";
    private String goneUrl;
    private WebSettings chatWebSettings = null;
    private CookieManager chatCookieManager = null;
    private final Context context = this;
    private String TAG ="DeepSeekLite";
    private String urlToLoad = "https://chat.deepseek.com/";
    private static final String THEME_JS_OBJECT = "deepseekLiteTheme";
    private AssetCache assetCache;
    private BqBridge bq;  //backs the + attach menu: folder scan, fetching repos and web pages
    private Updater updater;
    private boolean focusPromptPending = false;  //opened as the digital assistant, focus the prompt once the page is ready
    private final android.os.Handler barHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable barSampler = this::sampleBars;
    private android.graphics.Bitmap barPixel;
    private boolean barSampling = false;
    private int pageColor = 0xFFFFFFFF;
    private int lastStatusColor = 0;
    private int lastNavColor = 0;
    private int lastLight = -1;
    private int barTargetStatus = 0;
    private int barTargetNav = 0;
    private long barDeadline = 0;
    private boolean barLoop = false;

    private ValueCallback<Uri[]> mUploadMessage;
    private final static int FILE_CHOOSER_REQUEST_CODE = 1;
    private final static int CAPTURE_REQUEST_CODE = 2;
    private final static int FOLDER_REQUEST_CODE = 3;
    private static final String BQ_JS_OBJECT = "deepseekLiteBq";
    private String pickMode;  //"photos" or "camera", set by the + menu for the next file chooser only
    private long pickModeAt = 0;
    private File captureFile;  //file the camera app writes to, for <input capture>
    private Uri captureUri;
    private final static int STORAGE_PERMISSION_REQUEST_CODE = 101;

    private static final String DEEPSEEK_ORIGIN = "https://chat.deepseek.com";
    private static final String DOWNLOAD_JS_OBJECT = "deepseekLiteDownload";
    //A generated file can be made by a frame on another origin. Any frame may load the script and post, but the
    //script only acts inside the DeepSeek page and onFrameMessage() checks the page again.
    private static final java.util.Set<String> FRAME_ORIGINS = Collections.singleton("*");
    private final java.util.Map<String, androidx.webkit.JavaScriptReplyProxy> frameProxies = new java.util.HashMap<>();  //frame origin -> frame

    private String[] pendingBlobDownload;  //url, filename, mimetype waiting for the storage permission

    @Override
    protected void onPause() {
        if (updater != null) updater.pause();
        if (chatCookieManager!=null) chatCookieManager.flush();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (chatWebView != null) chatWebView.saveState(outState);
        else if (goneUrl != null) outState.putString(STATE_URL, goneUrl);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            setTheme(android.R.style.Theme_DeviceDefault_DayNight);
        }
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        //Create the WebView
        chatWebView = findViewById(R.id.chatWebView);
        assetCache = new AssetCache(getApplicationContext());
        bq = new BqBridge(this, chatWebView);
        pageColor = savedBarColor();
        chatWebView.setBackgroundColor(pageColor);
        applySystemBars(pageColor, navFor(pageColor));
        registerForContextMenu(chatWebView);

        //Set cookie options
        chatCookieManager = CookieManager.getInstance();
        chatCookieManager.setAcceptCookie(true);
        chatCookieManager.setAcceptThirdPartyCookies(chatWebView, true);  //Cloudflare Turnstile on the sign-in page runs in a third-party frame

        registerForContextMenu(chatWebView);

        chatWebView.setWebChromeClient(new WebChromeClient(){
            @Override
            public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
                if (consoleMessage.message().contains("NotAllowedError: Write permission denied.")) {  //this error occurs when user copies to clipboard
                    Toast.makeText(context, R.string.error_copy,Toast.LENGTH_LONG).show();
                    return true;
                }
                return false;
            }

            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> filePathCallback, FileChooserParams fileChooserParams) {
                //ACTION_GET_CONTENT grants access to the picked file, no storage permission needed
                finishUpload(null);
                mUploadMessage = filePathCallback;
                Log.d(TAG, "[onShowFileChooser] mode=" + fileChooserParams.getMode() + " capture=" + fileChooserParams.isCaptureEnabled()
                        + " accept=" + java.util.Arrays.toString(fileChooserParams.getAcceptTypes()));

                String mode = takePickMode();  //Camera / Upload Photos in the + menu

                //The page asked for the camera (<input capture>), or the + menu did. createIntent() cannot do that and opens the file picker.
                if ("camera".equals(mode) && startCapture(new String[]{"image/*"})) return true;
                if (fileChooserParams.isCaptureEnabled() && startCapture(fileChooserParams.getAcceptTypes())) return true;

                try {
                    Intent picker = "photos".equals(mode) ? photosIntent() : pickerIntent(fileChooserParams);
                    startActivityForResult(picker, FILE_CHOOSER_REQUEST_CODE);
                } catch (android.content.ActivityNotFoundException e) {
                    finishUpload(null);
                }
                return true;
            }

            @Override
            public void onPermissionRequest(final android.webkit.PermissionRequest request) {
                request.deny();
            }

        });  //needed to share link

        chatWebView.setWebViewClient(new WebViewClient() {
            //Static DeepSeek files come from the disk cache, analytics requests are dropped
            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                android.webkit.WebResourceResponse own = bq.intercept(request);
                return own != null ? own : assetCache.intercept(request);
            }

            @TargetApi(Build.VERSION_CODES.O)
            @Override
            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                goneUrl = view.getUrl();
                chatWebView = null;
                ((android.view.ViewGroup) view.getParent()).removeView(view);
                view.destroy();
                recreate();
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                scheduleBarSample();
                if (focusPromptPending) {
                    focusPromptPending = false;
                    focusPrompt();
                }
            }

            //WebResourceError is API 23+, and the framework only calls this overload on API 23+
            @TargetApi(Build.VERSION_CODES.M)
            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    Log.w(TAG, "[onReceivedError] " + error.getErrorCode() + ": " + error.getDescription() + " @ " + request.getUrl());
                }
            }
        });

        chatWebView.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            if (url.startsWith("data:")) {  //DownloadManager only handles http(s)
                downloadDataUrl(url, URLUtilCompat.getFilenameFromContentDisposition(contentDisposition), mimetype);
                return;
            }
            if (url.startsWith("blob:")) {  //DownloadManager only handles http(s), e.g. generated images are blobs
                downloadBlob(url, URLUtilCompat.getFilenameFromContentDisposition(contentDisposition), mimetype);
                return;
            }
            Uri source = Uri.parse(url);
            Log.d(TAG,"DownloadManager: " + url);
            DownloadManager.Request request = new DownloadManager.Request(source);
            request.addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url));
            request.addRequestHeader("Accept", "text/html, application/xhtml+xml, *" + "/" + "*");
            request.addRequestHeader("Accept-Language", "en-US,en;q=0.7,he;q=0.3");
            request.addRequestHeader("Referer", url);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED); //Notify client once download is completed!
            String filename = URLUtilCompat.getFilenameFromContentDisposition(contentDisposition);
            if (filename == null) filename = URLUtilCompat.guessFileName(url, contentDisposition, mimetype);  // only if getFilenameFromContentDisposition does not work and returns null
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename);
            Toast.makeText(this, getString(R.string.download) + "\n" + filename, Toast.LENGTH_SHORT).show();
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            assert dm != null;
            dm.enqueue(request);
        });

        //Bridge used by downloadBlob(). Only the DeepSeek origin can post to it.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(chatWebView, DOWNLOAD_JS_OBJECT, FRAME_ORIGINS,
                    (view, message, sourceOrigin, isMainFrame, replyProxy) ->
                            onFrameMessage(view, message.getData(), sourceOrigin, replyProxy));
        }
        //Downloads started by the page (blob: or data: links) are read inside the frame that made them
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
                && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(chatWebView, readAsset("download_capture.js"), FRAME_ORIGINS);
        }
        //Pages often revoke a blob URL right after starting the download, before downloadBlob() can read it
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(chatWebView,
                    "(function(){var revoke=URL.revokeObjectURL;" +
                    "URL.revokeObjectURL=function(u){setTimeout(function(){revoke.call(URL,u);},60000);};})();",
                    Collections.singleton(DEEPSEEK_ORIGIN));
        }

        //Element blocker button in the top bar
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(chatWebView, readAsset("element_blocker.js"),
                    Collections.singleton(DEEPSEEK_ORIGIN));
        }

        //Collapses long code blocks to 10 lines, fullscreen viewer with line numbers
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(chatWebView, readAsset("code_blocks.js"),
                    Collections.singleton(DEEPSEEK_ORIGIN));
        }

        //Thinking block: open while the model thinks, collapsed once it is done and in old chats
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(chatWebView, readAsset("think_collapse.js"),
                    Collections.singleton(DEEPSEEK_ORIGIN));
        }

        //+ button in the message box. Replaces the paperclip with a menu: files, folders, GitHub/GitLab/Codeberg/HuggingFace repos, web pages.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                WebViewCompat.addWebMessageListener(chatWebView, BQ_JS_OBJECT, Collections.singleton(DEEPSEEK_ORIGIN),
                        (view, message, sourceOrigin, isMainFrame, replyProxy) -> {
                            String data = message.getData();
                            if (!isMainFrame || data == null) return;
                            if ("pickFolder".equals(data)) {
                                launchFolderPicker();
                            } else if ("pick:photos".equals(data) || "pick:camera".equals(data)) {
                                pickMode = data.substring(5);
                                pickModeAt = SystemClock.uptimeMillis();
                                replyProxy.postMessage("ok");  //the page opens the chooser after this
                            }
                        });
            }
            WebViewCompat.addDocumentStartJavaScript(chatWebView,
                    readAsset("better_attach.js").replace("__BQ_TOKEN__", bq.token),
                    Collections.singleton(DEEPSEEK_ORIGIN));
        }

        //System bars follow the page colour, which DeepSeek switches between light and dark itself
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
                && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addWebMessageListener(chatWebView, THEME_JS_OBJECT, Collections.singleton(DEEPSEEK_ORIGIN),
                    (view, message, sourceOrigin, isMainFrame, replyProxy) -> onPageColor(message.getData()));
            WebViewCompat.addDocumentStartJavaScript(chatWebView, readAsset("theme_sync.js"),
                    Collections.singleton(DEEPSEEK_ORIGIN));
        }

        //Set more options
        chatWebSettings = chatWebView.getSettings();
        //Enable some WebView features
        //Set once at startup and kept, so the page never switches layout under the user
        chatWebSettings.setUserAgentString(modUserAgent());
        //WebView adds X-Requested-With: <package name> to every request, which names this app. An empty allow list removes it.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(chatWebSettings, Collections.<String>emptySet());
        }
        chatWebSettings.setJavaScriptEnabled(true);
        chatWebSettings.setCacheMode(WebSettings.LOAD_DEFAULT);
        chatWebSettings.setDomStorageEnabled(true);
        //Disable some WebView features
        chatWebSettings.setAllowContentAccess(false);
        chatWebSettings.setAllowFileAccess(false);
        chatWebSettings.setBuiltInZoomControls(false);
        chatWebSettings.setDatabaseEnabled(false);
        chatWebSettings.setDisplayZoomControls(false);
        chatWebSettings.setSaveFormData(false);
        chatWebSettings.setGeolocationEnabled(false);
        chatWebSettings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        //Load DeepSeek
        focusPromptPending = isAssistIntent(getIntent());
        String lastUrl = savedInstanceState != null ? savedInstanceState.getString(STATE_URL) : null;
        if (lastUrl != null) {
            chatWebView.loadUrl(lastUrl);
        } else if (savedInstanceState == null || chatWebView.restoreState(savedInstanceState) == null) {
            chatWebView.loadUrl(urlToLoad);
        }

        updater = new Updater(this, () -> !isLight(pageColor));
        updater.check();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (isAssistIntent(intent) && chatWebView != null) focusPrompt();
    }

    //Mode set by the + menu lasts for the next chooser only, and expires if the chooser never opens
    private String takePickMode() {
        String mode = pickMode;
        long at = pickModeAt;
        pickMode = null;
        pickModeAt = 0;
        return mode != null && SystemClock.uptimeMillis() - at < 5000 ? mode : null;
    }

    //Upload Photos: the Files app (not the system photo picker), images only. Recent lists photos, other file types are not offered.
    private static Intent photosIntent() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                        DocumentsContract.buildDocumentUri("com.android.providers.media.documents", "images_root"));
            } catch (RuntimeException ignored) {
            }
        }
        return intent;
    }

    //Folder picked for the + menu. The picked folder is read through /__bq/file, no storage permission needed.
    private void launchFolderPicker() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), FOLDER_REQUEST_CODE);
        } catch (android.content.ActivityNotFoundException e) {
            bq.folderCancelled();
        }
    }

    private static boolean isAssistIntent(Intent intent) {
        return intent != null && Intent.ACTION_ASSIST.equals(intent.getAction());
    }

    //Opened from the home long-press: put the cursor in the prompt box, the page may still be rendering
    private void focusPrompt() {
        chatWebView.evaluateJavascript("(function(){var n=0;(function t(){"
                + "var e=document.querySelector('textarea[name=search],textarea');"
                + "if(e){e.focus();return;}if(++n<60)setTimeout(t,250);})();})();", null);
    }

    private boolean isNight() {
        return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    //Last page colour per system theme, so the bars are right before the page has loaded
    private int savedBarColor() {
        boolean night = isNight();
        return getSharedPreferences("deepseek_lite", MODE_PRIVATE)
                .getInt(night ? "bar_dark" : "bar_light", night ? 0xFF151517 : 0xFFFFFFFF);
    }

    private void onPageColor(String css) {
        int color = parseCssColor(css);
        if (color == 0) return;
        pageColor = color;
        if (chatWebView != null) chatWebView.setBackgroundColor(color);
        getSharedPreferences("deepseek_lite", MODE_PRIVATE).edit()
                .putInt(isNight() ? "bar_dark" : "bar_light", color).apply();
        applySystemBars(color, navFor(color));
        scheduleBarSample();
    }

    private static int parseCssColor(String css) {
        if (css == null) return 0;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("rgba?\\(\\s*(\\d+)[,\\s]+(\\d+)[,\\s]+(\\d+)(?:[,/\\s]+([\\d.]+))?\\s*\\)").matcher(css);
        if (!m.find()) return 0;
        try {
            if (m.group(4) != null && Float.parseFloat(m.group(4)) < 0.5f) return 0;  //transparent
            return 0xFF000000 | ((Integer.parseInt(m.group(1)) & 0xFF) << 16)
                    | ((Integer.parseInt(m.group(2)) & 0xFF) << 8) | (Integer.parseInt(m.group(3)) & 0xFF);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static boolean isLight(int color) {
        return (android.graphics.Color.red(color) * 299 + android.graphics.Color.green(color) * 587
                + android.graphics.Color.blue(color) * 114) / 1000 > 140;
    }

    private static int navFor(int page) {
        return page;
    }

    private static boolean differs(int a, int b) {
        return Math.abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)) >= 4
                || Math.abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)) >= 4
                || Math.abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b)) >= 4;
    }

    private void scheduleBarSample() {
        barDeadline = android.os.SystemClock.uptimeMillis() + 1000;
        if (barLoop) return;
        barLoop = true;
        barHandler.post(barSampler);
    }

    private static int lum(int c) {
        return android.graphics.Color.red(c) * 299 + android.graphics.Color.green(c) * 587 + android.graphics.Color.blue(c) * 114;
    }

    private static int approach(int cur, int target) {
        if (cur == 0 || cur == target) return target;
        int out = 0xFF000000;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int c = (cur >> shift) & 0xFF;
            int t = (target >> shift) & 0xFF;
            int d = t - c;
            out |= (Math.abs(d) <= 2 ? t : c + d / 2) << shift;
        }
        return out;
    }

    private static int dimmed(int base, int top, int page) {
        int out = 0xFF000000;
        for (int shift = 16; shift >= 0; shift -= 8) {
            float f = Math.min(1f, ((top >> shift) & 0xFF) / (float) Math.max(1, (page >> shift) & 0xFF));
            out |= Math.round(((base >> shift) & 0xFF) * f) << shift;
        }
        return out;
    }

    private void barStep(int targetStatus, int targetNav) {
        long now = android.os.SystemClock.uptimeMillis();
        if (targetStatus != barTargetStatus || targetNav != barTargetNav) {
            barTargetStatus = targetStatus;
            barTargetNav = targetNav;
            barDeadline = Math.max(barDeadline, now + 400);
        }
        int status = approach(lastStatusColor, targetStatus);
        int nav = approach(lastNavColor, targetNav);
        applySystemBars(status, nav);
        barSampling = false;
        if (now < barDeadline || status != targetStatus || nav != targetNav) {
            barHandler.postDelayed(barSampler, 24);
        } else {
            barLoop = false;
        }
    }

    private interface PixelListener {
        void onPixel(int color);
    }

    private void samplePixel(int x, int y, PixelListener listener) {
        try {
            android.view.PixelCopy.request(getWindow(), new Rect(x, y, x + 1, y + 1), barPixel,
                    result -> listener.onPixel(result == android.view.PixelCopy.SUCCESS
                            ? (barPixel.getPixel(0, 0) | 0xFF000000) : 0),
                    barHandler);
        } catch (IllegalArgumentException e) {
            listener.onPixel(0);
        }
    }

    private void sampleBars() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || chatWebView == null
                || !chatWebView.isShown() || chatWebView.getWidth() < 16 || chatWebView.getHeight() < 16) {
            barLoop = false;
            return;
        }
        if (barSampling) {
            barHandler.postDelayed(barSampler, 24);
            return;
        }
        if (barPixel == null) barPixel = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888);
        int[] loc = new int[2];
        chatWebView.getLocationInWindow(loc);
        final int x = loc[0] + 6;
        final int topY = loc[1] + 3;
        final int bottomY = loc[1] + chatWebView.getHeight() - 3;
        barSampling = true;
        samplePixel(x, topY, top -> {
            if (top == 0) {
                barSampling = false;
                barLoop = false;
                return;
            }
            if (!differs(top, pageColor)) {
                barStep(pageColor, navFor(pageColor));
                return;
            }
            samplePixel(x, bottomY, bottom -> {
                int estimate = dimmed(navFor(pageColor), top, pageColor);
                barStep(top, bottom != 0 && lum(bottom) > lum(estimate) ? bottom : estimate);
            });
        });
    }

    private static final class BarsBackground extends android.graphics.drawable.Drawable {
        private final View root;
        private final int top;
        private final int bottom;
        private final android.graphics.Paint paint = new android.graphics.Paint();

        BarsBackground(View root, int top, int bottom) {
            this.root = root;
            this.top = top;
            this.bottom = bottom;
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            Rect b = getBounds();
            int inset = root == null ? 0 : root.getPaddingBottom();
            paint.setColor(top);
            canvas.drawRect(b.left, b.top, b.right, b.bottom - inset, paint);
            paint.setColor(bottom);
            canvas.drawRect(b.left, b.bottom - inset, b.right, b.bottom, paint);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
        }

        @SuppressWarnings("deprecation")
        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.OPAQUE;
        }
    }

    @SuppressWarnings("deprecation")
    private void applySystemBars(int status, int nav) {
        if (status == lastStatusColor && nav == lastNavColor) return;
        lastStatusColor = status;
        lastNavColor = nav;
        int light = (isLight(status) ? 1 : 0) | (isLight(nav) ? 2 : 0);
        boolean appearanceChanged = light != lastLight;
        lastLight = light;
        Window window = getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setBackgroundDrawable(new BarsBackground(chatWebView == null ? null : (View) chatWebView.getParent(), status, nav));
        window.setStatusBarColor(status);
        window.setNavigationBarColor(nav);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.setNavigationBarContrastEnforced(false);

        if (!appearanceChanged) return;
        boolean lightStatus = isLight(status);
        boolean lightNav = isLight(nav);
        View decor = window.getDecorView();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.view.WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int s = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
                int n = android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(lightStatus ? s : 0, s);
                controller.setSystemBarsAppearance(lightNav ? n : 0, n);
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            int flags = decor.getSystemUiVisibility();
            flags = lightStatus ? flags | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : flags & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                flags = lightNav ? flags | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : flags & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) scheduleBarSample();
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_UP) scheduleBarSample();
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        scheduleBarSample();
        if (updater != null) updater.resume();
    }

    @Override
    protected void onDestroy() {
        if (updater != null) updater.destroy();
        super.onDestroy();
    }

    //Back closes the code viewer, an open dialog or the mobile sidebar first. Otherwise it goes back in history, then leaves.
    //Everything it looks for is stable: ds-modal-* classes, chat links (/chat/s/), the .the-header bar. No hashed class names.
    private static final String BACK_JS = "(function(){"
            + "function v(e){var r=e.getBoundingClientRect(),c=getComputedStyle(e);return r.width>0&&r.height>0&&c.visibility!=='hidden'&&c.display!=='none';}"
            + "if(window.__bqBack&&window.__bqBack())return true;"
            + "var ov=document.querySelector('.ftl-overlay');"
            + "if(ov){var cb=ov.querySelector('.ftl-hbtn[title=\"Close\"]');if(cb){cb.click();return true;}}"
            + "var m=document.querySelectorAll('.ds-modal-wrapper:not(.ds-modal-wrapper--hide)');"
            + "for(var i=m.length-1;i>=0;i--){if(!v(m[i]))continue;"
            + "var x=m[i].querySelector('.ds-modal-content__close');if(x){x.click();return true;}"
            + "var o=m[i].querySelector('.ds-modal-overlay');if(o){o.click();return true;}}"
            + "var W=window.innerWidth,H=window.innerHeight;"
            + "if(W<768){"
            + "var l=document.querySelectorAll('a[href*=\"/chat/s/\"]'),a=null;"
            + "for(var j=0;j<l.length;j++){if(v(l[j])&&l[j].getBoundingClientRect().right>0){a=l[j];break;}}"
            + "if(a){"
            + "var side=null;"
            + "for(var p=a.parentElement;p&&p!==document.body;p=p.parentElement){"
            + "var q=p.getBoundingClientRect();"
            + "if(q.width>=W*0.95)break;"
            + "if(q.width>0&&q.height>=H*0.8)side=p;}"
            + "if(side){"
            + "var sr=side.getBoundingClientRect();"
            + "if(sr.right<W-8){"
            + "var t=document.elementFromPoint(Math.min(W-2,sr.right+8),H/2);"
            + "if(t&&!side.contains(t)&&t!==document.body&&t!==document.documentElement&&!t.children.length&&!t.textContent.trim()){t.click();return true;}}"
            + "var h=document.querySelector('.the-header [role=\"button\"]');"
            + "if(h){h.click();return true;}}}}"
            + "return false;})()";

    private void handleBack() {
        chatWebView.evaluateJavascript(BACK_JS, value -> {
            if ("true".equals(value)) return;
            if (chatWebView.canGoBack() && !"about:blank".equals(chatWebView.getUrl())) {
                chatWebView.goBack();
            } else {
                finish();
            }
        });
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        //Credit (CC BY-SA 3.0): https://stackoverflow.com/a/6077173
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_BACK:
                    handleBack();
                    return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private String readAsset(String name) {
        try (java.io.InputStream in = getAssets().open(name)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            return out.toString("UTF-8");
        } catch (IOException e) {
            Log.e(TAG, "[readAsset] " + name, e);
            return "";
        }
    }

    //A blob URL only exists inside the page that created it, so the page reads it and posts the bytes back
    private void downloadBlob(String url, String filename, String mimetype) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            Log.w(TAG, "[downloadBlob] WEB_MESSAGE_LISTENER not supported");
            downloadFailed(new IOException("WebView too old, update it"));
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingBlobDownload = new String[]{url, filename, mimetype};
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, STORAGE_PERMISSION_REQUEST_CODE);
            return;
        }
        if (!url.startsWith("blob:" + DEEPSEEK_ORIGIN + "/")) {  //made by another frame, only that frame can read it
            askFrame(url, filename, mimetype);
            return;
        }
        Log.d(TAG, "[downloadBlob] " + url);
        String js = "(function(){" +
                "var post=function(m){" + DOWNLOAD_JS_OBJECT + ".postMessage(JSON.stringify(m));};" +
                "fetch(" + JSONObject.quote(url) + ")" +
                ".then(function(r){return r.blob();})" +
                ".then(function(b){" +
                "var fr=new FileReader();" +
                "fr.onload=function(){post({name:" + JSONObject.quote(filename == null ? "" : filename) +
                ",type:b.type||" + JSONObject.quote(mimetype == null ? "" : mimetype) + ",data:fr.result});};" +
                "fr.onerror=function(){post({error:String(fr.error)});};" +
                "fr.readAsDataURL(b);})" +
                ".catch(function(e){post({error:String(e)});});" +
                "})();";
        chatWebView.evaluateJavascript(js, null);
    }

    //Every frame registers at load, so a blob made by a frame on another origin can be read by that frame
    private void onFrameMessage(WebView view, String data, Uri sourceOrigin, androidx.webkit.JavaScriptReplyProxy replyProxy) {
        if (data == null || view == null) return;
        String page = view.getUrl();
        if (page == null || !page.startsWith(DEEPSEEK_ORIGIN + "/")) return;  //only frames inside the DeepSeek page may save files
        if (data.startsWith("{\"hello\"")) {
            frameProxies.put(originKey(String.valueOf(sourceOrigin)), replyProxy);
            return;
        }
        onBlobReceived(data);
    }

    private static String originKey(String origin) {
        return origin.endsWith("/") ? origin.substring(0, origin.length() - 1) : origin;
    }

    //"blob:https://host/uuid" -> "https://host", "blob:null/uuid" -> "null"
    private static String blobOrigin(String url) {
        String rest = url.substring(5);
        int scheme = rest.indexOf("//");
        int slash = rest.indexOf('/', scheme >= 0 ? scheme + 2 : 0);
        return originKey(slash < 0 ? rest : rest.substring(0, slash));
    }

    private void askFrame(String url, String filename, String mimetype) {
        String origin = blobOrigin(url);
        androidx.webkit.JavaScriptReplyProxy proxy = frameProxies.get(origin);
        if (proxy == null) {
            Log.w(TAG, "[askFrame] no frame for " + url);
            downloadFailed(new IOException("blob from " + origin + ", frame not reachable"));
            return;
        }
        Log.d(TAG, "[askFrame] " + url);
        try {
            proxy.postMessage("{\"get\":" + JSONObject.quote(url)
                    + ",\"name\":" + JSONObject.quote(filename == null ? "" : filename)
                    + ",\"type\":" + JSONObject.quote(mimetype == null ? "" : mimetype) + "}");
        } catch (RuntimeException e) {
            downloadFailed(e);
        }
    }

    private void onBlobReceived(String json) {
        new Thread(() -> {  //decoding and writing a large file would block the UI thread
            try {
                JSONObject blob = new JSONObject(json);
                if (blob.has("error")) throw new IOException(blob.getString("error"));
                String data = blob.getString("data");
                byte[] bytes = Base64.decode(data.substring(data.indexOf(',') + 1), Base64.DEFAULT);
                String type = blob.optString("type");
                if (type.isEmpty() && data.startsWith("data:")) type = data.substring(5, Math.max(5, data.indexOf(';')));
                saveDownload(bytes, blob.optString("name"), type);
            } catch (Exception e) {
                downloadFailed(e);
            }
        }).start();
    }

    //DownloadManager cannot fetch data: links, so decode them here
    private void downloadDataUrl(String url, String filename, String mimetype) {
        new Thread(() -> {
            try {
                int comma = url.indexOf(',');
                if (comma < 0) throw new IOException("bad data link");
                String head = url.substring(5, comma);
                String body = Uri.decode(url.substring(comma + 1));
                byte[] bytes = head.toLowerCase(Locale.US).contains(";base64")
                        ? Base64.decode(body, Base64.DEFAULT)
                        : body.getBytes("UTF-8");
                String type = mimetype == null || mimetype.isEmpty() ? head.split(";")[0] : mimetype;
                saveDownload(bytes, filename, type);
            } catch (Exception e) {
                downloadFailed(e);
            }
        }).start();
    }

    //"image/svg+xml;charset=utf-8" -> "image/svg+xml"
    private static String cleanMime(String mimetype) {
        if (mimetype == null) return "";
        int semi = mimetype.indexOf(';');
        return (semi >= 0 ? mimetype.substring(0, semi) : mimetype).trim().toLowerCase(Locale.US);
    }

    private void saveDownload(byte[] bytes, String name, String mimetype) throws IOException {
        String mime = cleanMime(mimetype);
        String filename = blobFilename(name == null ? "" : name, mime);
        String saved;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                saved = saveToMediaStore(bytes, filename, mime);
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "[saveDownload] retrying without MIME type", e);
                saved = saveToMediaStore(bytes, filename, "");
            }
        } else {
            saved = saveToDownloadsDir(bytes, filename, mime);
        }
        final String shown = saved;
        runOnUiThread(() -> Toast.makeText(context, getString(R.string.download_saved) + "\n" + shown, Toast.LENGTH_SHORT).show());
    }

    private void downloadFailed(Throwable e) {
        Log.e(TAG, "[download] failed", e);
        String reason = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
        if (reason.length() > 90) reason = reason.substring(0, 90);
        final String text = getString(R.string.download_failed) + ": " + reason;
        runOnUiThread(() -> Toast.makeText(context, text, Toast.LENGTH_LONG).show());
    }

    private static String blobFilename(String name, String mimetype) {
        name = name.replaceAll("[/\\\\:]", "_");  //never let the page pick a directory
        if (name.isEmpty() || name.startsWith(".")) {
            name = "DeepSeek_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        }
        String extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimetype);
        if (extension == null && "image/svg+xml".equals(mimetype)) extension = "svg";
        if (extension != null && !name.contains(".")) name += "." + extension;
        return name;
    }

    @TargetApi(Build.VERSION_CODES.Q)
    private String saveToMediaStore(byte[] bytes, String filename, String mimetype) throws IOException {
        ContentResolver resolver = getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, filename);
        if (!mimetype.isEmpty()) values.put(MediaStore.Downloads.MIME_TYPE, mimetype);  //empty: let MediaStore infer it from the name
        values.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri item = resolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values);
        if (item == null) throw new IOException("MediaStore insert failed for " + filename);
        try (OutputStream out = resolver.openOutputStream(item)) {
            if (out == null) throw new IOException("Cannot open " + item);
            out.write(bytes);
        } catch (IOException e) {
            resolver.delete(item, null, null);
            throw e;
        }
        values.clear();
        values.put(MediaStore.Downloads.IS_PENDING, 0);
        resolver.update(item, values, null, null);
        return filename;
    }

    private String saveToDownloadsDir(byte[] bytes, String filename, String mimetype) throws IOException {
        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create " + dir);
        int dot = filename.lastIndexOf('.');
        String base = dot > 0 ? filename.substring(0, dot) : filename;
        String extension = dot > 0 ? filename.substring(dot) : "";
        File file = new File(dir, filename);
        for (int i = 1; file.exists(); i++) file = new File(dir, base + " (" + i + ")" + extension);  //do not overwrite
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
        MediaScannerConnection.scanFile(context, new String[]{file.getAbsolutePath()},
                mimetype.isEmpty() ? null : new String[]{mimetype}, null);
        return file.getName();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent intent) {
        super.onActivityResult(requestCode, resultCode, intent);
        if (requestCode == FILE_CHOOSER_REQUEST_CODE) {
            finishUpload(pickedUris(resultCode, intent));
        } else if (requestCode == CAPTURE_REQUEST_CODE) {
            File file = captureFile;
            Uri uri = captureUri;
            captureFile = null;
            captureUri = null;
            Uri[] result = null;
            if (resultCode == RESULT_OK) {
                if (file != null && file.length() > 0) result = new Uri[]{uri};
                else if (file == null && intent != null && intent.getData() != null) result = new Uri[]{intent.getData()};  //sound recorder
            }
            if (result == null && file != null) file.delete();  //cancelled, drop the empty file
            finishUpload(result);
        } else if (requestCode == FOLDER_REQUEST_CODE) {
            Uri tree = resultCode == RESULT_OK && intent != null ? intent.getData() : null;
            if (tree == null) bq.folderCancelled();
            else bq.scanTree(tree);
        }
    }

    //Answers the page's file chooser once. Null means nothing was chosen.
    private void finishUpload(Uri[] result) {
        ValueCallback<Uri[]> callback = mUploadMessage;
        mUploadMessage = null;
        if (callback != null) callback.onReceiveValue(result);
    }

    //parseResult() only reads getData(), so a multi selection (ClipData) came back empty and nothing was attached
    private static Uri[] pickedUris(int resultCode, Intent intent) {
        if (resultCode != RESULT_OK || intent == null) return null;
        ArrayList<Uri> uris = new ArrayList<>();
        ClipData clip = intent.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri uri = clip.getItemAt(i).getUri();
                if (uri != null && !uris.contains(uri)) uris.add(uri);
            }
        }
        Uri single = intent.getData();
        if (single != null && !uris.contains(single)) uris.add(single);
        return uris.isEmpty() ? null : uris.toArray(new Uri[0]);
    }

    //Picker for the accept types the page asked for (all of them, not only the first), with multi select when allowed
    private static Intent pickerIntent(WebChromeClient.FileChooserParams params) {
        java.util.LinkedHashSet<String> types = new java.util.LinkedHashSet<>();
        boolean any = false;
        String[] accept = params.getAcceptTypes();
        if (accept != null) {
            for (String raw : accept) {
                if (raw == null) continue;
                for (String part : raw.split(",")) {
                    String type = part.trim().toLowerCase(Locale.US);
                    if (type.isEmpty()) continue;
                    if (type.startsWith(".")) type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(type.substring(1));
                    if (type == null || type.indexOf('/') < 0) any = true;  //unknown extension, do not filter
                    else types.add(type);
                }
            }
        }
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        if (any || types.isEmpty()) {
            intent.setType("*/*");
        } else if (types.size() == 1) {
            intent.setType(types.iterator().next());
        } else {
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, types.toArray(new String[0]));
        }
        if (params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        return intent;
    }

    private static String captureKind(String[] accept) {
        boolean image = false, video = false, audio = false;
        if (accept != null) {
            for (String raw : accept) {
                String type = raw == null ? "" : raw.trim().toLowerCase(Locale.US);
                if (type.startsWith("image/")) image = true;
                else if (type.startsWith("video/")) video = true;
                else if (type.startsWith("audio/")) audio = true;
            }
        }
        if (video && !image) return "video";
        if (audio && !image && !video) return "audio";
        return "image";
    }

    //Opens the camera (or video / sound recorder). The camera app needs no permission from this app, so CAMERA must stay out of the manifest.
    //Returns false when it cannot start, so the caller falls back to the file picker.
    private boolean startCapture(String[] accept) {
        String kind = captureKind(accept);
        try {
            Intent intent;
            if ("audio".equals(kind)) {
                intent = new Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION);
            } else {
                boolean video = "video".equals(kind);
                File dir = new File(getCacheDir(), "captures");
                if (!dir.isDirectory() && !dir.mkdirs()) return false;
                File[] old = dir.listFiles();
                long limit = System.currentTimeMillis() - 24L * 60 * 60 * 1000;  //an earlier capture may still be waiting to be sent
                if (old != null) {
                    for (File f : old) {
                        if (f.lastModified() < limit) f.delete();
                    }
                }
                String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
                captureFile = new File(dir, (video ? "VID_" : "IMG_") + stamp + (video ? ".mp4" : ".jpg"));
                captureUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", captureFile);
                intent = new Intent(video ? MediaStore.ACTION_VIDEO_CAPTURE : MediaStore.ACTION_IMAGE_CAPTURE);
                intent.putExtra(MediaStore.EXTRA_OUTPUT, captureUri);
                intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                intent.setClipData(ClipData.newRawUri("", captureUri));
            }
            startActivityForResult(intent, CAPTURE_REQUEST_CODE);
            return true;
        } catch (RuntimeException e) {  //includes ActivityNotFoundException
            Log.w(TAG, "[startCapture] " + kind, e);
            captureFile = null;
            captureUri = null;
            return false;
        }
    }

    @Override
    public void onCreateContextMenu(ContextMenu menu, View v, ContextMenu.ContextMenuInfo menuInfo) {
        super.onCreateContextMenu(menu, v, menuInfo);
        WebView.HitTestResult result = chatWebView.getHitTestResult();
        String url = "";
        if (result.getExtra() != null) {
            if (result.getType() == IMAGE_TYPE) {
                url = result.getExtra();
                if (url.startsWith("blob:")) {
                    downloadBlob(url, null, null);
                    return;
                }
                Uri source = Uri.parse(url);
                DownloadManager.Request request = new DownloadManager.Request(source);
                request.addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url));
                request.addRequestHeader("Accept", "text/html, application/xhtml+xml, *" + "/" + "*");
                request.addRequestHeader("Accept-Language", "en-US,en;q=0.7,he;q=0.3");
                request.addRequestHeader("Referer", url);
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED); //Notify client once download is completed!
                String filename = URLUtil.guessFileName(url, null, "image/jpeg");
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename);
                Toast.makeText(this, getString(R.string.download) + "\n" + filename, Toast.LENGTH_SHORT).show();
                DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                assert dm != null;
                dm.enqueue(request);
            }
        }
    }

    public String modUserAgent() {
        return WebSettings.getDefaultUserAgent(context)
                .replace("; wv", "")
                .replaceAll("Version/[\\d.]+\\s", "");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == STORAGE_PERMISSION_REQUEST_CODE) {
            String[] download = pendingBlobDownload;
            pendingBlobDownload = null;
            if (granted && download != null) downloadBlob(download[0], download[1], download[2]);
            else Toast.makeText(context, R.string.download_failed, Toast.LENGTH_SHORT).show();
        }
    }

}
