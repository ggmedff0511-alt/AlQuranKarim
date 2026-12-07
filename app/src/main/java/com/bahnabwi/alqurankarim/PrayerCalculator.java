package com.bahnabwi.alqurankarim;

import com.batoulapps.adhan.CalculationMethod;
import com.batoulapps.adhan.CalculationParameters;
import com.batoulapps.adhan.Coordinates;
import com.batoulapps.adhan.Madhab;
import com.batoulapps.adhan.Prayer;
import com.batoulapps.adhan.PrayerTimes;
import com.batoulapps.adhan.data.DateComponents;
import java.util.Calendar;
import java.util.Date;

public class PrayerCalculator {

    public static PrayerTimes getTimes(double lat, double lng) {
        return getTimes(lat, lng, new Date());
    }

    public static PrayerTimes getTimes(double lat, double lng, Date date) {
        Coordinates coordinates = new Coordinates(lat, lng);
        DateComponents dateComponents = DateComponents.from(date);
        
        // استخدام الطريقة المصرية بشكل افتراضي، وهي دقيقة لمعظم المنطقة العربية
        CalculationParameters parameters = CalculationMethod.EGYPTIAN.getParameters();
        parameters.madhab = Madhab.SHAFI;

        return new PrayerTimes(coordinates, dateComponents, parameters);
    }

    public static long getNextPrayerTimeMillis(double lat, double lng) {
        PrayerTimes today = getTimes(lat, lng);
        Date now = new Date();
        
        Prayer[] prayers = {Prayer.FAJR, Prayer.SUNRISE, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA};
        for (Prayer p : prayers) {
            Date time = today.timeForPrayer(p);
            if (time != null && time.after(now)) return time.getTime();
        }

        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, 1);
        PrayerTimes tomorrow = getTimes(lat, lng, cal.getTime());
        Date fajrTomorrow = tomorrow.timeForPrayer(Prayer.FAJR);
        return fajrTomorrow != null ? fajrTomorrow.getTime() : 0;
    }
    
    public static String getPrayerName(long millis, double lat, double lng) {
        if (millis == 0) return "الصلاة";
        PrayerTimes times = getTimes(lat, lng, new Date(millis));
        
        // جراحة: توسيع نطاق البحث (Tolerance) لـ 6 دقائق لضمان التعرف على الصلاة حتى في التنبيهات المسبقة
        long tol = 6 * 60 * 1000; 
        
        if (times.timeForPrayer(Prayer.FAJR) != null && Math.abs(times.timeForPrayer(Prayer.FAJR).getTime() - millis) < tol) return "الفجر";
        if (times.timeForPrayer(Prayer.SUNRISE) != null && Math.abs(times.timeForPrayer(Prayer.SUNRISE).getTime() - millis) < tol) return "الشروق";
        if (times.timeForPrayer(Prayer.DHUHR) != null && Math.abs(times.timeForPrayer(Prayer.DHUHR).getTime() - millis) < tol) return "الظهر";
        if (times.timeForPrayer(Prayer.ASR) != null && Math.abs(times.timeForPrayer(Prayer.ASR).getTime() - millis) < tol) return "العصر";
        if (times.timeForPrayer(Prayer.MAGHRIB) != null && Math.abs(times.timeForPrayer(Prayer.MAGHRIB).getTime() - millis) < tol) return "المغرب";
        if (times.timeForPrayer(Prayer.ISHA) != null && Math.abs(times.timeForPrayer(Prayer.ISHA).getTime() - millis) < tol) return "العشاء";
        
        return "الصلاة";
    }

    public static String getPrayerKey(long millis, double lat, double lng) {
        if (millis == 0) return "fajr";
        PrayerTimes times = getTimes(lat, lng, new Date(millis));
        long tol = 60000;
        if (times.timeForPrayer(Prayer.FAJR) != null && Math.abs(times.timeForPrayer(Prayer.FAJR).getTime() - millis) < tol) return "fajr";
        if (times.timeForPrayer(Prayer.SUNRISE) != null && Math.abs(times.timeForPrayer(Prayer.SUNRISE).getTime() - millis) < tol) return "shurooq";
        if (times.timeForPrayer(Prayer.DHUHR) != null && Math.abs(times.timeForPrayer(Prayer.DHUHR).getTime() - millis) < tol) return "dhuhr";
        if (times.timeForPrayer(Prayer.ASR) != null && Math.abs(times.timeForPrayer(Prayer.ASR).getTime() - millis) < tol) return "asr";
        if (times.timeForPrayer(Prayer.MAGHRIB) != null && Math.abs(times.timeForPrayer(Prayer.MAGHRIB).getTime() - millis) < tol) return "maghrib";
        if (times.timeForPrayer(Prayer.ISHA) != null && Math.abs(times.timeForPrayer(Prayer.ISHA).getTime() - millis) < tol) return "isha";
        return "fajr";
    }
}
