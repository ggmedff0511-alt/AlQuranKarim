/**
 * المنطق البرمجي للشاشة الرئيسية - المصحف الكوني
 * فحص شاشة اقراء: تحسين استقرار الدوال ومنع الانهيار عند فقدان العناصر
 */

window.onLastRead = function(b64) {
    try {
        if (!b64 || !window.parent || !window.parent.decodeSafeData) return;
        const data = JSON.parse(window.parent.decodeSafeData(b64));
        const surahEl = document.getElementById('last-surah-name');
        const ayahEl = document.getElementById('last-ayah-info');
        if (surahEl) surahEl.innerText = "سورة " + (window.parent.surahNames ? window.parent.surahNames[data.surah] : data.surah);
        if (ayahEl) ayahEl.innerText = "الآية " + (window.parent.toAr ? window.parent.toAr(data.ayah) : data.ayah);
    } catch(e) { console.error("LastRead Error", e); }
};

window.onDailyAyah = function(b64) {
    try {
        if (!b64 || !window.parent || !window.parent.decodeSafeData) return;
        const data = JSON.parse(window.parent.decodeSafeData(b64));
        if(data && data.text) {
            const textEl = document.getElementById('daily-ayah-text');
            const refEl = document.getElementById('daily-ayah-ref');
            if (textEl) textEl.innerText = "﴿ " + data.text + " ﴾";
            if (refEl) refEl.innerText = data.ref;
        }
    } catch(e) { console.error("DailyAyah Error", e); }
};

window.onPrayerTimesLoaded = function(jsonStr) {
    try {
        if (!jsonStr) return;
        const data = JSON.parse(jsonStr);
        const nameEl = document.getElementById('next-prayer-name');
        const timeEl = document.getElementById('next-prayer-time');
        const cityEl = document.getElementById('city-name-display');

        if (nameEl) nameEl.innerText = "صلاة " + data.next;
        if (timeEl) timeEl.innerText = (window.parent && window.parent.toAr ? window.parent.toAr(data[data.activeKey] || "--:--") : (data[data.activeKey] || "--:--"));
        if (cityEl) cityEl.innerText = data.city;
    } catch(e) { console.error("Prayer Update Error", e); }
};

window.onHijriDateReceived = function(dateStr) {
    try {
        const el = document.getElementById('hijri-date-display');
        if (el) el.innerText = dateStr;
    } catch(e) {}
};

window.onload = function() {
    // فحص شاشة اقراء: استدعاء الجسور الأصلية للحصول على البيانات المفقودة فور التحميل
    setTimeout(function() {
        if (window.parent && window.parent.AndroidBridge) {
            const bridge = window.parent.AndroidBridge;
            if (typeof bridge.getLastRead === 'function') bridge.getLastRead();
            if (typeof bridge.getDailyAyah === 'function') bridge.getDailyAyah();
            if (typeof bridge.getPrayerTimes === 'function') bridge.getPrayerTimes('onPrayerTimesLoaded');
            if (typeof bridge.getHijriDate === 'function') bridge.getHijriDate('onHijriDateReceived');
        }
    }, 200);

    checkSleepAzkarVisibility();
};

function checkSleepAzkarVisibility() {
    try {
        var now = new Date();
        var hour = now.getHours();
        var today = now.toDateString();
        var lastShown = localStorage.getItem('last_sleep_azkar_date');
        var wrapper = document.getElementById('sleep-azkar-wrapper');

        if (hour >= 21 && lastShown !== today) {
            if (wrapper) {
                wrapper.style.display = 'block';
                localStorage.setItem('last_sleep_azkar_date', today);
                setTimeout(function() {
                    wrapper.style.display = 'none';
                }, 5000);
            }
        }
    } catch (e) { console.error("Sleep Azkar logic error", e); }
}
