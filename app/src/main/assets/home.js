/**
 * المنطق البرمجي للشاشة الرئيسية - المصحف الكوني
 * فحص شاشة اقراء: تحسين استقرار الدوال ومنع الانهيار عند فقدان العناصر
 */

let currentLastSurah = 1;
let currentLastAyah = 1;

window.onLastRead = function(b64) {
    try {
        if (!b64 || !window.parent || !window.parent.decodeSafeData) return;
        const data = JSON.parse(window.parent.decodeSafeData(b64));
        currentLastSurah = data.surah || 1;
        currentLastAyah = data.ayah || 1;
        const surahEl = document.getElementById('last-surah-name');
        const ayahEl = document.getElementById('last-ayah-info');
        if (surahEl) surahEl.innerText = "سورة " + (window.parent.surahNames ? window.parent.surahNames[currentLastSurah] : currentLastSurah);
        if (ayahEl) ayahEl.innerText = "الآية " + (window.parent.toAr ? window.parent.toAr(currentLastAyah) : currentLastAyah);
    } catch(e) { console.error("LastRead Error", e); }
};

/**
 * تعليق جراحي: فتح آخر سورة وآية تم قراءتها فعلياً عند الضغط على كارت آخر ما قرأت
 */
function openLastRead() {
    if (window.parent && window.parent.loadPage) {
        window.parent.loadPage('reading', { surah: currentLastSurah, ayah: currentLastAyah });
    }
}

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
