package in.makeeezy.academy;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.webkit.*;

public class MainActivity extends Activity {
  static final String HOME = "https://apploginpm-web.github.io/makeeezy-portal/";
  // Coaching tablet wali APK me true: poori screen, notification bar band.
  static final boolean KIOSK = false;
  private WebView web;
  private ValueCallback<Uri[]> files;
  private Uri photo;
  private PermissionRequest micRequest;
  private WebChromeClient chrome;
  private android.view.View full;
  private WebChromeClient.CustomViewCallback fullDone;

  @Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    web = new WebView(this);
    setContentView(web);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setMediaPlaybackRequiresUserGesture(false);
    s.setAllowFileAccess(false);

    if (Build.VERSION.SDK_INT >= 29) web.addJavascriptInterface(new Saver(), "MkApp");

    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
        if (url.startsWith(HOME)) return false;
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (ActivityNotFoundException ignored) { }
        return true;
      }
      @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
        if (r.isForMainFrame()) v.loadDataWithBaseURL(HOME, "<meta name=viewport content='width=device-width'><h3 style='text-align:center;margin-top:40vh'>Internet check karein<br><br><a href='" + HOME + "'>Dobara koshish karein</a></h3>", "text/html", "UTF-8", null);
      }
    });

    web.setWebChromeClient(chrome = new WebChromeClient() {
      // YouTube ka full screen button: landscape me dikhao.
      @Override public void onShowCustomView(android.view.View view, CustomViewCallback done) {
        if (full != null) { done.onCustomViewHidden(); return; }
        full = view;
        fullDone = done;
        ((android.view.ViewGroup) getWindow().getDecorView()).addView(view, new android.view.ViewGroup.LayoutParams(-1, -1));
        view.setSystemUiVisibility(4 | 2 | 4096);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
      }
      @Override public void onHideCustomView() {
        if (full == null) return;
        ((android.view.ViewGroup) getWindow().getDecorView()).removeView(full);
        full = null;
        fullDone.onCustomViewHidden();
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
      }
      @Override public void onPermissionRequest(PermissionRequest r) {
        boolean ours = HOME.startsWith(r.getOrigin().toString());
        boolean audio = false;
        for (String x : r.getResources()) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(x)) audio = true;
        if (!ours || !audio) { r.deny(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) grantMic(r);
        else { micRequest = r; requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2); }
      }
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
        if (files != null) files.onReceiveValue(null);
        files = cb;
        photo = null;
        try {
          Intent i = params.createIntent();
          if (params.isCaptureEnabled() && Build.VERSION.SDK_INT >= 29) {
            photo = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, new ContentValues());
            i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, photo)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
          }
          startActivityForResult(i, 1);
        } catch (Exception e) { files = null; return false; }
        return true;
      }
    });

    try { NoticeJob.channel(this); } catch (Exception e) { android.util.Log.w("notice", e); }
    NoticeJob.schedule(this);
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 3);
    if (KIOSK) s.setUserAgentString(s.getUserAgentString() + " MkKiosk");
    web.loadUrl(HOME);
  }

  @Override public void onWindowFocusChanged(boolean focused) {
    super.onWindowFocusChanged(focused);
    if (!KIOSK || !focused) return;
    getWindow().getDecorView().setSystemUiVisibility(0x1000 | 0x400 | 0x200 | 0x100 | 0x4 | 0x2);
    // Tablet par screen pinning: isi se upar se notification bar nahi khinchta.
    if (getResources().getConfiguration().smallestScreenWidthDp >= 600) {
      try { startLockTask(); } catch (Exception e) { android.util.Log.w("pin", e); }
    }
  }

  // Receipt aur backup ko Downloads folder me save karta hai (sirf PNG/CSV).
  public class Saver {
    @JavascriptInterface public boolean save(String base64, String name, String mime) {
      if (base64 == null || base64.length() > 8000000 || !("image/png".equals(mime) || "text/csv".equals(mime))) return false;
      try {
        ContentValues v = new ContentValues();
        v.put("_display_name", name.replaceAll("[^A-Za-z0-9._-]", "_"));
        v.put("mime_type", mime);
        Uri u = getContentResolver().insert(Uri.parse("content://media/external/downloads"), v);
        try (java.io.OutputStream o = getContentResolver().openOutputStream(u)) { o.write(android.util.Base64.decode(base64, 0)); }
        return true;
      } catch (Exception e) { android.util.Log.w("save", e); return false; }
    }
  }

  private void grantMic(PermissionRequest r) { r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE}); }

  // Login student ka code yaad rakhte hain, taaki app band hone par uski fee jaanch sakein.
  @Override protected void onPause() {
    web.evaluateJavascript("(()=>{try{const s=JSON.parse(localStorage.getItem('mk_all_session'));return s&&s.role==='parent'?String(s.code):''}catch(e){return ''}})()",
        new ValueCallback<String>() { public void onReceiveValue(String v) {
          if (v == null || "null".equals(v)) return;
          getSharedPreferences("n", MODE_PRIVATE).edit().putString("code", v.replace("\"", "")).apply();
        }});
    super.onPause();
  }

  @Override protected void onResume() {
    super.onResume();
    new Thread(new Runnable() { public void run() {
      try { NoticeJob.check(getApplicationContext()); } catch (Exception e) { android.util.Log.w("notice", e); }
    }}).start();
  }

  @Override public void onRequestPermissionsResult(int code, String[] p, int[] result) {
    if (code != 2 || micRequest == null) return;
    if (result.length > 0 && result[0] == PackageManager.PERMISSION_GRANTED) grantMic(micRequest); else micRequest.deny();
    micRequest = null;
  }

  @Override protected void onActivityResult(int code, int result, Intent data) {
    if (code != 1 || files == null) return;
    Uri[] picked = null;
    if (result == RESULT_OK) picked = photo != null ? new Uri[]{photo} : WebChromeClient.FileChooserParams.parseResult(result, data);
    else if (photo != null) getContentResolver().delete(photo, null, null);
    files.onReceiveValue(picked);
    files = null;
  }

  // Back button: pehle popup band, phir app.
  @Override public void onBackPressed() {
    if (full != null) { chrome.onHideCustomView(); return; }
    web.evaluateJavascript("(()=>{const v=document.querySelector('.mx.vfull .vexit');if(v){v.click();return true}const x=[...document.querySelectorAll('.mx .x')].pop();if(x){x.click();return true}return !!document.querySelector('.mx')})()",
        new ValueCallback<String>() { public void onReceiveValue(String v) {
          if (!"true".equals(v)) { if (web.canGoBack()) web.goBack(); else finish(); }
        }});
  }
}
