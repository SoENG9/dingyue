package com.dingyue.app;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 订阅管家 · 单页 WebView 壳（v42）。
 *
 * v42 追加：跟随系统语言（中文 / English）。
 *  - 系统 locale 经 LANG_JS 注入到 <head> 之后，早于页面内的 i18n 引擎执行，
 *    写成 window.__dySysLang（形如 "zh-CN" / "en-US"）；页面据此判定
 *    zh* => 中文、其余 => English；浏览器直开时用 navigator.language 兜底。
 *  - Manifest 的 configChanges 未含 locale：用户在系统设置里改语言时，
 *    Android 会销毁并重建 Activity，页面重新加载即自动切换到新语言；
 *    localStorage 同源保留，数据不丢。无需额外运行时桥接。
 *  - LANG_JS 的 tag 只保留 [A-Za-z0-9-]，避免任何字符破坏 JS 字符串字面量。
 *  - 通知桥 / 主题桥 / 返回键 / 顶部 inset 桥 / 状态栏外观全部与 v39 一致。
 *
 * v39 追加：状态栏区域由页面背景直接铺满（顶部零原生垫色）——
 * 页面顶部有 .glow 光晕渐变，v37/v38 在状态栏区域垫纯色会拼出一条色差缝
 * （真机截图实测）。改为 WebView 延伸到状态栏底下，顶部高度经
 * __dySetInsetTop 桥接给页面、顶栏自行留白，颜色天然一致。
 * 左右/底部 insets 照旧原生补边。
 *
 * v38 追加：状态栏外观跟页面「实际」主题走——页面 applyTheme 经 DyBridge.theme()
 * 推送 light/dark，壳层刷 insets 补边底色 + 状态栏图标明暗 + (API<35) 系统栏底色。
 * 修复「应用内切浅色 + 系统深色时状态栏区黑底白字」的真机问题。
 *
 * v37 整改（对照 Play 上架审计）：
 * 1) 包名 cn.workbuddy.dingyue -> com.dingyue.app（商标冒用风险整改）；
 * 2) targetSdk 35 -> 36（2026-08-31 起 Play 强制）；edge-to-edge 在 35+ 强制生效，
 *    API 30+ 用 WindowInsets 监听给 WebView 补 systemBars/cutout/navBar/IME 边距，
 *    键盘弹出时页面视口跟手收缩（页面侧 max-height:100dvh 配合）；
 * 3) 真机弹层偏右下整改：移除 setUseWideViewPort/setLoadWithOverviewMode——
 *    这两个是给"没有 viewport meta 的老页面"用的，会把布局视口扩到内容宽、
 *    页面整体缩放，fixed 弹层因此铺在比屏幕大的视口上整体偏右下；
 *    本页面自带标准 viewport meta，锁死 device-width 即可；
 * 4) 收紧：setAllowFileAccess(false) / setAllowContentAccess(false)，
 *    Manifest allowBackup=false（单机零依赖应用无需系统备份通道）。
 *
 * 其余机制与 v18~v36 一致：
 * 1) assets/index.html 当作 https://dingyue.app/index.html 提供（稳定 origin，
 *    localStorage 可靠持久化），所有请求本地应答，不发起真实网络访问；
 * 2) window.Notification 桥接到原生通知栏 + POST_NOTIFICATIONS 运行时权限；
 * 3) 系统 deep/light 由原生 Configuration.uiMode 作权威来源注入 matchMedia 桥。
 */
public class MainActivity extends Activity {

    private static final String TAG = "DingyueShell";
    private static final String HOST = "dingyue.app";
    private static final String SCHEME = "https";
    private static final String BASE = SCHEME + "://" + HOST + "/";
    private static final int REQ_NOTIF = 1001;
    private static final int NOTIF_ID = 1001;
    private static final String PERM_NOTIF = "android.permission.POST_NOTIFICATIONS";
    private static final String RES_NOTIF = "android.webkit.resource.NOTIFICATIONS";
    private static final String CH_ID = "dingyue_due";

