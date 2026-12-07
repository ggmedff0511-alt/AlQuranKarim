/**
 * المنطق البرمجي لشاشة مواقيت الصلاة والقبلة - المصحف الكوني
 * تحديث جراحي: إصلاح جسر التواصل لضمان ظهور البيانات والمؤقت حقيقياً عبر فك تشفير البيانات.
 */

window.goBack = () => {
    if (window.parent && window.parent.loadPage) {
        window.parent.loadPage('home');
    } else {
        window.history.back();
    }
};

function refreshData() {
    // تعديل جراحي: استخدام callNative المتاحة في النطاق الحالي (عبر script.js)
    if (typeof callNative === 'function') {
        callNative('requestLocationUpdate');
        callNative('getPrayerTimes', 'onPrayerTimesLoaded');
        // توحيد الاسم مع الجسر المعتمد في quran_ui.js
        callNative('getHijriDate', 'onHijriDateReceived');
    }
}

/** وظيفة الانتقال للواجهة الأصلية عبر الجسر المطور */
window.openNativePrayer = function() {
    if (typeof callNative === 'function') {
        callNative('openPrayerTimesNative');
    }
};

/** ميزة تجربة صوت الأذان يدوياً */
window.testAzanSound = function() {
    if (typeof callNative === 'function') {
        callNative('playAzanSound');
        callNative('showToast', 'جاري تجربة صوت الأذان الحقيقي...');
    }
};

function createTicks() {
    const container = document.getElementById('ticks-container');
    if(!container) return;
    container.innerHTML = '';
    for(let i=0; i<360; i+=30) {
        const tick = document.createElement('div');
        tick.className = 'tick' + (i % 90 === 0 ? ' major' : '');
        tick.style.transform = `translateX(-50%) rotate(${i}deg)`;
        container.appendChild(tick);
    }
}

window.onload = () => {
    createTicks();
    refreshData();
    if (typeof callNative === 'function') {
        callNative('startQiblaUpdate');
        callNative('getHijriDate', 'onHijriDateReceived');
    }
};

window.onbeforeunload = () => {
    if (typeof callNative === 'function') callNative('stopQiblaUpdate');
};

/**
 * دالة استقبال المواقيت - تم التعديل جراحياً لفك تشفير Base64 قبل المعالجة
 */
window.onPrayerTimesLoaded = (json) => {
    try {
        // جراحة: فك تشفير البيانات إذا كانت مرسلة بصيغة Base64 من النظام
        const decoded = (typeof json === 'string' && !json.startsWith('{')) ? decodeSafeData(json) : json;
        const data = (typeof decoded === 'string') ? JSON.parse(decoded) : decoded;

        if (!data) return;

        // تحديث أوقات الصلاة في الشبكة
        const keys = ['fajr', 'shurooq', 'dhuhr', 'asr', 'maghrib', 'isha'];
        keys.forEach(k => {
            const el = document.getElementById('time-' + k);
            if(el) el.innerText = data[k] || "--:--";
        });

        // تحديث عنوان الصلاة القادمة
        if(data.next) document.getElementById('next-prayer-title').innerText = "صلاة " + data.next;

        // تحديث اسم المدينة المكتشفة حقيقياً
        const cityEl = document.getElementById('city-text');
        if (cityEl) cityEl.innerText = data.city || 'القاهرة، مصر';

        // تفعيل العداد التنازلي الحقيقي
        azanPlayedForCurrent = false;
        // تعليق جراحي: تمرير اسم الصلاة القادمة للعداد لمنع أذان الشروق
        if (data.countdown !== undefined) {
            startCountdown(data.countdown, data.next);
        }

        // تمييز الصلاة القادمة في الشبكة بصرياً
        document.querySelectorAll('.p-grid-item').forEach(el => el.classList.remove('active'));
        const activeId = 'card-' + (data.activeKey || 'fajr');
        if(document.getElementById(activeId)) document.getElementById(activeId).classList.add('active');

    } catch(e) {
        console.error("Error updating prayer UI", e);
        // محاولة إعادة التحديث في حالة الفشل لضمان عدم بقاء الشاشة فارغة
        setTimeout(refreshData, 3000);
    }
};

/**
 * دالة استقبال التاريخ الهجري الموحدة - تحديث جراحي لفك التشفير
 */
window.onHijriDateReceived = (b64) => {
    const el = document.getElementById('hijri-date-val');
    if (el) {
        // فك تشفير Base64 لضمان ظهور التاريخ بشكل صحيح بدلاً من الرموز
        el.innerText = (typeof b64 === 'string' && b64.length > 15) ? decodeSafeData(b64) : b64;
    }
};

/**
 * تحديث اتجاه القبلة بناءً على مستشعرات الموبايل
 */
window.onQiblaUpdate = (azimuth, needleRotation) => {
    const needle = document.getElementById('main-needle-pointer');
    const ticks = document.getElementById('ticks-container');
    const valEl = document.getElementById('qibla-val-text');

    if (ticks) {
        ticks.style.transform = `rotate(${-azimuth}deg)`;
    }

    if (needle) {
        needle.style.transform = `translateX(-50%) rotate(${needleRotation}deg)`;

        if (Math.abs(needleRotation) <= 3 || Math.abs(needleRotation) >= 357) {
            needle.classList.add('qibla-correct');
            if (valEl) valEl.style.color = "#00FF00";
        } else {
            needle.classList.remove('qibla-correct');
            if (valEl) valEl.style.color = "#E8C172";
        }
    }

    if (valEl) {
        valEl.innerText = Math.round(needleRotation < 0 ? needleRotation + 360 : needleRotation) + "°";
    }
};

let timerInterval;
let azanPlayedForCurrent = false;

function startCountdown(seconds, prayerName) {
    clearInterval(timerInterval);

    // جراحة: معالجة القيم السالبة التي قد تنتج عن أخطاء في توقيت النظام
    let timeLeft = Math.floor(seconds);
    if (timeLeft <= 0) {
        document.getElementById('countdown-timer').innerText = "00:00:00";
        // إذا كان الوقت قد حان، نطلب تحديثاً جديداً للبيانات
        setTimeout(refreshData, 2000);
        return;
    }

    const el = document.getElementById('countdown-timer');

    timerInterval = setInterval(() => {
        if (timeLeft <= 0) {
            el.innerText = "00:00:00";
            // تعليق جراحي: منع تشغيل الأذان إذا كان التوقيت القادم هو الشروق
            if (!azanPlayedForCurrent && prayerName !== "الشروق" && typeof callNative === 'function') {
                callNative('playAzanSound');
                azanPlayedForCurrent = true;
            }
            clearInterval(timerInterval);
            setTimeout(refreshData, 5000);
            return;
        }

        const h = Math.floor(timeLeft / 3600);
        const m = Math.floor((timeLeft % 3600) / 60);
        const s = timeLeft % 60;
        el.innerText = `${String(h).padStart(2,'0')}:${String(m).padStart(2,'0')}:${String(s).padStart(2,'0')}`;

        if (timeLeft < 300) {
            el.classList.add('approaching');
        } else {
            el.classList.remove('approaching');
        }

        timeLeft--;
    }, 1000);
}
