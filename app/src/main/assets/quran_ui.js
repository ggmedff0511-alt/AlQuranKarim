/**
 * المنطق البرمجي لغلاف التطبيق (Shell) - نسخة الإصلاح الشامل للمزامنة
 */

window.surahNames = ["", "الفاتحة", "البقرة", "آل عمران", "النساء", "المائدة", "الأنعام", "الأعراف", "الأنفال", "التوبة", "يونس", "هود", "يوسف", "الرعد", "إبراهيم", "الحجر", "النحل", "الإسراء", "الكهف", "مريم", "طه", "الأنبياء", "الحج", "المؤمنون", "النور", "الفرقان", "الشعراء", "النمل", "القصص", "العنكبوت", "الروم", "لقمان", "السجدة", "الأحزاب", "سبأ", "فاطر", "يس", "الصافات", "ص", "الزمر", "غافر", "فصلت", "الشورى", "الزخرف", "الدخان", "الجاثية", "الأحقاف", "محمد", "الفتح", "الحجرات", "ق", "الذاريات", "الطور", "النجم", "القمر", "الرحمن", "الواقعة", "الحديد", "المجادلة", "الحشر", "الممتحنة", "الصف", "الجمعة", "المنافقون", "التغابن", "الطلاق", "التحريم", "الملك", "القلم", "الحاقة", "المعارج", "نوح", "الجن", "المزمل", "المدثر", "القيامة", "الإنسان", "المرسلات", "النبأ", "النازعات", "عبس", "التكوير", "الانفطار", "المطففين", "الانشقاق", "البروج", "الطارق", "الأعلى", "الغاشية", "الفجر", "البلد", "الشمس", "الليل", "الضحى", "الشرح", "التين", "العلق", "القدر", "البينة", "الزلزلة", "العاديات", "القارعة", "التكاثر", "العصر", "الهمزة", "الفيل", "قريش", "الماعون", "الكوثر", "الكافرون", "النصر", "المسد", "الإخلاص", "الفلق", "الناس"];

window.toAr = function(n) { return String(n).replace(/\d/g, function(d) { return "٠١٢٣٤٥٦٧٨٩"[d]; }); };

window.decodeSafeData = function(b64) {
    try { return decodeURIComponent(escape(atob(b64))); } catch (e) { try { return atob(b64); } catch(e2) { return b64; } }
};

window.callNative = function(method, a1, a2, a3) {
    if (window.AndroidBridge && typeof window.AndroidBridge[method] !== 'undefined') {
        if (typeof a3 !== 'undefined') return window.AndroidBridge[method](a1, a2, a3);
        if (typeof a2 !== 'undefined') return window.AndroidBridge[method](a1, a2);
        if (typeof a1 !== 'undefined') return window.AndroidBridge[method](a1);
        return window.AndroidBridge[method]();
    }
    return null;
};

/**
 * جراحة: التأكد من تحميل home.html كشاشة رئيسية فور إغلاق الترحيب
 */
window.closeWelcomeScreen = function() {
    var splash = document.getElementById('splash-screen');
    if (window.AndroidBridge && window.AndroidBridge.stopSplashAudio) window.AndroidBridge.stopSplashAudio();
    if (splash) {
        splash.style.opacity = '0';
        setTimeout(function() {
            splash.style.display = 'none';
            // تعليق جراحي: نضمن تحميل الصفحة الرئيسية إذا لم تكن محملة بالفعل
            if (!document.getElementById('page-loader-frame').src.includes('home.html')) {
                window.loadPage('home');
            }
        }, 700);
        if (window.AndroidBridge && window.AndroidBridge.vibrate) window.AndroidBridge.vibrate(30);
    }
};

/**
 * تعليق جراحي: تحديث محرك التنقل لضمان استجابة كافة أيقونات الشاشة الرئيسية (8 أيقونات)
 */
window.loadPage = function(page, params) {
    var frame = document.getElementById('page-loader-frame');
    if (!frame) return;

    var pageName = page;
    if (page === 'index') pageName = 'surah_list';

    var fileName = pageName.endsWith('.html') ? pageName : pageName + ".html";
    var url = fileName + "?v=" + new Date().getTime();

    if (params) {
        for (var key in params) {
            url += "&" + key + "=" + encodeURIComponent(params[key]);
        }
    }

    frame.src = url;

    var nav = document.getElementById('global-nav');
    if (nav) nav.style.display = (pageName === 'reading') ? 'none' : 'flex';

    document.querySelectorAll('.nav-item').forEach(function(el) { el.classList.remove('active'); });
    var navTarget = (pageName === 'reading') ? 'surah_list' : pageName;
    var activeNav = document.getElementById('nav-' + navTarget);
    if (activeNav) activeNav.classList.add('active');
};

/**
 * جراحة: تحسين وظيفة الرجوع لإرجاع قيمة صح/خطأ لتمكين زر الرجوع في أندرويد من معرفة هل تم التراجع أم الخروج
 */
window.goBack = function() {
    var frame = document.getElementById('page-loader-frame');
    if (frame && frame.contentWindow && typeof frame.contentWindow.goBack === 'function') {
        frame.contentWindow.goBack();
        return true;
    }
    var src = frame ? frame.src : '';
    if (src && src.indexOf('home.html') === -1) {
        window.loadPage('home');
        return true;
    }
    return false;
};

window.onload = function() {
    var urlParams = new URLSearchParams(window.location.search);
    window.loadPage(urlParams.get('page') || 'home');
};

function dispatchToFrame(fn) {
    var frame = document.getElementById('page-loader-frame');
    if (frame && frame.contentWindow) {
        var args = Array.prototype.slice.call(arguments, 1);
        if (typeof frame.contentWindow[fn] === 'function') {
            frame.contentWindow[fn].apply(frame.contentWindow, args);
        }
    }
}

window.onAudioUpdate = function(status, surah, ayah, repeat, reciterName, progress) {
    dispatchToFrame('onAudioUpdate', status, surah, ayah, repeat, reciterName, progress);
};

window.onQuranDataReceived = function(d) { dispatchToFrame('onQuranDataReceived', d); };
window.onTafsirReceived = function(d) { dispatchToFrame('onTafsirReceived', d); };
window.syncAyah = function(s, a) { dispatchToFrame('syncAyah', s, a); };
window.onQiblaUpdate = function() {
    var args = Array.prototype.slice.call(arguments);
    args.unshift('onQiblaUpdate');
    dispatchToFrame.apply(null, args);
};
window.onPrayerTimesLoaded = function(d) { dispatchToFrame('onPrayerTimesLoaded', d); };
window.onDailyAyah = function(d) { dispatchToFrame('onDailyAyah', d); };
window.onHijriDateReceived = function(d) { dispatchToFrame('onHijriDateReceived', d); };
window.onRecitersLoaded = function(d) { dispatchToFrame('onRecitersLoaded', d); };
window.onDownloadedSurahsReceived = function(d) { dispatchToFrame('onDownloadedSurahsReceived', d); };
window.onDetailedDownloadsReceived = function(d) { dispatchToFrame('onDetailedDownloadsReceived', d); };
window.onLastRead = function(d) { dispatchToFrame('onLastRead', d); };
window.onHadithsLoaded = function(d) { dispatchToFrame('onHadithsLoaded', d); };
window.onDataLoaded = function(d) { dispatchToFrame('onDataLoaded', d); };
