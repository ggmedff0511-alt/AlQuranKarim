package com.bahnabwi.alqurankarim;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.batoulapps.adhan.Prayer;
import com.batoulapps.adhan.PrayerTimes;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * شاشة مواقيت الصلاة - نسخة الإصلاح الشامل للمحترفين
 * تم التعديل جراحياً لإضافة تنبيهات الأذان وضمان عمل النظام بشكل سليم.
 */
public class PrayerTimesActivity extends AppCompatActivity implements SensorEventListener {

    private static final String TAG = "PrayerTimesActivity";
    private static final int LOCATION_PERMISSION_REQUEST_CODE = 1001;
    
    private final ExecutorService executorService = Executors.newSingleThreadExecutor();
    private ProgressBar progressBar;
    private TextView tvDate, tvCity;
    
    private TextView tvNextPrayerName, tvCountdown;
    private final Handler countdownHandler = new Handler(Looper.getMainLooper());
    private Runnable countdownRunnable;
    
    private long cachedNextTime = 0;
    private String cachedNextName = "";

    private ImageView ivCompassBase, ivCompassNeedle, ivKaabaIcon;
    private SensorManager sensorManager;
    private Sensor accelerometer, magnetometer;
    private final float[] lastAccelerometer = new float[3], lastMagnetometer = new float[3];
    private boolean lastAccelerometerSet = false, lastMagnetometerSet = false;
    private float qiblaDegree = 0f;

    private LocationManager locationManager;
    private double latitude = 30.0444, longitude = 31.2357;
    private SharedPreferences prefs;
    private Vibrator vibrator;
    private boolean hasVibrated = false;