    /* 与页面 --bg 一致的窗底色：edge-to-edge 下 insets 补边区域露出这个颜色 */
    private static final int BG_DARK = 0xFF0D0F12;
    private static final int BG_LIGHT = 0xFFF3EFE6;

    /* 注入到 <head>：用原生通知栏接管页面的 Notification 调用。
       state() 未授权时返回 'default'（而非 'denied'），页面才会走 requestPermission 分支。 */
    private static final String NOTIFY_JS = "<script>(function(){"
        + "function N(t,o){o=o||{};"
        + "try{DyBridge.post(String(t||''),String(o.body||''));}catch(e){}"
        + "this.close=function(){};this.onclick=null;}"
        + "Object.defineProperty(N,'permission',{get:function(){"
        + "try{return DyBridge.state();}catch(e){return 'default';}}});"
        + "N.requestPermission=function(cb){"
        + "return new Promise(function(resolve){"
        + "window.__dyPermCb=function(p){if(typeof cb==='function')cb(p);resolve(p);};"
        + "try{DyBridge.request();}catch(e){window.__dyPermCb('denied');}"
        + "});};"
        + "window.Notification=N;"
        + "})();</script>";

    /* 注入到 <head>：把系统夜模式桥接成 prefers-color-scheme 媒体查询。 */
    private static final String THEME_JS = "<script>(function(){"
        + "var K='__dySystemLight';"
        + "window[K]=__DY_SYS_LIGHT__;"
        + "var L=[];"
        + "var orig=window.matchMedia?window.matchMedia.bind(window):null;"
        + "function blank(q){return {media:q,matches:false,onchange:null,"
        + "addListener:function(){},removeListener:function(){},"
        + "addEventListener:function(){},removeEventListener:function(){},"
        + "dispatchEvent:function(){return false;}};}"
        + "window.matchMedia=function(q){"
        + "q=String(q||'');"
        + "if(q.indexOf('prefers-color-scheme')<0)return orig?orig(q):blank(q);"
        + "var wantLight=q.indexOf('dark')<0;"
        + "var o={media:q,_cb:[],onchange:null,"
        + "addListener:function(f){if(f)this._cb.push(f);},"
        + "removeListener:function(f){var a=this._cb;a=a.filter(function(x){return x!==f;});},"
        + "addEventListener:function(t,f){if(t==='change'&&f)this._cb.push(f);},"
        + "removeEventListener:function(t,f){this._cb=this._cb.filter(function(x){return x!==f;});},"
        + "dispatchEvent:function(){return true;},"
        + "_fire:function(){"
        + "var e={matches:this.matches,media:this.media},a=this._cb.slice(),i;"
        + "for(i=0;i<a.length;i++){try{a[i](e);}catch(x){}}"
        + "if(typeof this.onchange==='function'){try{this.onchange(e);}catch(x){}}"
        + "}};"
        + "Object.defineProperty(o,'matches',{get:function(){"
        + "var v=!!window[K];return wantLight?v:!v;}});"
        + "L.push(o);return o;};"
        + "window.__dyOnSchemeChange=function(v){"
        + "v=!!v;if(window[K]===v)return;"
        + "window[K]=v;"
        + "for(var i=0;i<L.length;i++){try{L[i]._fire();}catch(x){}}"
        + "};"
        + "})();</script>";

    /* v42：注入到 <head> 开标签之后（必须早于页面内的 <script id="dyI18n">）。
       把系统 locale 写成 window.__dySysLang，供 i18n 引擎判定中文 / English。
       占位符 __DY_SYS_LANG__ 在 shouldInterceptRequest 里替换为真实 tag。 */
    private static final String LANG_JS = "<script>(function(){"
        + "window.__dySysLang='__DY_SYS_LANG__';"
        + "})();</script>";

