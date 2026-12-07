package com.bahnabwi.alqurankarim;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;
import com.batoulapps.adhan.Prayer;
import com.batoulapps.adhan.PrayerTimes;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * مجدول مواقيت الصلاة المطور - المصحف الكوني
 * تم التحديث جراحياً لضمان الاستيقاظ من وضع الخمول وتقليل العمليات في الخلفية لضمان استقرار الأذان
 */
public class PrayerScheduler {
    private static final String TAG = "PrayerScheduler";
    private static final String PREFS_NAME = "quran_prefs";

    public static void scheduleNextPrayer(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        
        if (!safeGetBoolean(prefs, "azan_notify", true)) {
            Log.d(TAG, "تنبيه الأذان معطل من الإعدادات");
            cancelAllAlarms(context);
            return;
        }

        float lat = prefs.getFloat("last_lat", 30.0444f);
        float lng = prefs.getFloat("last_lng", 31.2357f);
        long now = System.currentTimeMillis();

        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        // جراحة: تم تقليل مرات استدعاء الإلغاء الشامل وتحسينه لضمان عدم تعليق التطبيق في الخلفية
        boolean azkarNotify = safeGetBoolean(prefs, "azkar_notify", true);
        
        for (int i = 0; i < 7; i++) {
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.DAY_OF_YEAR, i);
            PrayerTimes times = PrayerCalculator.getTimes(lat, lng, cal.getTime());
            
            Prayer[] prayers = {Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA};
            for (Prayer p : prayers) {
                Date pDate = times.timeForPrayer(p);
                if (pDate == null) continue;
                
                long triggerTime = pDate.getTime();
                if (triggerTime > now + 1000) {
                    setAlarm(context, am, triggerTime, p, false, lat, lng, i);
                }
                
                if (p == Prayer.FAJR && azkarNotify) {
                    long sabahTime = triggerTime + (15 * 60 * 1000);
                    if (sabahTime > now + 1000) setAzkarAlarm(context, am, sabahTime, "sabah", i);
                }

                if (p == Prayer.ASR && azkarNotify) {
                    long masaaTime = triggerTime + (15 * 60 * 1000);
                    if (masaaTime > now + 1000) setAzkarAlarm(context, am, masaaTime, "masaa", i);
                }
            }
        }
    }

    private static boolean safeGetBoolean(SharedPreferences prefs, String key, boolean defValue) {
        try { return prefs.getBoolean(key, defValue); }
        catch (Exception e) { return Boolean.parseBoolean(prefs.getString(key, String.valueOf(defValue))); }
    }

    private static void setAzkarAlarm(Context context, AlarmManager am, long time, String type, int dayOffset) {
        Intent intent = new Intent(context, PrayerAlarmReceiver.class);
        intent.setAction(PrayerAlarmReceiver.ACTION_PRAYER_ALARM);
        intent.setPackage(context.getPackageName());
        intent.putExtra("isAzkar", true);
        intent.putExtra("azkarType", type);
        
        int rc = (dayOffset * 100) + (type.equals("sabah") ? 80 : 81) + 9000;
        int flags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE : PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent pi = PendingIntent.getBroadcast(context, rc, intent, flags);
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi);
        else am.setExact(AlarmManager.RTC_WAKEUP, time, pi);
    }

    private static void setAlarm(Context context, AlarmManager am, long time, Prayer prayer, boolean isRem, float lat, float lng, int dayOffset) {
        Intent intent = new Intent(context, PrayerAlarmReceiver.class);
        intent.setAction(PrayerAlarmReceiver.ACTION_PRAYER_ALARM);
        intent.setPackage(context.getPackageName());
        intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        
        intent.putExtra("prayerName", PrayerCalculator.getPrayerName(time, lat, lng));
        intent.putExtra("isReminder", isRem);

        int rc = (dayOffset * 100) + (isRem ? 50 : 0) + prayer.ordinal() + 9000;
        int flags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE : PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent pi = PendingIntent.getBroadcast(context, rc, intent, flags);
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            Intent infoIntent = new Intent(context, MainActivity.class);
            PendingIntent infoPi = PendingIntent.getActivity(context, rc + 1000, infoIntent, flags);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(time, infoPi), pi);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi);
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, time, pi);
        }
    }

    public static void cancelAllAlarms(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        // جراحة: تم تحسين حلقة الإلغاء لتقليل عدد العمليات غير الضرورية
        for (int d = 0; d < 8; d++) {
            for (int p = 0; p < 6; p++) {
                cancelSingle(context, am, (d * 100) + p + 9000);
                cancelSingle(context, am, (d * 100) + 50 + p + 9000);
            }
            cancelSingle(context, am, (d * 100) + 80 + 9000);
            cancelSingle(context, am, (d * 100) + 81 + 9000);
        }
    }

    private static void cancelSingle(Context context, AlarmManager am, int rc) {
        Intent intent = new Intent(context, PrayerAlarmReceiver.class);
        intent.setAction(PrayerAlarmReceiver.ACTION_PRAYER_ALARM);
        intent.setPackage(context.getPackageName());
        PendingIntent pi = PendingIntent.getBroadcast(context, rc, intent, PendingIntent.FLAG_NO_CREATE | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0));
        if (pi != null) { am.cancel(pi); pi.cancel(); }
    }
}
