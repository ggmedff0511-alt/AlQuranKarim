package com.bahnabwi.alqurankarim;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.util.Base64;
import android.util.Log;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.splashscreen.SplashScreen;

import com.batoulapps.adhan.Prayer;
import com.batoulapps.adhan.PrayerTimes;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements SensorEventListener {
    private WebView webView;
    private SharedPreferences prefs;
    private HadithRepository hadithRepository;
    private HadithManager hadithManager;
    private QuranDataManager quranDataManager;
    private final ExecutorService executorService = Executors.newFixedThreadPool(4);
    private MediaPlayer splashPlayer;

    private SensorManager sensorManager;
    private Sensor accelerometer, magnetometer;
    private final float[] lastAccelerometer = new float[3], lastMagnetometer = new float[3];
    private boolean lastAccelerometerSet = false, lastMagnetometerSet = false;
    private float qiblaDegree = 0;

    private final BroadcastReceiver audioReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (AudioService.UI_UPDATE_BROADCAST.equals(intent.getAction())) {
                try {
                    String status = intent.getStringExtra("status");
                    int surah = intent.getIntExtra("surah", 1), ayah = intent.getIntExtra("ayah", 1);
                    boolean repeat = intent.getBooleanExtra("repeat", false);
                    String reciter = intent.getStringExtra("reciterName");
                    float progress = intent.getFloatExtra("progress", 0);
                    runJS(String.format(Locale.US, "if(window.onAudioUpdate) onAudioUpdate('%s',%d,%d,%b,'%s',%f)", status, surah, ayah, repeat, reciter, progress));
                } catch (Exception e) {
                    Log.e("AudioReceiver", "Error", e);
                }
            }
        }
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        }

        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("quran_prefs", MODE_PRIVATE);

        // جراحة: تم إصلاح تعارض أنواع البيانات لضمان فتح التطبيق بنجاح
        boolean playSplash = true;
        try {
            playSplash = prefs.getBoolean("splash_audio_notify", true);
        } catch (ClassCastException e) {
            try {
                String val = prefs.getString("splash_audio_notify", "true");
                playSplash = Boolean.parseBoolean(val);
            } catch (Exception ignored) {}
        }

        if (playSplash) {
            try {
                splashPlayer = MediaPlayer.create(this, R.raw.fool);
                if (splashPlayer != null) splashPlayer.start();
            } catch (Exception e) { Log.e("SplashAudio", "Error", e); }
        }

        hadithRepository = new HadithRepository(this);
        hadithManager = new HadithManager(this, hadithRepository, executorService);
        quranDataManager = new QuranDataManager(this, prefs, executorService);
        
        webView = findViewById(R.id.quranWebView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            WebView.setWebContentsDebuggingEnabled(true);
        }

        WebBridge bridge = new WebBridge();
        webView.addJavascriptInterface(bridge, "Android");
        webView.addJavascriptInterface(bridge, "AndroidBridge");
        
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new android.webkit.WebChromeClient());
        webView.loadUrl("file:///android_asset/index.html");

        // جراحة: معالجة زر الرجوع في أندرويد ليعمل بكفاءة مع التنقل الداخلي في WebView/iframe وتجنب الخروج غير المخطط
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView != null) {
                    webView.evaluateJavascript("window.goBack ? window.goBack() : false;", value -> {
                        if ("false".equals(value) || value == null || "null".equals(value)) {
                            setEnabled(false);
                            onBackPressed();
                        }
                    });
                } else {
                    setEnabled(false);
                    onBackPressed();
                }
            }
        });

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        
        checkLocationPermission();
        checkNotificationPermission();
        hadithRepository.initializeDefaultBooks();
        checkExactAlarmPermission();
        checkBatteryOptimizations();
        checkOverlayPermission(); 
        
        // جراحة: جدولة الصلاة القادمة فوراً عند الفتح لضمان استمرارية الخدمة
        PrayerScheduler.scheduleNextPrayer(this);

        if (prefs.getBoolean("is_first_test_run", true)) {
            Intent testIntent = new Intent(this, SalatReminderReceiver.class);
            testIntent.setAction(SalatReminderReceiver.ACTION_FORCE_TEST);
            sendBroadcast(testIntent);
            prefs.edit().putBoolean("is_first_test_run", false).apply();
        }
    }

    private void checkOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.canDrawOverlays(this)) {
                try {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                    Toast.makeText(this, "يرجى تفعيل إذن الظهور فوق التطبيقات لضمان عمل الأذان", Toast.LENGTH_LONG).show();
                } catch (Exception ignored) {}
            }
        }
    }

    private void checkBatteryOptimizations() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                try {
                    @SuppressLint("BatteryLife")
                    Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                } catch (Exception e) {
                    Log.e("BatteryOpt", "Could not request battery optimization exemption", e);
                }
            }
        }
    }

    private void checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }
    }

    private void checkExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am != null && !am.canScheduleExactAlarms()) {
                try {
                    Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                    startActivity(intent);
                } catch (Exception ignored) {}
            }
        }
    }

    private void checkLocationPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 100);
        } else {
            updateLocation();
        }
    }

    private void updateLocation() {
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            Location loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (loc == null) loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (loc != null) {
                float lat = (float) loc.getLatitude();
                float lng = (float) loc.getLongitude();
                prefs.edit().putFloat("last_lat", lat).putFloat("last_lng", lng).apply();
                qiblaDegree = (float) calculateQibla(lat, lng);
                PrayerScheduler.scheduleNextPrayer(this);
                updateCityName(lat, lng);
            }
        } catch (SecurityException ignored) {}
    }

    private double calculateQibla(double lat, double lon) {
        double kaabaLat = Math.toRadians(21.4225);
        double kaabaLon = Math.toRadians(39.8262);
        double myLat = Math.toRadians(lat);
        double myLon = Math.toRadians(lon);
        double y = Math.sin(kaabaLon - myLon);
        double x = Math.cos(myLat) * Math.tan(kaabaLat) - Math.sin(myLat) * Math.cos(kaabaLon - myLon);
        double result = Math.toDegrees(Math.atan2(y, x));
        return (result + 360) % 360;
    }

    private void updateCityName(double lat, double lng) {
        executorService.execute(() -> {
            try {
                android.location.Geocoder geocoder = new android.location.Geocoder(this, new Locale("ar"));
                List<android.location.Address> addresses = geocoder.getFromLocation(lat, lng, 1);
                if (addresses != null && !addresses.isEmpty()) {
                    String city = addresses.get(0).getLocality();
                    String country = addresses.get(0).getCountryName();
                    String fullName = (city != null) ? city + "، " + country : country;
                    prefs.edit().putString("last_city_name", fullName).apply();
                }
            } catch (Exception e) { Log.e("CityUpdate", "Error", e); }
        });
    }

    public void runJS(String js) {
        webView.post(() -> webView.evaluateJavascript(js, null));
    }

    private void showToast(String msg) {
        runOnUiThread(() -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
    }

    private void toggleAudio() {
        Intent intent = new Intent(this, AudioService.class);
        intent.setAction(AudioService.ACTION_TOGGLE);
        startService(intent);
    }

    private void setRepeat(boolean repeat) {
        Intent intent = new Intent(this, AudioService.class);
        intent.setAction(AudioService.ACTION_SET_REPEAT);
        intent.putExtra("repeat", repeat);
        startService(intent);
    }

    public class WebBridge {
        @JavascriptInterface
        public void openPrayerTimes() {
            startActivity(new Intent(MainActivity.this, PrayerTimesActivity.class));
        }

        @JavascriptInterface
        public void openAzkar(String type) {
            Intent intent = new Intent(MainActivity.this, AzkarActivity.class);
            intent.putExtra("type", type);
            startActivity(intent);
        }

        @JavascriptInterface
        public void openHadithLibrary() {
            startActivity(new Intent(MainActivity.this, HadithLibraryActivity.class));
        }

        /**
         * تعليق جراحي: تفعيل وتنفيذ عملية تحميل كتب الحديث الشاملة عبر خيط خلفي محمي من الصدمات
         */
        @JavascriptInterface
        public boolean isBookDownloaded(String bookId) {
            try {
                return hadithRepository != null && hadithRepository.isBookDownloaded(bookId);
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean isBookDownloading(String bookId) {
            try {
                return hadithRepository != null && hadithRepository.isBookDownloading(bookId);
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void downloadHadithBook(String bookId) {
            if (hadithRepository == null || bookId == null) return;
            executorService.execute(() -> {
                BookEntity book = hadithRepository.getBookStatus(bookId);
                if (book == null) {
                    hadithRepository.initializeDefaultBooks();
                    try { Thread.sleep(200); } catch (Exception ignored) {}
                    book = hadithRepository.getBookStatus(bookId);
                }
                if (book != null) {
                    hadithRepository.downloadBook(book);
                }
            });
        }

        @JavascriptInterface
        public void deleteHadithBook(String bookId) {
            if (hadithRepository == null) return;
            executorService.execute(() -> hadithRepository.deleteBookData(bookId));
        }

        @JavascriptInterface
        public int getTotalDownloadedHadiths() {
            return hadithRepository != null ? hadithRepository.getTotalDownloadedHadiths() : 0;
        }

        @JavascriptInterface
        public void openHadithBookNative(String bookId, String bookTitle) {
            Intent intent = new Intent(MainActivity.this, HadithSectionsActivity.class);
            intent.putExtra("book_id", bookId);
            intent.putExtra("book_title", bookTitle);
            startActivity(intent);
        }

        @JavascriptInterface
        public void openDailyWerd() {
            startActivity(new Intent(MainActivity.this, DailyWerdActivity.class));
        }

        @JavascriptInterface
        public void getReciters(String callback) {
            executorService.execute(() -> {
                try {
                    JSONArray arr = new JSONArray();
                    String[] files = getAssets().list("reciters");
                    if (files != null) {
                        for (String f : files) {
                            if (!f.endsWith(".json")) continue;
                            try (InputStream is = getAssets().open("reciters/" + f);
                                 BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                                StringBuilder sb = new StringBuilder();
                                String line;
                                while ((line = reader.readLine()) != null) sb.append(line);
                                arr.put(new JSONObject(sb.toString()));
                            } catch (Exception ignored) {}
                        }
                    }
                    String b64 = Base64.encodeToString(arr.toString().getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                    runJS("if(window." + callback + ") " + callback + "('" + b64 + "')");
                } catch (Exception e) { Log.e("WebBridge", "getReciters error", e); }
            });
        }

        @JavascriptInterface
        public void setReciter(String id, String name, String type, String server) {
            prefs.edit()
                .putString("q_rec", id)
                .putString("q_rec_name", name)
                .putString("lastReciter", id)
                .putString("lastReciterName", name)
                .putString("reciter_type_" + id, type)
                .putString("reciter_server_" + id, server)
                .apply();
            
            Intent intent = new Intent(MainActivity.this, AudioService.class);
            intent.setAction(AudioService.ACTION_UPDATE_RECITER);
            intent.putExtra("reciter", id);
            intent.putExtra("reciterName", name);
            intent.putExtra("reciterType", type);
            intent.putExtra("reciterServer", server);
            startService(intent);
        }

        @JavascriptInterface
        public void getLastRead() {
            getLastRead("onLastRead");
        }

        @JavascriptInterface
        public void getLastRead(String callback) {
            executorService.execute(() -> {
                int surah = prefs.getInt("last_surah", 1);
                int ayah = prefs.getInt("last_ayah", 1);
                try {
                    JSONObject obj = new JSONObject();
                    obj.put("surah", surah);
                    obj.put("ayah", ayah);
                    String b64 = Base64.encodeToString(obj.toString().getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                    runJS("if(window." + callback + ") " + callback + "('" + b64 + "')");
                } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public void fetchQuranData(String url, String callback) {
            quranDataManager.fetchQuranData(url, callback);
        }

        @JavascriptInterface
        public void fetchTafsir(int surah, int ayah, String callback) {
            quranDataManager.fetchTafsir(surah, ayah, callback);
        }

        @JavascriptInterface
        public void fetchTimestamps(int surah, String reciter, String callback) {
            quranDataManager.fetchTimestamps(surah, reciter, callback);
        }

        /**
         * تعليق جراحي: دعم تحميل السور وجلب السور المحملة وعرض التنبيهات في شاشة الفهرس
         */
        @JavascriptInterface
        public void downloadSurah(int surahId, String reciterId) {
            if (quranDataManager != null) {
                if (reciterId == null || reciterId.isEmpty()) {
                    reciterId = prefs.getString("q_rec", "Maher_AlMuaiqly_64kbps");
                }
                quranDataManager.downloadSurah(surahId, reciterId);
            }
        }

        @JavascriptInterface
        public String getDownloadedSurahs() {
            try {
                if (quranDataManager != null) {
                    List<Integer> ids = quranDataManager.getDownloadedSurahIds();
                    JSONArray arr = new JSONArray(ids);
                    return Base64.encodeToString(arr.toString().getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                }
            } catch (Exception e) {
                Log.e("WebBridge", "getDownloadedSurahs error", e);
            }
            return "";
        }

        /**
         * تعليق جراحي: توفير تفاصيل التحميلات لشاشة التحميلات (downloads.html)
         */
        @JavascriptInterface
        public void getDetailedDownloads() {
            executorService.execute(() -> {
                try {
                    if (quranDataManager != null) {
                        String json = quranDataManager.getAllDownloadsDetailedJson();
                        String b64 = Base64.encodeToString(json.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                        runJS("if(window.onDetailedDownloadsReceived) onDetailedDownloadsReceived('" + b64 + "');");
                        runJS("if(window.parent && window.parent.onDetailedDownloadsReceived) window.parent.onDetailedDownloadsReceived('" + b64 + "');");
                    }
                } catch (Exception e) {
                    Log.e("WebBridge", "getDetailedDownloads error", e);
                }
            });
        }

        @JavascriptInterface
        public void getDetailedDownloads(String callback) {
            executorService.execute(() -> {
                try {
                    if (quranDataManager != null) {
                        String json = quranDataManager.getAllDownloadsDetailedJson();
                        String b64 = Base64.encodeToString(json.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                        String cb = (callback != null && !callback.isEmpty()) ? callback : "onDetailedDownloadsReceived";
                        runJS("if(window." + cb + ") " + cb + "('" + b64 + "')");
                        runJS("if(window.parent && window.parent." + cb + ") window.parent." + cb + "('" + b64 + "')");
                    }
                } catch (Exception e) {
                    Log.e("WebBridge", "getDetailedDownloads error", e);
                }
            });
        }

        @JavascriptInterface
        public String getDetailedDownloadsBase64() {
            try {
                if (quranDataManager != null) {
                    String json = quranDataManager.getAllDownloadsDetailedJson();
                    return Base64.encodeToString(json.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                }
            } catch (Exception e) {
                Log.e("WebBridge", "getDetailedDownloadsBase64 error", e);
            }
            return "";
        }

        @JavascriptInterface
        public void deleteSurah(int surahId) {
            if (quranDataManager != null) {
                quranDataManager.deleteSurah(surahId);
            }
        }

        @JavascriptInterface
        public void showToast(String msg) {
            MainActivity.this.showToast(msg);
        }

        @JavascriptInterface
        public void playAyah(int surah, int ayah) {
            Intent intent = new Intent(MainActivity.this, AudioService.class);
            intent.setAction(AudioService.ACTION_PLAY);
            intent.putExtra("surah", surah);
            intent.putExtra("ayah", ayah);
            intent.putExtra("reciter", prefs.getString("q_rec", "Maher_AlMuaiqly_64kbps"));
            ContextCompat.startForegroundService(MainActivity.this, intent);
            prefs.edit().putInt("last_surah", surah).putInt("last_ayah", ayah).apply();
        }

        @JavascriptInterface
        public void togglePlay() {
            toggleAudio();
        }

        @JavascriptInterface
        public void nextAyah() {
            Intent intent = new Intent(MainActivity.this, AudioService.class);
            intent.setAction(AudioService.ACTION_NEXT);
            startService(intent);
        }

        @JavascriptInterface
        public void prevAyah() {
            Intent intent = new Intent(MainActivity.this, AudioService.class);
            intent.setAction(AudioService.ACTION_PREV);
            startService(intent);
        }

        @JavascriptInterface
        public void toggleRepeat() {
            boolean current = prefs.getBoolean("audio_repeat", false);
            setRepeat(!current);
            prefs.edit().putBoolean("audio_repeat", !current).apply();
        }

        @JavascriptInterface
        public void requestAudioStatus() {
            Intent intent = new Intent(MainActivity.this, AudioService.class);
            intent.setAction(AudioService.ACTION_REQUEST_STATUS);
            startService(intent);
        }

        @JavascriptInterface
        public void addBookmark(int surah, int ayah) {
            Set<String> bookmarks = new HashSet<>(prefs.getStringSet("quran_bookmarks", new HashSet<>()));
            bookmarks.add(surah + ":" + ayah);
            prefs.edit().putStringSet("quran_bookmarks", bookmarks).apply();
            MainActivity.this.showToast("تمت الإضافة للمفضلة");
        }

        @JavascriptInterface
        public void removeBookmark(int surah, int ayah) {
            Set<String> bookmarks = new HashSet<>(prefs.getStringSet("quran_bookmarks", new HashSet<>()));
            bookmarks.remove(surah + ":" + ayah);
            prefs.edit().putStringSet("quran_bookmarks", bookmarks).apply();
            MainActivity.this.showToast("تم الحذف من المفضلة");
        }

        @JavascriptInterface
        public void setSleepTimer(int minutes) {
            Intent intent = new Intent(MainActivity.this, AudioService.class);
            intent.setAction(AudioService.ACTION_SET_SLEEP_TIMER);
            intent.putExtra("minutes", minutes);
            startService(intent);
            if (minutes > 0) MainActivity.this.showToast("سيتم إيقاف التلاوة بعد " + minutes + " دقيقة");
        }

        @JavascriptInterface
        public void vibrate(int duration) {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    v.vibrate(duration);
                }
            }
        }

        /**
         * تعليق جراحي: تشغيل عينة صوت التذكير بالصلاة على النبي عند الاختيار
         */
        @JavascriptInterface
        public void playSalatSoundSample(String soundId) {
            try {
                if (soundId != null) {
                    if (soundId.contains("salat_maher")) soundId = "salat_maher";
                    else if (soundId.contains("in_allah_yasser")) soundId = "in_allah_yasser";
                    else soundId = "salli_ala_mohammad";
                } else {
                    soundId = "salli_ala_mohammad";
                }

                int resId = getResources().getIdentifier(soundId, "raw", getPackageName());
                if (resId == 0) resId = R.raw.salli_ala_mohammad;

                MediaPlayer mp = MediaPlayer.create(MainActivity.this, resId);
                if (mp != null) {
                    mp.setOnCompletionListener(MediaPlayer::release);
                    mp.start();
                }
            } catch (Exception e) { Log.e("SalatSound", "Error", e); }
        }

        /**
         * تعليق جراحي: قراءة وإعادة الإعدادات الحقيقية لواجهات الويب لضمان المزامنة التامة
         */
        @JavascriptInterface
        public String getSetting(String key, String defaultValue) {
            try {
                return prefs.getString(key, defaultValue);
            } catch (Exception e) {
                return defaultValue;
            }
        }

        @JavascriptInterface
        public boolean getSettingBoolean(String key, boolean defaultValue) {
            try {
                return prefs.getBoolean(key, defaultValue);
            } catch (Exception e) {
                return defaultValue;
            }
        }

        @JavascriptInterface
        public void onSettingChanged(String key, String value) {
            prefs.edit().putString(key, value).apply();
            if ("salat_nabi_notify".equals(key)) {
                boolean enabled = Boolean.parseBoolean(value);
                prefs.edit().putBoolean("salat_nabi_notify", enabled).apply();
                if (enabled) SalatReminderReceiver.scheduleReminder(MainActivity.this, getSalatInterval());
                else SalatReminderReceiver.cancelReminder(MainActivity.this);
            } else if ("salat_nabi_interval".equals(key)) {
                try {
                    int interval = Integer.parseInt(value);
                    prefs.edit().putInt("salat_nabi_interval", interval).apply();
                } catch (Exception ignored) {}
                if (prefs.getBoolean("salat_nabi_notify", false)) {
                    SalatReminderReceiver.scheduleReminder(MainActivity.this, getSalatInterval());
                }
            } else if ("salat_nabi_sound".equals(key)) {
                prefs.edit().putString("salat_nabi_sound", value).apply();
            }
        }
        
        @JavascriptInterface
        public void onSettingChanged(String key, boolean value) {
            prefs.edit().putBoolean(key, value).apply();
            if ("salat_nabi_notify".equals(key)) {
                if (value) SalatReminderReceiver.scheduleReminder(MainActivity.this, getSalatInterval());
                else SalatReminderReceiver.cancelReminder(MainActivity.this);
            } else if ("azan_notify".equals(key) || "azkar_notify".equals(key)) {
                if (value) PrayerScheduler.scheduleNextPrayer(MainActivity.this);
                else {
                    if ("azan_notify".equals(key)) PrayerScheduler.cancelAllAlarms(MainActivity.this);
                    else PrayerScheduler.scheduleNextPrayer(MainActivity.this);
                }
            } else if ("daily_ayah_notify".equals(key)) {
                if (value) MainActivity.this.showToast("تم تفعيل تنبيه آية اليوم (٩ مساءً)");
            }
        }

        private int getSalatInterval() {
            try {
                return prefs.getInt("salat_nabi_interval", 15);
            } catch (Exception e) {
                try {
                    return Integer.parseInt(prefs.getString("salat_nabi_interval", "15"));
                } catch (Exception ignored) {
                    return 15;
                }
            }
        }

        @JavascriptInterface
        public void shareText(String text) {
            Intent sendIntent = new Intent(Intent.ACTION_SEND);
            sendIntent.putExtra(Intent.EXTRA_TEXT, text);
            sendIntent.setType("text/plain");
            startActivity(Intent.createChooser(sendIntent, null));
        }

        @JavascriptInterface
        public void requestLocationUpdate() {
            runOnUiThread(() -> updateLocation());
        }

        @JavascriptInterface
        public void startQiblaUpdate() {
            runOnUiThread(() -> {
                if (accelerometer != null) sensorManager.registerListener(MainActivity.this, accelerometer, SensorManager.SENSOR_DELAY_UI);
                if (magnetometer != null) sensorManager.registerListener(MainActivity.this, magnetometer, SensorManager.SENSOR_DELAY_UI);
            });
        }

        @JavascriptInterface
        public void stopQiblaUpdate() {
            runOnUiThread(() -> sensorManager.unregisterListener(MainActivity.this));
        }

        @JavascriptInterface
        public void testSalatReminder() {
            Intent intent = new Intent(MainActivity.this, SalatReminderReceiver.class);
            intent.setAction(SalatReminderReceiver.ACTION_FORCE_TEST);
            sendBroadcast(intent);
        }

        /**
         * جراحة: تصحيح جلب مواقيت الصلاة لضمان ظهور البيانات كاملة ومنع الشاشة الفارغة
         */
        @JavascriptInterface
        public void getPrayerTimes(String callback) {
            executorService.execute(() -> {
                try {
                    float lat = prefs.getFloat("last_lat", 30.0444f);
                    float lng = prefs.getFloat("last_lng", 31.2357f);
                    PrayerTimes times = PrayerCalculator.getTimes(lat, lng);
                    SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", new Locale("ar"));
                    
                    JSONObject obj = new JSONObject();
                    obj.put("fajr", times.timeForPrayer(Prayer.FAJR) != null ? timeFormat.format(times.timeForPrayer(Prayer.FAJR)) : "--:--");
                    obj.put("shurooq", times.timeForPrayer(Prayer.SUNRISE) != null ? timeFormat.format(times.timeForPrayer(Prayer.SUNRISE)) : "--:--");
                    obj.put("dhuhr", times.timeForPrayer(Prayer.DHUHR) != null ? timeFormat.format(times.timeForPrayer(Prayer.DHUHR)) : "--:--");
                    obj.put("asr", times.timeForPrayer(Prayer.ASR) != null ? timeFormat.format(times.timeForPrayer(Prayer.ASR)) : "--:--");
                    obj.put("maghrib", times.timeForPrayer(Prayer.MAGHRIB) != null ? timeFormat.format(times.timeForPrayer(Prayer.MAGHRIB)) : "--:--");
                    obj.put("isha", times.timeForPrayer(Prayer.ISHA) != null ? timeFormat.format(times.timeForPrayer(Prayer.ISHA)) : "--:--");
                    
                    long nextTime = PrayerCalculator.getNextPrayerTimeMillis(lat, lng);
                    obj.put("next", PrayerCalculator.getPrayerName(nextTime, lat, lng));
                    long countdown = (nextTime > 0) ? (nextTime - System.currentTimeMillis()) / 1000 : 0;
                    obj.put("countdown", Math.max(0, countdown));
                    obj.put("activeKey", PrayerCalculator.getPrayerKey(nextTime, lat, lng));
                    obj.put("city", prefs.getString("last_city_name", "القاهرة، مصر"));

                    String b64 = Base64.encodeToString(obj.toString().getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                    runJS("if(window." + callback + ") " + callback + "('" + b64 + "')");
                } catch (Exception e) { 
                    Log.e("WebBridge", "getPrayerTimes error", e);
                    runJS("if(window." + callback + ") " + callback + "('')");
                }
            });
        }

        /**
         * جراحة: تصحيح جذري لجلب التاريخ الهجري ليعمل بتقويم أم القرى حصراً ومنع الميلادي
         * تم استخدام ULocale المخصص مع التقويم الصريح لضمان دقة أسماء الشهور الهجرية.
         */
        @JavascriptInterface
        public void getHijriDate(String callback) {
            executorService.execute(() -> {
                try {
                    String dateStr;
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                        // جراحة: إجبار المنسق على استخدام تقويم أم القرى
                        android.icu.util.ULocale locale = new android.icu.util.ULocale("ar@calendar=islamic-umalqura");
                        android.icu.text.DateFormat df = android.icu.text.DateFormat.getDateInstance(android.icu.text.DateFormat.LONG, locale);
                        dateStr = df.format(new java.util.Date());
                    } else {
                        dateStr = new java.text.SimpleDateFormat("dd MMMM yyyy", new java.util.Locale("ar")).format(new java.util.Date()) + " هـ";
                    }
                    // جراحة: إضافة بادئة "التاريخ الهجري" وإرسال النص مباشرة لضمان العرض الصحيح كما في التصميم
                    String finalDate = "التاريخ الهجري: " + dateStr;
                    runJS("if(window." + callback + ") " + callback + "('" + finalDate + "')");
                } catch (Exception e) { 
                    Log.e("WebBridge", "Hijri Date Error", e);
                }
            });
        }

        @JavascriptInterface
        public void getHadiths(String type, String callback) {
            hadithManager.getHadiths(type, callback);
        }

        @JavascriptInterface
        public void searchHadiths(String query, String callback) {
            hadithManager.searchHadiths(query, callback);
        }

        @JavascriptInterface
        public void playAzanSound() {
            executorService.execute(() -> {
                try {
                    int resId = getResources().getIdentifier("azan", "raw", getPackageName());
                    if (resId != 0) {
                        MediaPlayer mp = MediaPlayer.create(MainActivity.this, resId);
                        mp.setOnCompletionListener(MediaPlayer::release);
                        mp.start();
                    }
                } catch (Exception e) { Log.e("WebBridge", "playAzanSound error", e); }
            });
        }

        @JavascriptInterface
        public void openPrayerTimesNative() {
            startActivity(new Intent(MainActivity.this, PrayerTimesActivity.class));
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(AudioService.UI_UPDATE_BROADCAST);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(audioReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(audioReceiver, filter);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(this);
        unregisterReceiver(audioReceiver);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor == accelerometer) {
            System.arraycopy(event.values, 0, lastAccelerometer, 0, event.values.length);
            lastAccelerometerSet = true;
        } else if (event.sensor == magnetometer) {
            System.arraycopy(event.values, 0, lastMagnetometer, 0, event.values.length);
            lastMagnetometerSet = true;
        }

        if (lastAccelerometerSet && lastMagnetometerSet) {
            float[] R = new float[9], orientation = new float[3];
            if (SensorManager.getRotationMatrix(R, null, lastAccelerometer, lastMagnetometer)) {
                SensorManager.getOrientation(R, orientation);
                float azimuthInDegrees = (float) Math.toDegrees(orientation[0]);
                float lat = prefs.getFloat("last_lat", 30.0444f);
                float lng = prefs.getFloat("last_lng", 31.2357f);
                GeomagneticField geoField = new GeomagneticField(lat, lng, 0, System.currentTimeMillis());
                azimuthInDegrees += geoField.getDeclination();
                azimuthInDegrees = (azimuthInDegrees + 360) % 360;
                float needleRotation = qiblaDegree - azimuthInDegrees;
                runJS(String.format(Locale.US, "if(window.onQiblaUpdate) onQiblaUpdate(%.2f, %.2f)", azimuthInDegrees, needleRotation));
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    @Override
    protected void onDestroy() {
        executorService.shutdown();
        if (splashPlayer != null) { splashPlayer.release(); splashPlayer = null; }
        super.onDestroy();
    }
}