    /* 返回键：优先关闭页面里最上层的浮层，没有可关的才退出 App。 */
    private static final String BACK_JS =
        "(function(){" +
        "if(window.__dyBack)return;" +
        "window.__dyBack=function(){" +
        "function V(e){if(!e)return false;var r=e.getBoundingClientRect();return r.width>0&&r.height>0;}" +
        "var dp=document.querySelector('#datePop');" +
        "if(dp&&!dp.hidden){var q=dp.querySelector('#dpScrim');if(q){q.click();return '1';}}" +
        "var cc=document.querySelector('.cdc-layer [data-act=cancel]');" +
        "if(cc&&V(cc)){cc.click();return '1';}" +
        "var dc=document.querySelector('#delConfirm');" +
        "if(dc&&!dc.hidden){var c=dc.querySelector('#delCancel');if(c){c.click();return '1';}}" +
        "var sh=document.querySelector('#sheet');" +
        "if(sh&&sh.classList.contains('is-open')){var x=sh.querySelector('#closeBtn');if(x){x.click();return '1';}}" +
        "var md=document.querySelector('#modal');" +
        "if(md&&md.classList.contains('is-open')){var y=md.querySelector('#closeDetail');if(y){y.click();return '1';}}" +
        "return '0';" +
        "};})();";

