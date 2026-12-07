package com.bahnabwi.alqurankarim;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;
import android.util.Log;
import androidx.core.app.NotificationCompat;

/**
 * مستقبل تنبيهات الأذان والأذكار المطور - المصحف الكوني
 * تم التعديل جراحياً: تم إزالة ACQUIRE_CAUSES_WAKEUP من الـ WakeLock الجزئي لتجنب أخطاء النظام،
 * حيث أن نشاط AzanActivity هو المسؤول عن إيقاظ الشاشة برمجياً.
 */
public class PrayerAlarmReceiver extends BroadcastReceiver {
    public static final String CHANNEL_ID = "PrayerNotifications_v7";
    public static final String ACTION_PRAYER_ALARM = "com.bahnabwi.alqurankarim.ACTION_PRAYER_ALARM";
    private static final String TAG = "PrayerAlarmReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        Log.d(TAG, "تم استقبال حدث: " + (action != null ? action : "بدون عنوان"));
        
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        if (pm != null) {
            // جراحة: استخدام PARTIAL_WAKE_LOCK فقط لضمان عمل المعالج، الشاشة يتم التعامل معها في النشاط
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AlQuranKarim:AlarmWakeLock");
            wakeLock.acquire(30000L); 
        }

        try {
            if (Intent.ACTION_BOOT_COMPLETED.equals(action) || 
                Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action) ||
                Intent.ACTION_TIMEZONE_CHANGED.equals(action) || 
                Intent.ACTION_TIME_CHANGED.equals(action)) {
                
                PrayerScheduler.scheduleNextPrayer(context);
                return;
            }

            if (!ACTION_PRAYER_ALARM.equals(action)) return;

            if (intent.getBooleanExtra("isAzkar", false)) {
                String type = intent.getStringExtra("azkarType");
                showAzkarNotification(context, type);
                PrayerScheduler.scheduleNextPrayer(context);
                return;
            }

            SharedPreferences prefs = context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE);
            if (!prefs.getBoolean("azan_notify", true)) return;

            String prayerName = intent.getStringExtra("prayerName");
            boolean isReminder = intent.getBooleanExtra("isReminder", false);
            if (prayerName == null) prayerName = "الصلاة";

            if (isReminder) {
                showNotification(context, "اقتربت الصلاة", "باقي ٥ دقائق على أذان " + prayerName, true);
            } else {
                Intent serviceIntent = new Intent(context, AzanService.class);
                serviceIntent.setPackage(context.getPackageName()); // جراحة: تحديد الحزمة لضمان بدء الخدمة الصحيحة
                serviceIntent.putExtra("prayerName", prayerName);
                serviceIntent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
                
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent);
                } else {
                    context.startService(serviceIntent);
                }
                
                showNotification(context, "موعد أذان " + prayerName, "حان وقت الصلاة، الله أكبر.", false);
            }
            
            PrayerScheduler.scheduleNextPrayer(context);

        } catch (Exception e) {
            Log.e(TAG, "خطأ في معالجة التنبيه: " + e.getMessage());
            try { PrayerScheduler.scheduleNextPrayer(context); } catch (Exception ignored) {}
        } finally {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        }
    }

    private void showAzkarNotification(Context context, String type) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        createNotificationChannel(nm);
        String title = type.equals("sabah") ? "أذكار الصباح" : "أذكار المساء";
        String msg = type.equals("sabah") ? "أصبحنا وأصبح الملك لله.. حان وقت أذكار الصباح" : "أمسينا وأمسى الملك لله.. حان وقت أذكار المساء";
        Intent ni = new Intent(context, AzkarActivity.class);
        ni.putExtra("type", type);
        PendingIntent pi = PendingIntent.getActivity(context, type.equals("sabah") ? 1003 : 1004, ni, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_azkar).setContentTitle(title).setContentText(msg)
                .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(pi);
        nm.notify(type.equals("sabah") ? 1003 : 1004, builder.build());
    }

    private void showNotification(Context context, String title, String message, boolean isReminder) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        createNotificationChannel(nm);
        Intent ni = new Intent(context, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(context, isReminder ? 1002 : 1001, ni, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_clock).setContentTitle(title).setContentText(message)
                .setPriority(NotificationCompat.PRIORITY_MAX).setAutoCancel(true).setContentIntent(pi);
        nm.notify(isReminder ? 1002 : 1001, builder.build());
    }

    private void createNotificationChannel(NotificationManager nm) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = nm.getNotificationChannel(CHANNEL_ID);
            if (channel == null) {
                channel = new NotificationChannel(CHANNEL_ID, "تنبيهات الصلاة الحقيقية", NotificationManager.IMPORTANCE_HIGH);
                channel.setLockscreenVisibility(NotificationCompat.VISIBILITY_PUBLIC);
                nm.createNotificationChannel(channel);
            }
        }
    }
}
