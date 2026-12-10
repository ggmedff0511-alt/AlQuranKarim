package com.bahnabwi.alqurankarim;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.util.Log;
import java.util.concurrent.ExecutorService;

/**
 * مدير تذكير الصلاة على النبي ﷺ
 * يقوم بالتنسيق بين الواجهة والخدمة الخلفية (Receiver)
 * فحص تنبيه التذكير بالصلاة على النبي وتأكيد عمل كافة خيارات الوقت والثلاث خيارات للأصوات.
 */
public class SalatReminderManager {
    private final Context context;
    private final SharedPreferences prefs;
    private final ExecutorService executor;
    private MediaPlayer previewPlayer;

    public SalatReminderManager(Context context, SharedPreferences prefs, ExecutorService executor) {
        this.context = context;
        this.prefs = prefs;
        this.executor = executor;
    }

    public void updateSetting(String key, String value) {
        SharedPreferences.Editor editor = prefs.edit();
        if ("salat_nabi_notify".equals(key)) {
            boolean enabled = Boolean.parseBoolean(value);
            editor.putBoolean("salat_nabi_notify", enabled).apply();
            if (enabled) {
                int interval = prefs.getInt("salat_nabi_interval", 15);
                SalatReminderReceiver.scheduleReminder(context, interval);
            } else {
                SalatReminderReceiver.cancelReminder(context);
            }
        } else if ("salat_nabi_interval".equals(key)) {
            int interval = Integer.parseInt(value);
            editor.putInt("salat_nabi_interval", interval).apply();
            if (prefs.getBoolean("salat_nabi_notify", false)) {
                SalatReminderReceiver.scheduleReminder(context, interval);
            }
        } else if ("salat_nabi_sound".equals(key)) {
            editor.putString("salat_nabi_sound", value).apply();
        }
    }

    public void playSoundPreview(String soundName) {
        executor.execute(() -> {
            try {
                if (previewPlayer != null) {
                    try {
                        if (previewPlayer.isPlaying()) previewPlayer.stop();
                    } catch (Exception ignored) {}
                    previewPlayer.release();
                    previewPlayer = null;
                }
                
                // جراحة: تنظيف اسم ملف الصوت لضمان مطابقته لموارد raw
                String cleanName = soundName;
                if (cleanName.contains("salat_maher")) cleanName = "salat_maher";
                else if (cleanName.contains("in_allah_yasser")) cleanName = "in_allah_yasser";
                else cleanName = "salli_ala_mohammad";

                int resId = context.getResources().getIdentifier(cleanName, "raw", context.getPackageName());
                if (resId != 0) {
                    previewPlayer = MediaPlayer.create(context, resId);
                    if (previewPlayer != null) {
                        previewPlayer.setOnCompletionListener(mp -> {
                            mp.release();
                            if (previewPlayer == mp) previewPlayer = null;
                        });
                        previewPlayer.start();
                    }
                }
            } catch (Exception e) {
                Log.e("SalatReminderManager", "Error playing preview", e);
            }
        });
    }
    
    public void release() {
        if (previewPlayer != null) {
            try { previewPlayer.release(); } catch (Exception ignored) {}
            previewPlayer = null;
        }
    }
}