    private WebView wv;
    private FrameLayout root;
    private PermissionRequest pendingNotif;
    private boolean backBusy = false;
    private boolean pageLoaded = false;
    /* v38：页面「实际」主题（浅色=true）。页面有三态主题（自动/深/浅），可与系统不同，
       状态栏底色/图标明暗必须跟页面走——由页面经 DyBridge.theme() 桥接同步。
       初值先按系统猜一次，页面加载后第一条 theme() 消息即纠正。 */
    private boolean pageLight = true;
    /* v39：顶部安全区（状态栏/挖孔高度，原生 px）。WebView 顶部不再垫原生
       色（页面背景+顶部光晕要直接铺到状态栏底下，否则纯色与光晕拼出色差缝），
       此高度转成 css px 经 __dySetInsetTop 推给页面，顶栏自行留白。 */
    private int pendingTopPx = 0;
    private int lastInsetTopCss = -1;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        root = new FrameLayout(this);
        wv = new WebView(this);
        root.addView(wv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        /* v37 收紧：单机应用，禁掉 file:// 与 content:// 访问（Play 审计项） */
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setDefaultTextEncodingName("utf-8");
        /* v37：移除 setUseWideViewPort / setLoadWithOverviewMode。
           页面自带 <meta name="viewport" content="width=device-width, initial-scale=1">，
           宽视口+总览模式会在内容横向溢出时把布局视口扩到内容宽并整体缩小，
           fixed 弹层因此在更大的视口里居中 → 真机上整体偏右下（真机截图实测）。 */
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        if (Build.VERSION.SDK_INT >= 26) {
            try { s.setSafeBrowsingEnabled(false); } catch (Throwable ignored) { }
        }

        wv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        wv.setHorizontalScrollBarEnabled(false);
        wv.setVerticalScrollBarEnabled(false);
        wv.setHapticFeedbackEnabled(false);
        wv.setBackgroundColor(0xFF0A0A0C);

        wv.addJavascriptInterface(new DyBridge(), "DyBridge");

        /* v37：targetSdk 36 起 edge-to-edge 强制，系统栏区域会被内容顶穿。
           API 30+ 自己接管 insets：给 WebView 补 systemBars/cutout/navBar/IME
           四路最大边距，键盘弹出（adjustResize 语义）时视口跟手收缩；
           补边区域露出的窗底色随页面深浅色切换。API 21-29 维持系统默认
           fitsSystemWindows 行为，无需处理。 */
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    Insets i = insets.getInsets(
                            WindowInsets.Type.systemBars()
                            | WindowInsets.Type.displayCutout()
                            | WindowInsets.Type.navigationBars()
                            | WindowInsets.Type.ime());
                    /* v39：顶部不再垫原生色——WebView 直接延伸到状态栏底下，
                       页面背景与顶部光晕自然铺满，状态栏区域与页面零色差；
                       顶部高度改为桥接给页面自行留白。左右/底部照旧补边。 */
                    v.setPadding(i.left, 0, i.right, i.bottom);
                    pendingTopPx = i.top;
                    pushInsetTop(i.top);
                    return WindowInsets.CONSUMED;
                }
            });
        }
        /* v38：初值先按系统猜（减少首帧闪色），页面 applyTheme 会立刻桥接纠正 */
        pageLight = isSystemLight(getResources().getConfiguration());
        applyPageTheme();

        wv.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equalsIgnoreCase(u.getHost()) && SCHEME.equalsIgnoreCase(u.getScheme())) {
                    String path = u.getPath();
                    if (path == null || path.equals("/") || path.equals("/index.html")) {
                        String html = readAssetHtml();
                        if (html != null) {
                            // 插在 </head> 之前：charset 已声明、页面自身脚本尚未执行
                            int i = html.indexOf("</head>");
                            if (i >= 0) {
                                String theme = THEME_JS.replace("__DY_SYS_LIGHT__",
                                        systemLight() ? "true" : "false");
                                String lang = LANG_JS.replace("__DY_SYS_LANG__", systemLangTag());
                                /* v42：语言标签必须早于页面内的 i18n 引擎（引擎在 </head> 前），
                                   因此单独插到 <head> 开标签之后；插入后 </head> 下标后移。 */
                                int h = html.indexOf("<head");
                                if (h >= 0) {
                                    int he = html.indexOf('>', h);
                                    if (he > h) {
                                        html = html.substring(0, he + 1) + lang + html.substring(he + 1);
                                        i += lang.length();
                                    }
                                }
                                html = html.substring(0, i) + NOTIFY_JS + theme + html.substring(i);
                            }
                            return new WebResourceResponse("text/html", "utf-8",
                                new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
                        }
                    }
                }
                return empty();
            }

            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return !isLocal(req.getUrl());
            }

            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return !isLocal(Uri.parse(url));
            }

            @Override public void onPageFinished(WebView v, String url) {
                pageLoaded = true;
                v.evaluateJavascript(BACK_JS, null);
                /* v39：页面（重新）加载后 --sat 归零，必须重推一次顶部安全区；
                   去重标记清零以强制发送（值可能没变）。 */
                lastInsetTopCss = -1;
                pushInsetTop(pendingTopPx);
            }
        });

        wv.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        final String[] res = request.getResources();
                        boolean needNotif = false;
                        for (String r : res) {
                            if (RES_NOTIF.equals(r)) { needNotif = true; break; }
                        }
                        if (needNotif && Build.VERSION.SDK_INT >= 33
                                && checkSelfPermission(PERM_NOTIF) != PackageManager.PERMISSION_GRANTED) {
                            pendingNotif = request;
                            requestPermissions(new String[]{PERM_NOTIF}, REQ_NOTIF);
                            return;
                        }
                        try { request.grant(res); } catch (Throwable t) { denyQuietly(request); }
                    }
                });
            }
        });

        wv.loadUrl(BASE + "index.html");
    }

    /** insets 补边区域露出的窗底色随页面深浅切换（深 #0d0f12 / 浅 #f3efe6）。 */
    private void applyRootBg(boolean light) {
        if (root == null) return;
        root.setBackground(new ColorDrawable(light ? BG_LIGHT : BG_DARK));
    }

    /** v39：顶部安全区高度（原生 px -> css px）推给页面，顶栏自行留白。
     *  WebView 拿不到 env(safe-area-inset-top)，只能由这里桥接；
     *  值不变时去重跳过，页面重载后由 onPageFinished 强制重推。 */
    private void pushInsetTop(int topPx) {
        if (wv == null) return;
        float d = getResources().getDisplayMetrics().density;
        if (d <= 0f) d = 1f;
        int css = Math.round(topPx / d);
        if (css == lastInsetTopCss) return;
        lastInsetTopCss = css;
        wv.evaluateJavascript(
                "window.__dySetInsetTop&&__dySetInsetTop(" + css + ")", null);
    }

    /**
     * v38：整套「顶部/底部系统栏外观」跟页面实际主题走——
     *  1) insets 补边区域底色（edge-to-edge 下状态栏/导航条露出的就是它）；
     *  2) 状态栏图标明暗（浅色页面要深色图标，反之亦然）；
     *  3) API <35 的传统状态栏/导航栏底色（35+ 强制透明，由 1) 接管）。
     * 由 DyBridge.theme() 在页面 applyTheme 时驱动（初始/手动切换/系统切换三条路径都会走）。
     */
    private void applyPageTheme() {
        applyRootBg(pageLight);
        Window w = getWindow();
        if (w == null) return;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int cur = c.getSystemBarsAppearance();
                int want = pageLight
                        ? (cur | WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS)
                        : (cur & ~WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
                c.setSystemBarsAppearance(want,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            View decor = w.getDecorView();
            int f = decor.getSystemUiVisibility();
            if (pageLight) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else f &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            decor.setSystemUiVisibility(f);
        }
        if (Build.VERSION.SDK_INT < 35) {
            w.setStatusBarColor(pageLight ? BG_LIGHT : BG_DARK);
            w.setNavigationBarColor(pageLight ? BG_LIGHT : BG_DARK);
        }
    }

    /* ---------- 系统深/浅色跟随 ---------- */

    /** UI_MODE_NIGHT_YES 视为深色，其余（NO / UNDEFINED）视为浅色。 */
    private static boolean isSystemLight(Configuration c) {
        if (c == null) return true;
        int night = c.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return night != Configuration.UI_MODE_NIGHT_YES;
    }

    private boolean systemLight() {
        return isSystemLight(getResources().getConfiguration());
    }

    /* ---------- v42：系统语言跟随 ---------- */

    /** 取系统首选 locale 的 BCP47 风格 tag（只保留 language[-country]）。
     *  不依赖 Locale.toLanguageTag()，API 21 起即可用；字符白名单防止破坏 JS 字符串。
     *  i18n 引擎只按 /^zh/i 判断，因此 zh / zh-CN / zh-TW 都会走中文，其余走 English。 */
    private String systemLangTag() {
        Locale l = null;
        if (Build.VERSION.SDK_INT >= 24) {
            l = getResources().getConfiguration().getLocales().get(0);
        } else {
            l = getResources().getConfiguration().locale;
        }
        if (l == null) l = Locale.getDefault();
        if (l == null) return "zh-CN";
        String lang = l.getLanguage();
        String country = l.getCountry();
        String tag = (country == null || country.isEmpty()) ? lang : lang + "-" + country;
        return tag.replaceAll("[^A-Za-z0-9-]", "");
    }

    /** 前台切换系统深浅时：configChanges 含 uiMode，Activity 不重建，由这里主动通知页面。 */
    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (wv == null || !pageLoaded) return;
        pushScheme(isSystemLight(newConfig));
    }

    /** 从后台返回时补一次（在后台切换深浅不会走 onConfigurationChanged）。 */
    @Override protected void onResume() {
        super.onResume();
        if (wv != null && pageLoaded) pushScheme(systemLight());
    }

    private void pushScheme(boolean light) {
        applyRootBg(light);
        wv.evaluateJavascript(
            "window.__dyOnSchemeChange&&window.__dyOnSchemeChange(" + light + ")", null);
    }

    /* ---------- 原生通知桥 ---------- */

    private final class DyBridge {
        /** v38：页面把「实际主题」推给壳层（light/dark），驱动状态栏外观同步。 */
        @JavascriptInterface
        public void theme(final String t) {
            final boolean light = !"dark".equals(String.valueOf(t));
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (pageLight == light) return;
                    pageLight = light;
                    applyPageTheme();
                }
            });
        }

        @JavascriptInterface
        public String state() {
            if (Build.VERSION.SDK_INT < 33) return "granted";
            return checkSelfPermission(PERM_NOTIF) == PackageManager.PERMISSION_GRANTED
                    ? "granted" : "default";
        }

        @JavascriptInterface
        public void request() {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (Build.VERSION.SDK_INT < 33
                            || checkSelfPermission(PERM_NOTIF) == PackageManager.PERMISSION_GRANTED) {
                        deliverPerm("granted");
                        return;
                    }
                    requestPermissions(new String[]{PERM_NOTIF}, REQ_NOTIF);
                }
            });
        }

        @JavascriptInterface
        public void post(final String title, final String body) {
            runOnUiThread(new Runnable() {
                @Override public void run() { postNotification(title, body); }
            });
        }
    }

    private void deliverPerm(final String p) {
        if (wv == null) return;
        wv.evaluateJavascript("window.__dyPermCb&&window.__dyPermCb('" + p + "')", null);
    }

    private void postNotification(String title, String body) {
        if (title == null || title.length() == 0) return;
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(PERM_NOTIF) != PackageManager.PERMISSION_GRANTED) return;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(
                        CH_ID, "到期提醒", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("订阅到期当天的提醒");
                nm.createNotificationChannel(ch);
            }
            Intent it = new Intent(this, MainActivity.class);
            it.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(this, 0, it, flags);

            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, CH_ID)
                    : new Notification.Builder(this);
            b.setSmallIcon(R.drawable.ic_notif)
                    .setContentTitle(title)
                    .setContentText(body == null ? "" : body)
                    .setStyle(new Notification.BigTextStyle().bigText(body == null ? "" : body))
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .setDefaults(Notification.DEFAULT_ALL);
            nm.notify(NOTIF_ID, b.build());
        } catch (Throwable t) {
            Log.e(TAG, "发送通知失败", t);
        }
    }

    private String readAssetHtml() {
        InputStream in = null;
        try {
            in = getAssets().open("index.html");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Log.e(TAG, "读取 assets/index.html 失败", e);
            return null;
        } finally {
            if (in != null) { try { in.close(); } catch (IOException ignored) { } }
        }
    }

    private static boolean isLocal(Uri u) {
        return u != null && HOST.equalsIgnoreCase(u.getHost())
                && SCHEME.equalsIgnoreCase(u.getScheme());
    }

    private static WebResourceResponse empty() {
        return new WebResourceResponse("text/plain", "utf-8",
                new ByteArrayInputStream(new byte[0]));
    }

    private static void denyQuietly(PermissionRequest r) {
        try { r.deny(); } catch (Throwable ignored) { }
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] grants) {
        super.onRequestPermissionsResult(code, perms, grants);
        if (code != REQ_NOTIF) return;
        boolean ok = grants != null && grants.length > 0
                && grants[0] == PackageManager.PERMISSION_GRANTED;
        deliverPerm(ok ? "granted" : "denied");
        if (pendingNotif != null) {
            PermissionRequest r = pendingNotif;
            pendingNotif = null;
            try { if (ok) r.grant(r.getResources()); else r.deny(); }
            catch (Throwable t) { denyQuietly(r); }
        }
    }

    @Override public void onBackPressed() {
        if (backBusy || wv == null) { return; }
        backBusy = true;
        wv.evaluateJavascript("(window.__dyBack&&window.__dyBack())||'0'",
            new ValueCallback<String>() {
                @Override public void onReceiveValue(String value) {
                    backBusy = false;
                    if (value == null || value.indexOf('1') < 0) { finish(); }
                }
            });
    }

    @Override protected void onDestroy() {
        if (wv != null) { wv.destroy(); wv = null; }
        super.onDestroy();
    }
}
