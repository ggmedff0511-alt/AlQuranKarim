package com.bahnabwi.alqurankarim;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

/**
 * خدمة تشغيل الأذان الحقيقية المطورة - المصحف الكوني
 * تم التحديث لضمان:
 * 1. رفع صوت الأذان لأقصى درجة (Stream Alarm).
 * 2. العمل في الخلفية حتى مع قيود أندرويد 14.
 * 3. المزامنة مع شاشة الأذان الكاملة.
 */
public class AzanService extends Service implements AudioManager.OnAudioFocusChangeListener {
    private static final String TAG = "AzanService";
    private static final String CHANNEL_ID = "AzanServiceChannel_v11"; 
    private MediaPlayer mediaPlayer;
    private PowerManager.WakeLock wakeLock;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;

    @Override
    public void onCreate() {
        super.onCreate();
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AlQuranKarim:AzanWakeLock");
            if (!wakeLock.isHeld()) wakeLock.acquire(15 * 60 * 1000L); // 15 دقيقة كحد أقصى
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || "STOP_AZAN".equals(intent.getAction())) {
            stopAzan();
            stopSelf();
            return START_NOT_STICKY;
        }

        String prayerName = intent.getStringExtra("prayerName");
        createNotificationChannel();
        startAzanForeground(prayerName != null ? prayerName : "الصلاة");
        
        // محاولة فتح شاشة الأذان فوراً
        try {
            Intent activityIntent = new Intent(this, AzanActivity.class);
            activityIntent.putExtra("prayerName", prayerName);
            activityIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(activityIntent);
        } catch (Exception e) {
            Log.e(TAG, "فشل فتح النشاط من الخلفية: " + e.getMessage());
        }

        requestAudioFocusAndPlay();

        return START_NOT_STICKY;
    }

    private void startAzanForeground(String prayerName) {
        Intent activityIntent = new Intent(this, AzanActivity.class);
        activityIntent.putExtra("prayerName", prayerName);
        PendingIntent fullScreenPI = PendingIntent.getActivity(this, 1003, activityIntent, 
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stopIntent = new Intent(this, AzanService.class);
        stopIntent.setAction("STOP_AZAN");
        PendingIntent stopPI = PendingIntent.getService(this, 1004, stopIntent, PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("حان الآن موعد أذان " + prayerName)
                .setContentText("الله أكبر، الله أكبر")
                .setSmallIcon(R.drawable.ic_clock)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setFullScreenIntent(fullScreenPI, true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إيقاف الأذان", stopPI)
                .setOngoing(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(2001, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(2001, notification);
        }
    }

    private void requestAudioFocusAndPlay() {
        // جراحة: رفع مستوى صوت المنبه للأقصى لضمان سماع الأذان
        try {
            if (audioManager != null) {
                int maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0);
            }
        } catch (Exception ignored) {}

        AudioAttributes aa = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(aa)
                    .setOnAudioFocusChangeListener(this)
                    .build();
            audioManager.requestAudioFocus(focusRequest);
        } else {
            audioManager.requestAudioFocus(this, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN);
        }
        playAzan(aa);
    }

    private void playAzan(AudioAttributes aa) {
        try {
            if (mediaPlayer != null) { mediaPlayer.release(); mediaPlayer = null; }
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(aa);
            
            // التأكد من استخدام الملف الصحيح azan.mp3
            AssetFileDescriptor afd = getResources().openRawResourceFd(R.raw.azan);
            if (afd != null) {
                mediaPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
                mediaPlayer.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
                mediaPlayer.setVolume(1.0f, 1.0f); 
                mediaPlayer.setOnPreparedListener(MediaPlayer::start);
                mediaPlayer.setOnCompletionListener(mp -> stopSelf());
                mediaPlayer.prepareAsync();
            }
        } catch (Exception e) {
            Log.e(TAG, "خطأ في تشغيل صوت الأذان: " + e.getMessage());
            stopSelf();
        }
    }

    private void stopAzan() {
        if (mediaPlayer != null) {
            try { if (mediaPlayer.isPlaying()) mediaPlayer.stop(); mediaPlayer.release(); } catch (Exception ignored) {}
            mediaPlayer = null;
        }
        if (audioManager != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
                audioManager.abandonAudioFocusRequest(focusRequest);
            } else {
                audioManager.abandonAudioFocus(this);
            }
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(
                    CHANNEL_ID, "خدمة الأذان الصوتية", NotificationManager.IMPORTANCE_HIGH
            );
            serviceChannel.setSound(null, null); 
            serviceChannel.setBypassDnd(true);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(serviceChannel);
        }
    }

    @Override
    public void onAudioFocusChange(int focusChange) {
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
            stopAzan();
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        stopAzan();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }

    @Nullable @Override public IBinder onBind(Intent intent) { return null; }
}
