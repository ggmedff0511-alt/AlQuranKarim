/**
 * المحرك البرمجي للمصحف الكوني - نسخة المزامنة فائقة الدقة
 */
var API_URL = "https://api.quran.com/api/v4";

var getQueryParam = function(name) {
    var match = RegExp('[?&]' + name + '=([^&]*)').exec(window.location.search);
    return match && decodeURIComponent(match[1].replace(/\+/g, ' '));
};

window.currentId = parseInt(getQueryParam('surah')) || 0;
window.followAudio = true;
window.currentAyah = 1;
window.isFetching = false;

window.toArDigits = function(n) {
    if (n === null || n === undefined) return "٠";
    var id = ['٠','١','٢','٣','٤','٥','٦','٧','٨','٩'];
    return String(n).replace(/[0-9]/g, function(w) { return id[parseInt(w)]; });
};

/**
 * تعليق جراحي: تحسين آلية التواصل مع النظام (Native)
 * ضمان تسجيل الـ callback في النافذة الرئيسية ليتمكن الـ WebView من مناداته
 */
window.callNative = function(method, a1, a2, a3, a4) {
    var bridge = window.AndroidBridge || (window.parent && window.parent.AndroidBridge);
    if (!bridge || typeof bridge[method] === 'undefined') return null;

    // جراحة: إذا كان هناك callback في الوسيط الثاني أو الثالث، نرفعه للنافذة الأب لضمان وصول الرد
    var callback = null;
    if (typeof a1 === 'string' && a1.toLowerCase().includes('on')) callback = a1;
    if (typeof a2 === 'string' && a2.toLowerCase().includes('on')) callback = a2;

    if (callback && window !== window.top) {
        window.top[callback] = function(data) { window[callback](data); };
    }

    if (typeof a4 !== 'undefined') return bridge[method](a1, a2, a3, a4);
    if (typeof a3 !== 'undefined') return bridge[method](a1, a2, a3);
    if (typeof a2 !== 'undefined') return bridge[method](a1, a2);
    if (typeof a1 !== 'undefined') return bridge[method](a1);
    return bridge[method]();
};

/**
 * جراحة: تحسين محرك فك التشفير ليدعم النصوص العربية والرموز الخاصة بشكل آمن
 */
window.decodeSafeData = function(b64) {
    if (!b64) return "";
    try {
        return decodeURIComponent(escape(atob(b64.trim())));
    } catch(e) {
        try { return atob(b64.trim()); } catch(e2) { return b64; }
    }
};

window.surahNames = ["", "الفاتحة", "البقرة", "آل عمران", "النساء", "المائدة", "الأنعام", "الأعراف", "الأنفال", "التوبة", "يونس", "هود", "يوسف", "الرعد", "إبراهيم", "الحجر", "النحل", "الإسراء", "الكهف", "مريم", "طه", "الأنبياء", "الحج", "المؤمنون", "النور", "الفرقان", "الشعراء", "النمل", "القصص", "العنكبوت", "الروم", "لقمان", "السجدة", "الأحزاب", "سبأ", "فاطر", "يس", "الصافات", "ص", "الزمر", "غافر", "فصلت", "الشورى", "الزخرف", "الدخان", "الجاثية", "الأحقاف", "محمد", "الفتح", "الحجرات", "ق", "الذاريات", "الطور", "النجم", "القمر", "الرحمن", "الواقعة", "الحديد", "المجادلة", "الحشر", "الممتحنة", "الصف", "الجمعة", "المنافقون", "التغابن", "الطلاق", "التحريم", "الملك", "القلم", "الحاقة", "المعارج", "نوح", "الجن", "المزمل", "المدثر", "القيامة", "الإنسان", "المرسلات", "النبأ", "النازعات", "عبس", "التكوير", "الانفطار", "المطففين", "الانشقاق", "البروج", "الطارق", "الأعلى", "الغاشية", "الفجر", "البلد", "الشمس", "الليل", "الضحى", "الشرح", "التين", "العلق", "القدر", "البينة", "الزلزلة", "العاديات", "القارعة", "التكاثر", "العصر", "الهمزة", "الفيل", "قريش", "الماعون", "الكوثر", "الكافرون", "النصر", "المسد", "الإخلاص", "الفلق", "الناس"];

window.renderSurahContents = function(id, isManual) {
    var surahId = parseInt(id); if (isNaN(surahId) || surahId < 1) return;
    window.currentId = surahId; window.isFetching = true;
    if(document.getElementById('mushaf-surah-title')) document.getElementById('mushaf-surah-title').innerText = "سورة " + window.surahNames[surahId];
    var url = API_URL + "/quran/verses/uthmani?chapter_number=" + surahId;
    window.callNative('fetchQuranData', url, 'onQuranDataReceived');
};

window.onQuranDataReceived = function(b64) {
    window.isFetching = false; if (!b64) return;
    try {
        var data = JSON.parse(window.decodeSafeData(b64));
        displayVerses(data.verses);
    } catch(e) {}
};

function displayVerses(verses) {
    var container = document.getElementById('quran-render-content'); if(!container) return;
    var html = '';
    if (window.currentId != 1 && window.currentId != 9) html += '<div class="bismillah-calligraphy">بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ</div>';
    if (verses) {
        for (var i = 0; i < verses.length; i++) {
            var v = verses[i]; var ayahNum = v.verse_key ? parseInt(v.verse_key.split(':')[1]) : i + 1;
            var markHtml = '<div class="ayah-mark-wrap"><div class="ayah-mark-ornament"></div><div class="ayah-mark-num">' + window.toArDigits(ayahNum) + '</div></div>';
            html += '<span class="verse-item" id="v-' + window.currentId + ':' + ayahNum + '" onclick="handleVerseClick(\'' + window.currentId + ':' + ayahNum + '\')">' + v.text_uthmani + ' ' + markHtml + '</span> ';
        }
    }
    container.innerHTML = html;
}
