package in.makeeezy.academy;

import android.app.*;
import android.app.job.*;
import android.content.*;
import org.json.*;
import java.io.*;
import java.net.*;

/** Har 15 minute me naye notice dekhta hai aur phone par notification dikhata hai. */
public class NoticeJob extends JobService {
  static final String URL_ = "https://firestore.googleapis.com/v1/projects/makeeezy-fee/databases/(default)/documents/makeeezy/sharedState?mask.fieldPaths=fees&mask.fieldPaths=notices&mask.fieldPaths=addon_site.live&key=AIzaSyAEeN4-zaRX96TduVGYz2-R9Zq5Z2fEVV8";
  static final String CHANNEL = "notices";

  // NotificationChannel (Android 8+) reflection se, taaki purane SDK jar se bhi build ho.
  static void channel(Context c) throws Exception {
    Class<?> k = Class.forName("android.app.NotificationChannel");
    Object ch = k.getConstructor(String.class, CharSequence.class, int.class).newInstance(CHANNEL, "Academy Notices", 4);
    k.getMethod("enableVibration", boolean.class).invoke(ch, true);
    k.getMethod("setLockscreenVisibility", int.class).invoke(ch, Notification.VISIBILITY_PUBLIC);
    NotificationManager.class.getMethod("createNotificationChannel", k).invoke(c.getSystemService(Context.NOTIFICATION_SERVICE), ch);
  }

