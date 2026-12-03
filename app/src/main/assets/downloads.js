/**
 * المنطق البرمجي المطور لشاشة التحميلات - المصحف الكوني
 * تحديث جراحي: إصلاح آلية استلام البيانات، إضافة ميزة الحذف، وضمان المزامنة
 */

window.onload = function() {
    refreshDownloads();
};

window.refreshDownloads = function() {
    var listContainer = document.getElementById('downloads-list');
    if (listContainer) {
        listContainer.innerHTML = '<div style="text-align:center; padding:100px; opacity:0.6;"><span class="material-symbols-rounded rotating" style="font-size:48px; color:#E8C172;">sync</span><p>جاري تحديث قائمة التحميلات...</p></div>';
    }

    var bridge = window.AndroidBridge || (window.parent && window.parent.AndroidBridge);
    if (bridge && typeof bridge.getDetailedDownloads === 'function') {
        bridge.getDetailedDownloads();
    }

    setTimeout(function() {
        var container = document.getElementById('downloads-list');
        if (container && container.innerText.includes("جاري")) {
            showEmptyState();
        }
    }, 3500);
};

window.onDetailedDownloadsReceived = function(b64) {
    var listContainer = document.getElementById('downloads-list');
    if (!listContainer) return;

    try {
        if (!b64 || b64 === "") { showEmptyState(); return; }

        var decoder = window.decodeSafeData || (window.parent && window.parent.decodeSafeData);
        var jsonStr = decoder ? decoder(b64) : atob(b64);
        var downloads = JSON.parse(jsonStr);

        if (downloads && Array.isArray(downloads) && downloads.length > 0) {
            var html = '';
            downloads.sort(function(a, b) { return a.surahId - b.surahId; }).forEach(function(item) {
                // تعليق جراحي: تحسين جلب اسم السورة من الثوابت العالمية لضمان الدقة
                var sName = (window.surahNames && window.surahNames[item.surahId]) || (window.parent && window.parent.surahNames && window.parent.surahNames[item.surahId]) || ("سورة " + item.surahId);
                var rName = item.reciterName || "القارئ الحالي";

                // تعليق جراحي: تمرير كافة بيانات القارئ لضمان التشغيل الأوفلاين الصحيح عند الضغط على السورة
                html += '<div class="download-item" onclick="openDownloadedSurah(' + item.surahId + ', \'' + item.reciterId + '\', \'' + rName + '\', \'' + (item.reciterType || '') + '\', \'' + (item.reciterServer || '') + '\')">' +
                        '<div class="dl-info">' +
                        '<div class="dl-title">' + sName + '</div>' +
                        '<div class="dl-meta">بصوت: ' + rName + '</div>' +
                        '</div>' +
                        '<div class="dl-actions">' +
                        // تعليق جراحي: منع انتشار الحدث عند الضغط على الحذف لتجنب فتح السورة بالخطأ
                        '<span class="material-symbols-rounded delete-btn" onclick="event.stopPropagation(); deleteSurah(' + item.surahId + ', \'' + sName + '\')">delete</span>' +
                        '<span class="material-symbols-rounded check-icon">check_circle</span>' +
                        '</div>' +
                        '</div>';
            });
            listContainer.innerHTML = html;
        } else {
            showEmptyState();
        }
    } catch(e) {
        console.error("Detailed downloads error:", e);
        showEmptyState();
    }
};

window.deleteSurah = function(id, name) {
    if (confirm("هل أنت متأكد من حذف سورة " + name + " من التحميلات؟")) {
        var bridge = window.AndroidBridge || (window.parent && window.parent.AndroidBridge);
        if (bridge && typeof bridge.deleteSurah === 'function') {
            bridge.deleteSurah(id);
            // سيقوم النظام باستدعاء تحديث UI تلقائياً بعد الحذف
        }
    }
};

function showEmptyState() {
    var listContainer = document.getElementById('downloads-list');
    if (!listContainer) return;
    listContainer.innerHTML = '<div class="empty-state">' +
        '<span class="material-symbols-rounded" style="font-size: 70px; margin-bottom: 20px; color:#A8B4C7;">cloud_off</span>' +
        '<p style="font-size:1.1rem;">لا توجد سور محملة حالياً</p>' +
        '<button onclick="window.parent.loadPage(\'surah_list\')" class="btn-empty-action">انتقل للفهرس للتحميل</button>' +
        '</div>';
}

window.openDownloadedSurah = function(surahId, reciterId, reciterName, reciterType, reciterServer) {
    var bridge = window.AndroidBridge || (window.parent && window.parent.AndroidBridge);
    if (bridge && typeof bridge.setReciter === 'function') {
        // تعليق جراحي: ضبط بيانات القارئ المختارة لضمان سحب الملفات الصوتية من الذاكرة المحلية فوراً
        bridge.setReciter(reciterId, reciterName, reciterType || 'ayah', reciterServer || '');
        if (window.parent && window.parent.loadPage) {
            window.parent.loadPage('reading', {surah: surahId});
        }
    }
};

window.goBack = function() {
    if (window.parent && window.parent.loadPage) {
        window.parent.loadPage('home');
    } else {
        window.history.back();
    }
};
