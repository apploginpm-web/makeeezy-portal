package in.makeeezy.academy;

import android.app.*;
import android.app.job.*;
import android.content.*;
import org.json.*;
import java.io.*;
import java.net.*;

/** Har 15 minute me naye notice dekhta hai aur phone par notification dikhata hai. */
public class NoticeJob extends JobService {
  static final String CHANNEL = "notices";

  // NotificationChannel (Android 8+) reflection se, taaki purane SDK jar se bhi build ho.
  static void channel(Context c) throws Exception {
    Class<?> k = Class.forName("android.app.NotificationChannel");
    Object ch = k.getConstructor(String.class, CharSequence.class, int.class).newInstance(CHANNEL, "Academy Notices", 4);
    k.getMethod("enableVibration", boolean.class).invoke(ch, true);
    k.getMethod("setLockscreenVisibility", int.class).invoke(ch, Notification.VISIBILITY_PRIVATE);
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

  // Naya APK aaya ho to din me ek baar batata hai.
  static void update(Context c) throws Exception {
    SharedPreferences p = c.getSharedPreferences("n", MODE_PRIVATE);
    String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
    if (today.equals(p.getString("upd", ""))) return;
    HttpURLConnection h = (HttpURLConnection) new URL(MainActivity.HOME + "version.json?d=" + today).openConnection();
    h.setInstanceFollowRedirects(false);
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
    // Personal reminders are rendered by the authenticated portal only.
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
