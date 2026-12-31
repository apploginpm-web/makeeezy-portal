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

  private WebMessagePort savePort;
  private static final String HOST = "apploginpm-web.github.io";
  private boolean origin(Uri u) {
    return u != null && "https".equalsIgnoreCase(u.getScheme()) && HOST.equalsIgnoreCase(u.getHost())
        && (u.getPort() == -1 || u.getPort() == 443) && u.getUserInfo() == null;
  }
  private boolean trusted(String url) {
    if (url == null) return false;
    Uri u = Uri.parse(url);
    return origin(u) && ("/makeeezy-portal/".equals(u.getEncodedPath()) ||
        "/makeeezy-portal/index.html".equals(u.getEncodedPath()));
  }
  private void closePort() {
    if (savePort != null) { try { savePort.close(); } catch (Exception ignored) {} savePort = null; }
  }
  private void initPort(WebView v) {
    closePort();
    if (Build.VERSION.SDK_INT < 29 || !trusted(v.getUrl())) return;
    WebMessagePort[] pair = v.createWebMessageChannel();
    final WebMessagePort port = pair[0];
    savePort = port;
    port.setWebMessageCallback(new WebMessagePort.WebMessageCallback(){
      public void onMessage(WebMessagePort p, WebMessage message) {
        if (p!=savePort || !trusted(web.getUrl()) || message.getData()==null || message.getData().length()>8100000) return;
        try {
          org.json.JSONObject x=new org.json.JSONObject(message.getData());
          final String data=x.getString("data"), name=x.getString("name"), type=x.getString("type");
          if (!(("image/png".equals(type) && name.endsWith(".png")) ||
              ("text/csv".equals(type) && name.endsWith(".csv"))) || name.length()>120) return;
          new android.app.AlertDialog.Builder(MainActivity.this)
              .setTitle("Save private file?").setMessage("Save "+name+" to Downloads on this device?")
              .setNegativeButton("Cancel",null).setPositiveButton("Save",new DialogInterface.OnClickListener(){public void onClick(DialogInterface dialog,int which){
                if(p==savePort && trusted(web.getUrl())){
                  boolean ok=new Saver().save(data,name,type);
                  android.widget.Toast.makeText(MainActivity.this,ok?"Saved to Downloads":"Could not save",android.widget.Toast.LENGTH_SHORT).show();
                }
              }}).show();
        } catch (Exception ignored) {}
      }
    });
    v.evaluateJavascript("(function(){const listen=e=>{if(e.data!=='mk-port'||e.ports.length!==1||e.source!==null)return;window.removeEventListener('message',listen);const p=e.ports[0];window.MkApp={save:(data,name,type)=>{p.postMessage(JSON.stringify({data,name,type}));return true},confirmSave:true}};window.addEventListener('message',listen)})();", new ValueCallback<String>(){public void onReceiveValue(String val){
      if (port==savePort && trusted(v.getUrl()))
        v.postWebMessage(new WebMessage("mk-port",new WebMessagePort[]{pair[1]}),Uri.parse("https://"+HOST));
    }});
  }
  @Override protected void onDestroy() {
    closePort();
    if (web!=null) {web.stopLoading();web.destroy();}
    super.onDestroy();
  }

  @Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    web = new WebView(this);
    setContentView(web);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setMediaPlaybackRequiresUserGesture(false);
    s.setAllowFileAccess(false);

    s.setAllowContentAccess(false);
    s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    s.setJavaScriptCanOpenWindowsAutomatically(false);
    s.setSafeBrowsingEnabled(true);
    s.setCacheMode(WebSettings.LOAD_NO_CACHE);
    WebView.setWebContentsDebuggingEnabled(false);
    getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);

    web.setWebViewClient(new WebViewClient() {
      @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap favicon){
        closePort();
        if (micRequest!=null){micRequest.deny();micRequest=null;}
      }
      @Override public void onPageFinished(WebView view,String url){
        if(trusted(url) && trusted(view.getUrl()))initPort(view);
      }
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        Uri u=r.getUrl();
        if (!r.isForMainFrame()) return !"https".equalsIgnoreCase(u.getScheme());
        if (trusted(u.toString())) return false;
        if (!r.hasGesture()) return true;
        String scheme=u.getScheme();
        if ("https".equalsIgnoreCase(scheme) || "tel".equalsIgnoreCase(scheme) || "mailto".equalsIgnoreCase(scheme)){
          try {startActivity(new Intent(Intent.ACTION_VIEW,u).addCategory(Intent.CATEGORY_BROWSABLE));}
          catch (ActivityNotFoundException ignored){}
        }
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
        boolean ours = origin(r.getOrigin()) && trusted(web.getUrl()) && micRequest == null;
        boolean audio = false;
        for (String x : r.getResources()) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(x)) audio = true;
        if (!ours || !audio) { r.deny(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) grantMic(r);
        else { micRequest = r; requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2); }
      }
      @Override public void onPermissionRequestCanceled(PermissionRequest r) {
        if(micRequest==r)micRequest=null;
      }
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
        if (!trusted(v.getUrl())) return false;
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
  private class Saver {
    private boolean save(String base64, String name, String mime) {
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

  private void grantMic(PermissionRequest r) { if(!trusted(web.getUrl()) || !origin(r.getOrigin())){r.deny();return;} r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE}); }

  @Override protected void onPause() {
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
    if (!trusted(web.getUrl())) picked=null;
    if (picked!=null) for (Uri u:picked) if(u==null || !"content".equalsIgnoreCase(u.getScheme())){picked=null;break;}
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
