package com.bahnabwi.alqurankarim;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.util.Log;
import androidx.core.app.NotificationCompat;

/**
 * مستقبل تذكير الصلاة على النبي ﷺ - المصحف الكوني
 * صلى الله عليه وسلم - تم التعديل جراحياً لضمان العمل مع كافة خيارات الوقت وبأعلى دقة.
 * ملاحظة: فحص تنبيه التذكير بالصلاة على النبي ﷺ والتأكد أن جميع خيارات الوقت والثلاث خيارات للأصوات تعمل بكفاءة.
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
        
        // تعليق جراحي: حجز WakeLock لضمان استيقاظ المعالج وتشغيل صوت التذكير بالكامل حتى لو كان الهاتف مغلقاً
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wl = null;
        if (pm != null) {
            wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "AlQuranKarim:SalatWakeLock");
            wl.acquire(15000L); // حجز لمدة 15 ثانية كحد أقصى لحين انتهاء الصوت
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
                    playReminderSound(context, wl);
                    
                    // تعليق جراحي: إعادة الجدولة التلقائية الدورية للتذكير بالصلاة على النبي
                    if (ACTION_SALAT_REMINDER.equals(action)) {
                        scheduleReminder(context, interval);
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in onReceive", e);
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
            channel.setSound(null, null); // تعليق جراحي: تعطيل صوت القناة التلقائي لتشغيل التنبيه الصوتي المخصص بدقة
            channel.enableVibration(true);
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

    private void playReminderSound(Context context, PowerManager.WakeLock wl) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String soundId = prefs.getString("salat_nabi_sound", "salli_ala_mohammad");
            
            // تعليق جراحي: مطابقة معرف الصوت المختار مع الموارد الصوتية الخام في raw
            if (soundId.contains("salat_maher")) soundId = "salat_maher";
            else if (soundId.contains("in_allah_yasser")) soundId = "in_allah_yasser";
            else soundId = "salli_ala_mohammad";

            int resId = context.getResources().getIdentifier(soundId, "raw", context.getPackageName());
            if (resId == 0) resId = R.raw.salli_ala_mohammad;

            MediaPlayer mp = MediaPlayer.create(context, resId);
            if (mp != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    mp.setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build());
                }
                // تعليق جراحي: إبقاء WakeLock مستمراً وتحريره فور الانتهاء من تشغيل الصوت لضمان استماع الصوت كاملاً عند إغلاق الشاشة
                mp.setOnCompletionListener(player -> {
                    player.release();
                    if (wl != null && wl.isHeld()) {
                        try { wl.release(); } catch (Exception ignored) {}
                    }
                });
                mp.start();
            } else if (wl != null && wl.isHeld()) {
                try { wl.release(); } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            Log.e(TAG, "Error playing sound", e);
            if (wl != null && wl.isHeld()) {
                try { wl.release(); } catch (Exception ignored) {}
            }
        }
    }

    public static void scheduleReminder(Context context, int intervalMinutes) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        Intent intent = new Intent(context, SalatReminderReceiver.class);
        intent.setAction(ACTION_SALAT_REMINDER);
        intent.setPackage(context.getPackageName());
        
        PendingIntent pi = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        long triggerTime = System.currentTimeMillis() + ((long) Math.max(1, intervalMinutes) * 60 * 1000L);

        // تعليق جراحي: جدولة تنبيه الصلاة على النبي حقيقية ومحمية من استثناءات الأذونات في إصدارات أندرويد الحديثة
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    Intent infoIntent = new Intent(context, MainActivity.class);
                    PendingIntent infoPi = PendingIntent.getActivity(context, 2003, infoIntent, PendingIntent.FLAG_IMMUTABLE);
                    am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerTime, infoPi), pi);
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pi);
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerTime, pi);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error scheduling reminder fallback", e);
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pi);
            } catch (Exception ignored) {}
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