    private MaterialCardView cardAzanWarning;
    private TextView tvAzanWarningMessage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_prayer_times);

        prefs = getSharedPreferences("quran_prefs", MODE_PRIVATE);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);

        progressBar = findViewById(R.id.pbLoadingPrayer);
        tvDate = findViewById(R.id.tvDate);
        tvCity = findViewById(R.id.tvCity);
        tvNextPrayerName = findViewById(R.id.tvNextPrayerName);
        tvCountdown = findViewById(R.id.tvCountdown);
        ivKaabaIcon = findViewById(R.id.ivKaabaIcon);
        ivCompassBase = findViewById(R.id.ivCompassBase);
        ivCompassNeedle = findViewById(R.id.ivCompassNeedle);

        cardAzanWarning = findViewById(R.id.cardAzanWarning);
        tvAzanWarningMessage = findViewById(R.id.tvAzanWarningMessage);

        // جراحة: تحميل فوري للبيانات قبل عرض الشاشة لمنع الـ Flickering
        this.latitude = prefs.getFloat("last_lat", 30.0444f);
        this.longitude = prefs.getFloat("last_lng", 31.2357f);
        displayOfflinePrayerTimes(latitude, longitude);
        updateHijriDate(); // جراحة: عرض التاريخ الهجري فوراً عند الفتح
        tvCity.setText(prefs.getString("last_city_name", "جارٍ التحديد..."));
        
        // تحديث أولي للعداد قبل بدء الحلقة التكرارية
        updateNextPrayerCache();
        updateTimerUI();

        findViewById(R.id.layoutNextPrayer).setOnClickListener(v -> {
            long testTime = System.currentTimeMillis() + 10000;
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            Intent intent = new Intent(this, PrayerAlarmReceiver.class);
            intent.setAction(PrayerAlarmReceiver.ACTION_PRAYER_ALARM);
            intent.putExtra("prayerName", "اختبار");
            intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            PendingIntent pi = PendingIntent.getBroadcast(this, 1002, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            if (am != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) am.setAlarmClock(new AlarmManager.AlarmClockInfo(testTime, pi), pi);
                else am.setExact(AlarmManager.RTC_WAKEUP, testTime, pi);
            }
            Toast.makeText(this, "سيتم اختبار الأذان خلال 10 ثوانٍ..", Toast.LENGTH_SHORT).show();
        });

        MaterialButton btnBack = findViewById(R.id.btnBackPrayer);
        btnBack.setOnClickListener(v -> finish());

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        
        checkLocationPermission();
        
        cardAzanWarning.setOnClickListener(v -> {
            // توجيه المستخدم لإعدادات التطبيق عند الضغط على التحذير
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            Uri uri = Uri.fromParts("package", getPackageName(), null);
            intent.setData(uri);
            startActivity(intent);
        });
    }

    private void checkAzanRequirements() {
        StringBuilder warning = new StringBuilder();
        boolean needsAction = false;

        // 1. تحقق من تفعيل الأذان في الإعدادات
        boolean isAzanEnabled = true;
        try {
            isAzanEnabled = prefs.getBoolean("azan_notify", true);
        } catch (Exception e) {
            isAzanEnabled = Boolean.parseBoolean(prefs.getString("azan_notify", "true"));
        }
        
        if (!isAzanEnabled) {
            warning.append("• تنبيه الأذان معطل من الإعدادات.\n");
            needsAction = true;
        }

        // 2. تحقق من إذن الإشعارات (Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                warning.append("• إذن الإشعارات غير مفعل.\n");
                needsAction = true;
            }
        }

        // 3. تحقق من إذن الظهور فوق التطبيقات
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.canDrawOverlays(this)) {
                warning.append("• إذن الظهور فوق التطبيقات مطلوب لعرض شاشة الأذان.\n");
                needsAction = true;
            }
        }

        // 4. تحقق من تحسين البطارية
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                warning.append("• يرجى استثناء التطبيق من تحسين البطارية لضمان دقة المواعيد.\n");
                needsAction = true;
            }
        }

        if (needsAction) {
            tvAzanWarningMessage.setText("الأذان قد لا يعمل بشكل صحيح للأسباب التالية:\n" + warning.toString().trim() + "\nإضغط هنا للإصلاح.");
            cardAzanWarning.setVisibility(View.VISIBLE);
        } else {
            cardAzanWarning.setVisibility(View.GONE);
        }
    }

    /** جراحة: دالة متخصصة لجلب التاريخ الهجري بدقة تقويم أم القرى وعرضه في الواجهة الأصلية */
    private void updateHijriDate() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                android.icu.text.DateFormat df = android.icu.text.DateFormat.getDateInstance(android.icu.text.DateFormat.LONG, new android.icu.util.ULocale("ar@calendar=islamic-umalqura"));
                String date = df.format(new Date());
                if (tvDate != null) tvDate.setText(date);
            } else {
                // بديل للأجهزة القديمة
                SimpleDateFormat sdf = new SimpleDateFormat("dd MMMM yyyy", new Locale("ar"));
                if (tvDate != null) tvDate.setText(sdf.format(new Date()) + " هـ");
            }
        } catch (Exception e) { Log.e(TAG, "Hijri Error", e); }
    }

    private void updateNextPrayerCache() {
        cachedNextTime = PrayerCalculator.getNextPrayerTimeMillis(latitude, longitude);
        cachedNextName = PrayerCalculator.getPrayerName(cachedNextTime, latitude, longitude);
    }

    private void updateTimerUI() {
        long now = System.currentTimeMillis();
        long diff = cachedNextTime - now;
        if (diff <= 0) {
            updateNextPrayerCache();
            diff = cachedNextTime - now;
        }
        if (diff > 0) {
            long hours = (diff / (1000 * 60 * 60)), mins = (diff / (1000 * 60)) % 60, secs = (diff / 1000) % 60;
            if (tvNextPrayerName != null) tvNextPrayerName.setText(getString(R.string.next_prayer_countdown, cachedNextName));
            if (tvCountdown != null) tvCountdown.setText(String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs));
        }
    }

    private void startCountdownTimer() {
        if (countdownRunnable != null) countdownHandler.removeCallbacks(countdownRunnable);
        
        updateTimerUI(); // تحديث فوري

        countdownRunnable = new Runnable() {
            @Override
            public void run() {
                updateTimerUI();
                countdownHandler.postDelayed(this, 1000);
            }
        };
        countdownHandler.postDelayed(countdownRunnable, 1000);
    }

    private void displayOfflinePrayerTimes(double lat, double lng) {
        try {
            PrayerTimes times = PrayerCalculator.getTimes(lat, lng);
            SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", new Locale("ar"));
            setPrayerItem(findViewById(R.id.layoutFajr), getString(R.string.fajr), timeFormat.format(times.timeForPrayer(Prayer.FAJR)));
            setPrayerItem(findViewById(R.id.layoutSunrise), getString(R.string.sunrise), timeFormat.format(times.timeForPrayer(Prayer.SUNRISE)));
            setPrayerItem(findViewById(R.id.layoutDhuhr), getString(R.string.dhuhr), timeFormat.format(times.timeForPrayer(Prayer.DHUHR)));
            setPrayerItem(findViewById(R.id.layoutAsr), getString(R.string.asr), timeFormat.format(times.timeForPrayer(Prayer.ASR)));
            setPrayerItem(findViewById(R.id.layoutMaghrib), getString(R.string.maghrib), timeFormat.format(times.timeForPrayer(Prayer.MAGHRIB)));
            setPrayerItem(findViewById(R.id.layoutIsha), getString(R.string.isha), timeFormat.format(times.timeForPrayer(Prayer.ISHA)));
        } catch (Exception ignored) {}
    }

    private void checkLocationPermission() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, LOCATION_PERMISSION_REQUEST_CODE);
        } else { getCurrentLocation(); }
    }

    private void getCurrentLocation() {
        try {
            Location location = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (location == null) location = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (location != null) updateLocationData(location.getLatitude(), location.getLongitude());
            
            locationManager.requestSingleUpdate(LocationManager.NETWORK_PROVIDER, new LocationListener() {
                @Override public void onLocationChanged(@NonNull Location loc) { updateLocationData(loc.getLatitude(), loc.getLongitude()); }
                @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
                @Override public void onProviderEnabled(@NonNull String provider) {}
                @Override public void onProviderDisabled(@NonNull String provider) {}
            }, Looper.getMainLooper());
        } catch (SecurityException ignored) {}
    }

    private void updateLocationData(double lat, double lng) {
        this.latitude = lat; this.longitude = lng;
        this.qiblaDegree = (float) calculateQibla(lat, lng);
        prefs.edit().putFloat("last_lat", (float) lat).putFloat("last_lng", (float) lng).apply();
        updateNextPrayerCache();
        displayOfflinePrayerTimes(lat, lng);
        updateCityName(lat, lng);
        updateHijriDate(); // جراحة: تحديث التاريخ الهجري عند تحديث الموقع
        startCountdownTimer();
    }

    private double calculateQibla(double lat, double lon) {
        double kaabaLat = Math.toRadians(21.4225), kaabaLon = Math.toRadians(39.8262);
        double myLat = Math.toRadians(lat), myLon = Math.toRadians(lon);
        double y = Math.sin(kaabaLon - myLon), x = Math.cos(myLat) * Math.tan(kaabaLat) - Math.sin(myLat) * Math.cos(kaabaLon - myLon);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }

    private void updateCityName(double lat, double lng) {
        executorService.execute(() -> {
            try {
                Geocoder geocoder = new Geocoder(this, new Locale("ar"));
                List<Address> addresses = geocoder.getFromLocation(lat, lng, 1);
                if (addresses != null && !addresses.isEmpty()) {
                    String city = addresses.get(0).getLocality(), country = addresses.get(0).getCountryName();
                    String fullName = city != null ? city + "، " + country : country;
                    prefs.edit().putString("last_city_name", fullName).apply();
                    runOnUiThread(() -> tvCity.setText(fullName));
                }
            } catch (Exception ignored) {}
        });
    }

    private void setPrayerItem(View view, String name, String time) {
        if (view == null) return;
        TextView tvName = view.findViewById(R.id.tvPrayerName), tvTime = view.findViewById(R.id.tvPrayerTime);
        if (tvName != null) tvName.setText(name);
        if (tvTime != null) tvTime.setText(time);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (accelerometer != null) sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
        if (magnetometer != null) sensorManager.registerListener(this, magnetometer, SensorManager.SENSOR_DELAY_UI);
        updateHijriDate();
        startCountdownTimer();
        checkAzanRequirements(); // تحقق من المتطلبات عند العودة للنشاط
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(this);
        if (countdownRunnable != null) countdownHandler.removeCallbacks(countdownRunnable);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor == accelerometer) { lowPass(event.values, lastAccelerometer); lastAccelerometerSet = true; }
        else if (event.sensor == magnetometer) { lowPass(event.values, lastMagnetometer); lastMagnetometerSet = true; }
        if (lastAccelerometerSet && lastMagnetometerSet) {
            float[] R = new float[9], orientation = new float[3];
            if (SensorManager.getRotationMatrix(R, null, lastAccelerometer, lastMagnetometer)) {
                SensorManager.getOrientation(R, orientation);
                float azimuthInDegrees = (float) Math.toDegrees(orientation[0]);
                GeomagneticField geoField = new GeomagneticField((float) latitude, (float) longitude, 0, System.currentTimeMillis());
                azimuthInDegrees += geoField.getDeclination();
                azimuthInDegrees = (azimuthInDegrees + 360) % 360;
                applySmoothRotation(ivCompassBase, -azimuthInDegrees);
                applySmoothRotation(ivCompassNeedle, qiblaDegree - azimuthInDegrees);
                checkQiblaAlignment(qiblaDegree - azimuthInDegrees);
            }
        }
    }

    private void checkQiblaAlignment(float needleTarget) {
        float normalizedTarget = (needleTarget + 360) % 360;
        if (normalizedTarget > 355 || normalizedTarget < 5) {
            if (!hasVibrated) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) vibrator.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE));
                else vibrator.vibrate(50);
                hasVibrated = true;
            }
            if (ivKaabaIcon != null) ivKaabaIcon.setVisibility(View.VISIBLE);
        } else {
            hasVibrated = false;
            if (ivKaabaIcon != null) ivKaabaIcon.setVisibility(View.GONE);
        }
    }

    private void lowPass(float[] input, float[] output) {
        for (int i = 0; i < input.length; i++) output[i] = output[i] + 0.15f * (input[i] - output[i]);
    }

    private void applySmoothRotation(ImageView view, float target) {
        float current = view.getRotation();
        float diff = target - current;
        while (diff > 180) diff -= 360;
        while (diff < -180) diff += 360;
        view.setRotation(current + diff * 0.18f);
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
    @Override protected void onDestroy() { executorService.shutdown(); super.onDestroy(); }
}
