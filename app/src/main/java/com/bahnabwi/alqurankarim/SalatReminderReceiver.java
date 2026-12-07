package com.bahnabwi.alqurankarim;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.PowerManager;
import android.util.Log;
import androidx.core.app.NotificationCompat;

/**
 * مستقبل تذكير الصلاة على النبي ﷺ - المصحف الكوني
 * تم التعديل جراحياً لضمان العمل في وضع الخمول (Doze Mode) وعند إغلاق التطبيق
 */
public class SalatReminderReceiver extends BroadcastReceiver {
    public static final String CHANNEL_ID = "SalatNabiReminder";
    public static final String ACTION_SALAT_REMINDER = "com.bahnabwi.alqurankarim.ACTION_SALAT_REMINDER";
    public static final String ACTION_FORCE_TEST = "com.bahnabwi.alqurankarim.FORCE_TEST_SALAT";
    private static final String TAG = "SalatReminderReceiver";
    private static final String PREFS_NAME = "quran_prefs";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        
        // جراحة: استخدام WakeLock قصير لضمان سماع الصوت حتى لو كان الهاتف مغلقاً
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wl = null;
        if (pm != null) {
            wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "AlQuranKarim:SalatWakeLock");
            wl.acquire(10000L);
        }

        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            boolean enabled = safeGetBoolean(prefs, "salat_nabi_notify", false);
            int interval = safeGetInt(prefs, "salat_nabi_interval", 15);

            if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
                if (enabled) scheduleReminder(context, interval);
                return;
            }

            if (ACTION_SALAT_REMINDER.equals(action) || ACTION_FORCE_TEST.equals(action)) {
                if (enabled || ACTION_FORCE_TEST.equals(action)) {
                    showNotification(context);
                    playReminderSound(context);
                    
                    // جراحة: إعادة الجدولة التلقائية دائماً لضمان استمرارية التنبيه
                    if (ACTION_SALAT_REMINDER.equals(action)) {
                        scheduleReminder(context, interval);
                    }
                }
            }
        } finally {
            if (wl != null && wl.isHeld()) wl.release();
        }
    }

    private boolean safeGetBoolean(SharedPreferences prefs, String key, boolean defValue) {
        try { return prefs.getBoolean(key, defValue); }
        catch (Exception e) { return Boolean.parseBoolean(prefs.getString(key, String.valueOf(defValue))); }
    }

    private int safeGetInt(SharedPreferences prefs, String key, int defValue) {
        try { return prefs.getInt(key, defValue); }
        catch (Exception e) {
            try { return Integer.parseInt(prefs.getString(key, String.valueOf(defValue))); }
            catch (Exception ignored) { return defValue; }
        }
    }

    private void showNotification(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "تذكير بالصلاة على النبي", NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(channel);
        }

        Intent ni = new Intent(context, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(context, 2002, ni, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("تذكير بالصلاة على النبي ﷺ")
                .setContentText("اللهم صل وسلم على نبينا محمد")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi);

        nm.notify(2002, builder.build());
    }

    private void playReminderSound(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String soundId = prefs.getString("salat_nabi_sound", "salli_ala_mohammad");
            
            // جراحة: تحسين اختيار ملف الصوت لضمان التشغيل حتى لو تغيرت مسميات الإعدادات
            if (soundId.contains("salat_maher")) soundId = "salat_maher";
            else if (soundId.contains("in_allah_yasser")) soundId = "in_allah_yasser";
            else soundId = "salli_ala_mohammad";

            int resId = context.getResources().getIdentifier(soundId, "raw", context.getPackageName());
            if (resId == 0) resId = R.raw.salli_ala_mohammad;

            MediaPlayer mp = MediaPlayer.create(context, resId);
            if (mp != null) {
                mp.setOnCompletionListener(MediaPlayer::release);
                mp.start();
            }
        } catch (Exception e) { Log.e(TAG, "Error playing sound", e); }
    }

    public static void scheduleReminder(Context context, int intervalMinutes) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        Intent intent = new Intent(context, SalatReminderReceiver.class);
        intent.setAction(ACTION_SALAT_REMINDER);
        intent.setPackage(context.getPackageName()); // جراحة: تحديد الحزمة لضمان الدقة
        
        PendingIntent pi = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        long triggerTime = System.currentTimeMillis() + ((long) Math.max(1, intervalMinutes) * 60 * 1000L);

        // جراحة: استخدام setAlarmClock للتذكير الدوري أيضاً لضمان استيقاظ النظام بالكامل
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            Intent infoIntent = new Intent(context, MainActivity.class);
            PendingIntent infoPi = PendingIntent.getActivity(context, 2003, infoIntent, PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerTime, infoPi), pi);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pi);
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, triggerTime, pi);
        }
    }

    public static void cancelReminder(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(context, SalatReminderReceiver.class);
        intent.setAction(ACTION_SALAT_REMINDER);
        intent.setPackage(context.getPackageName());
        PendingIntent pi = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (am != null && pi != null) {
            am.cancel(pi);
            pi.cancel();
        }
    }
}
