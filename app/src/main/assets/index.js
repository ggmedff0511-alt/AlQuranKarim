/**
 * المحرك الرئيسي لإدارة الصفحات والمزامنة
 */
window.onAudioUpdate = function(status, surah, ayah, repeat, reciterName, progress) {
    // تمرير التحديث إلى الصفحة الداخلية (iframe) إذا كانت هي شاشة القراءة
    const contentFrame = document.getElementById('content-frame');
    if (contentFrame && contentFrame.contentWindow && contentFrame.contentWindow.onAudioUpdate) {
        contentFrame.contentWindow.onAudioUpdate(status, surah, ayah, repeat, reciterName, progress);
    }
};

/**
 * تعليق جراحي: إضافة موجه (Forwarder) للنتائج القادمة من النظام
 * لضمان وصول البيانات للصفحات المحملة داخل الـ iframe مثل شاشة التحميلات والفهرس
 */
window.onDetailedDownloadsReceived = function(data) {
    const frame = document.getElementById('content-frame');
    if (frame && frame.contentWindow && frame.contentWindow.onDetailedDownloadsReceived) {
        frame.contentWindow.onDetailedDownloadsReceived(data);
    }
};

window.onDownloadedSurahsReceived = function(data) {
    const frame = document.getElementById('content-frame');
    if (frame && frame.contentWindow && frame.contentWindow.onDownloadedSurahsReceived) {
        frame.contentWindow.onDownloadedSurahsReceived(data);
    }
};

window.onLastRead = function(data) {
    const frame = document.getElementById('content-frame');
    if (frame && frame.contentWindow && frame.contentWindow.onLastRead) {
        frame.contentWindow.onLastRead(data);
    }
};

window.onQuranDataReceived = function(data) {
    const frame = document.getElementById('content-frame');
    if (frame && frame.contentWindow && frame.contentWindow.onQuranDataReceived) {
        frame.contentWindow.onQuranDataReceived(data);
    }
};

window.loadPage = function(pageName, params) {
    const frame = document.getElementById('content-frame');
    if (frame) {
        let url = pageName + '.html';
        if (params) {
            let p = new URLSearchParams(params).toString();
            url += '?' + p;
        }
        frame.src = url;
    }
};