  static void schedule(Context c) {
    JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
    if (already(js)) return;
    js.schedule(new JobInfo.Builder(1, new ComponentName(c, NoticeJob.class))
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15 * 60 * 1000L).setPersisted(true).build());
  }

  static boolean already(JobScheduler js) {
    for (JobInfo j : js.getAllPendingJobs()) if (j.getId() == 1) return true;
    return false;
  }

  // Har mahine 1-5 tarikh: din me ek baar fee reminder (9 baje ke baad).
  static void fee(Context c, JSONObject fields) throws Exception {
    String code = code(c.getSharedPreferences("n", MODE_PRIVATE).getString("code", ""));
    if (code.length() == 0 || !due(fields, code)) return;
    java.util.Calendar n = java.util.Calendar.getInstance();
    int day = n.get(java.util.Calendar.DAY_OF_MONTH);
    int hour = n.get(java.util.Calendar.HOUR_OF_DAY);
    if (day > 7 || hour < 9) return;
    String today = n.get(java.util.Calendar.YEAR) + "-" + n.get(java.util.Calendar.MONTH) + "-" + day + (hour < 17 ? "am" : "pm");
    SharedPreferences p = c.getSharedPreferences("n", MODE_PRIVATE);
    if (today.equals(p.getString("fee", ""))) return;
    String title = day <= 3 ? "फ़ीस देय सूचना" : "फ़ीस स्मरण";
    String body = day <= 3 ? "इस माह की फ़ीस देय है। कृपया 5 तारीख तक जमा करें। धन्यवाद।"
        : "कृपया 7 तारीख तक फ़ीस जमा करें, अन्यथा सेवाएँ रुक सकती हैं।";
    PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), 0x04000000);
    ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(8, builder(c)
        .setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(body)
        .setStyle(new Notification.BigTextStyle().bigText(body))
        .setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(open).setAutoCancel(true).build());
    p.edit().putString("fee", today).apply();
  }

  static String code(String s) { return s.trim().toUpperCase(java.util.Locale.US).replaceFirst("^(MM|MK)(?=\\d+$)", "CC"); }

  // Sirf us student ko reminder jiski is mahine ki fee baaki hai.
  static boolean due(JSONObject fields, String code) {
    JSONObject a = fields == null ? null : fields.optJSONObject("fees");
    a = a == null ? null : a.optJSONObject("arrayValue");
    JSONArray list = a == null ? null : a.optJSONArray("values");
    String month = new java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(new java.util.Date());
    for (int i = 0; list != null && i < list.length(); i++) {
      JSONObject m = list.optJSONObject(i).optJSONObject("mapValue");
      JSONObject f = m == null ? null : m.optJSONObject("fields");
      if (f == null || !code(text(f, "code")).equals(code)) continue;
      String paid = text(f, "paidMonth");
      return !("Paid".equals(text(f, "status")) && (paid.length() == 0 ? "2026-12" : paid).equals(month));
    }
    return false;
  }

  // Naya APK aaya ho to din me ek baar batata hai.
  static void update(Context c) throws Exception {
    SharedPreferences p = c.getSharedPreferences("n", MODE_PRIVATE);
    String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
    if (today.equals(p.getString("upd", ""))) return;
    HttpURLConnection h = (HttpURLConnection) new URL(MainActivity.HOME + "version.json?d=" + today).openConnection();
    h.setConnectTimeout(10000);
    h.setReadTimeout(10000);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (InputStream in = h.getInputStream()) {
      byte[] b = new byte[512];
      for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
    } finally { h.disconnect(); }
    p.edit().putString("upd", today).apply();
    if (new JSONObject(out.toString("UTF-8")).optInt("code") <= c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode) return;
    PendingIntent open = PendingIntent.getActivity(c, 2, new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(MainActivity.HOME + "apk/MakeeezyAcademy.apk")), 0x04000000);
    ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(9, builder(c)
        .setSmallIcon(R.drawable.ic_stat).setContentTitle("App update available").setContentText("Tap to download the new version.")
        .setContentIntent(open).setAutoCancel(true).build());
  }

  static synchronized void check(Context c) throws Exception {
    try { update(c); } catch (Exception e) { android.util.Log.w("update", e); }
    HttpURLConnection h = (HttpURLConnection) new URL(URL_).openConnection();
    h.setConnectTimeout(15000);
    h.setReadTimeout(15000);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (InputStream in = h.getInputStream()) {
      byte[] b = new byte[4096];
      for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
    } finally { h.disconnect(); }
    JSONObject fields = new JSONObject(out.toString("UTF-8")).optJSONObject("fields");
    fee(c, fields);
    live(c, fields);
    JSONObject notices = fields == null ? null : fields.optJSONObject("notices");
    JSONObject array = notices == null ? null : notices.optJSONObject("arrayValue");
    JSONArray list = array == null ? null : array.optJSONArray("values");

    SharedPreferences p = c.getSharedPreferences("n", MODE_PRIVATE);
    long last = p.getLong("last", -1), newest = Math.max(last, 0);
    NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    for (int i = list == null ? -1 : list.length() - 1; i >= 0; i--) {
      JSONObject f = list.getJSONObject(i).getJSONObject("mapValue").getJSONObject("fields");
      long at;
      try { at = Long.parseLong(text(f, "id").substring(1)); } catch (RuntimeException e) { continue; }
      newest = Math.max(newest, at);
      // Pehli baar purane notice nahi bajane hain.
      if (last < 0 || at <= last) continue;
      PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), 0x04000000);
      String body = text(f, "message");
      nm.notify((int) (at / 1000), builder(c)
          .setSmallIcon(R.drawable.ic_stat)
          .setLargeIcon(android.graphics.BitmapFactory.decodeResource(c.getResources(), R.mipmap.ic_fg))
          .setContentTitle(text(f, "title")).setContentText(body)
          .setStyle(new Notification.BigTextStyle().bigText(body))
          .setVisibility(Notification.VISIBILITY_PUBLIC)
          .setContentIntent(open).setAutoCancel(true).build());
    }
    p.edit().putLong("last", newest).apply();
  }

  // Class live: silent, ongoing notification.
  static void live(Context c, JSONObject fields) throws Exception {
    NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    JSONObject s = fields == null ? null : fields.optJSONObject("addon_site");
    s = s == null ? null : s.optJSONObject("mapValue");
    s = s == null ? null : s.optJSONObject("fields");
    s = s == null ? null : s.optJSONObject("live");
    if (s == null || !s.optBoolean("booleanValue")) { nm.cancel(7); return; }
    Class<?> k = Class.forName("android.app.NotificationChannel");
    Object ch = k.getConstructor(String.class, CharSequence.class, int.class).newInstance("live", "Class Live", 2);
    NotificationManager.class.getMethod("createNotificationChannel", k).invoke(nm, ch);
    Notification.Builder b = Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(c, "live");
    nm.notify(7, b.setSmallIcon(R.drawable.ic_stat).setContentTitle("Class chal rahi hai").setOngoing(true).setOnlyAlertOnce(true)
        .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), 0x04000000)).build());
  }

  static Notification.Builder builder(Context c) throws Exception {
    return Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(c, CHANNEL);
  }

  static String text(JSONObject f, String k) {
    JSONObject v = f.optJSONObject(k);
    return v == null ? "" : v.optString("stringValue");
  }

  @Override public boolean onStartJob(final JobParameters params) {
    new Thread(new Runnable() { public void run() {
      try { channel(NoticeJob.this); check(NoticeJob.this); } catch (Exception e) { android.util.Log.w("notice", e); }
      jobFinished(params, false);
    }}).start();
    return true;
  }
  @Override public boolean onStopJob(JobParameters params) { return false; }
}
