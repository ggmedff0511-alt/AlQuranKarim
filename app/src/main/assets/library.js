/**
 * المنطق البرمجي المطور لشاشة المكتبة الإسلامية - المصحف الكوني
 * تعليق جراحي: تم تفعيل المزامنة الحقيقية، والبحث المتقدم، وربط الشاشة الأصلية (Native).
 */

window.goBack = () => {
    if (window.parent && window.parent.loadPage) {
        window.parent.loadPage('home');
    } else {
        window.history.back();
    }
};

window.downloadBook = function(bookId, event) {
    if (event) event.stopPropagation();
    const idMap = {
        'sahih_bukhari': 'ara-bukhari',
        'sahih_muslim': 'ara-muslim',
        'sunan_abi_dawood': 'ara-abudawud',
        'jamia_tirmidhi': 'ara-tirmidhi',
        'riyadh_salihin': 'ara-riyadussalihin',
        'forty_hadith': 'ara-nawawi'
    };
    const dbId = idMap[bookId] || bookId;
    const bridge = window.AndroidBridge || window.Android;

    // تعليق جراحي: تفعيل أيقونة التحميل عند النقر واستدعاء الجسر الرقمي وتحديث الواجهة فوراً بمؤشر التحميل
    if (bridge && typeof bridge.downloadHadithBook === 'function') {
        bridge.downloadHadithBook(dbId);
        if (typeof bridge.showToast === 'function') {
            bridge.showToast("جاري بدء التحميل...");
        }
    }

    // تعليق جراحي: تحديث حالة الكارت مباشرة لإظهار مؤشر الدوران فور الضغط على الزر
    const wrapEl = document.getElementById('card-' + bookId);
    const statusEl = document.getElementById('status-' + bookId);
    const actionsEl = document.getElementById('actions-' + bookId);
    if (wrapEl) wrapEl.classList.remove('is-ready');
    if (statusEl) statusEl.innerText = "جاري التحميل والمزامنة...";
    if (actionsEl) actionsEl.innerHTML = `<div class="spinner"></div>`;

    setTimeout(window.checkDownloads, 1000);
};

window.checkDownloads = function() {
    const books = ['sahih_bukhari', 'sahih_muslim', 'sunan_abi_dawood', 'jamia_tirmidhi', 'riyadh_salihin', 'forty_hadith'];
    const idMap = {
        'sahih_bukhari': 'ara-bukhari',
        'sahih_muslim': 'ara-muslim',
        'sunan_abi_dawood': 'ara-abudawud',
        'jamia_tirmidhi': 'ara-tirmidhi',
        'riyadh_salihin': 'ara-riyadussalihin',
        'forty_hadith': 'ara-nawawi'
    };
    const bridge = window.AndroidBridge || window.Android;

    books.forEach(id => {
        const dbId = idMap[id] || id;
        const wrapEl = document.getElementById('card-' + id);
        const statusEl = document.getElementById('status-' + id);
        const actionsEl = document.getElementById('actions-' + id);

        let isDownloaded = false;
        let isDownloading = false;

        // تعليق جراحي: الاستعلام الآمن عبر الجسر لمنع رمي TypeError في حال عدم كمال النواة
        if (bridge) {
            if (typeof bridge.isBookDownloaded === 'function') {
                isDownloaded = bridge.isBookDownloaded(dbId);
            }
            if (typeof bridge.isBookDownloading === 'function') {
                isDownloading = bridge.isBookDownloading(dbId);
            }
        }

        if (isDownloading) {
            if (wrapEl) wrapEl.classList.remove('is-ready');
            if (statusEl) statusEl.innerText = "جاري التحميل والمزامنة...";
            if (actionsEl) actionsEl.innerHTML = `<div class="spinner"></div>`;
        } else if (isDownloaded) {
            if (wrapEl) wrapEl.classList.add('is-ready');
            if (statusEl) statusEl.innerText = "جاهز للقراءة أوفلاين";
            if (actionsEl) {
                actionsEl.innerHTML = `<div class="action-btn-circle btn-delete" onclick="event.stopPropagation(); window.deleteBook('${id}')"><span class="material-symbols-rounded">delete</span></div>`;
            }
        } else {
            if (wrapEl) wrapEl.classList.remove('is-ready');
            if (statusEl) statusEl.innerText = "يتطلب تحميل المحتوى";
            if (actionsEl) {
                actionsEl.innerHTML = `<div class="action-btn-circle btn-download" onclick="window.downloadBook('${id}', event)"><span class="material-symbols-rounded">download_for_offline</span></div>`;
            }
        }
    });
    window.updateStats();
};

window.openBook = function(bookId) {
    const idMap = { 'sahih_bukhari': 'ara-bukhari', 'sahih_muslim': 'ara-muslim', 'sunan_abi_dawood': 'ara-abudawud', 'jamia_tirmidhi': 'ara-tirmidhi', 'riyadh_salihin': 'ara-riyadussalihin', 'forty_hadith': 'ara-nawawi' };
    const dbId = idMap[bookId] || bookId;
    const bookTitle = document.querySelector(`#card-${bookId} .b-name`).innerText;

    if (window.AndroidBridge && typeof window.AndroidBridge.isBookDownloaded === 'function' && window.AndroidBridge.isBookDownloaded(dbId)) {
        if (typeof window.AndroidBridge.openHadithBookNative === 'function') {
            window.AndroidBridge.openHadithBookNative(dbId, bookTitle);
        }
    } else if (window.AndroidBridge && typeof window.AndroidBridge.isBookDownloading === 'function' && window.AndroidBridge.isBookDownloading(dbId)) {
        if (typeof window.AndroidBridge.showToast === 'function') {
            window.AndroidBridge.showToast("يرجى الانتظار حتى اكتمال التحميل");
        }
    } else {
        if (window.AndroidBridge && typeof window.AndroidBridge.showToast === 'function') {
            window.AndroidBridge.showToast("يرجى تحميل الكتاب أولاً");
        }
    }
};

window.deleteBook = function(bookId) {
    const idMap = { 'sahih_bukhari': 'ara-bukhari', 'sahih_muslim': 'ara-muslim', 'sunan_abi_dawood': 'ara-abudawud', 'jamia_tirmidhi': 'ara-tirmidhi', 'riyadh_salihin': 'ara-riyadussalihin', 'forty_hadith': 'ara-nawawi' };
    const dbId = idMap[bookId] || bookId;
    if (window.AndroidBridge && typeof window.AndroidBridge.deleteHadithBook === 'function') {
        window.AndroidBridge.deleteHadithBook(dbId);
        if (typeof window.AndroidBridge.showToast === 'function') {
            window.AndroidBridge.showToast("تم حذف الكتاب");
        }
    }
    setTimeout(window.checkDownloads, 500);
};

window.updateStats = function() {
    if (window.AndroidBridge && typeof window.AndroidBridge.getTotalDownloadedHadiths === 'function') {
        const count = window.AndroidBridge.getTotalDownloadedHadiths();
        const el = document.getElementById('total-hadiths-count');
        if (el) el.innerText = count.toLocaleString('ar-EG') + " حديث نبوي";
    }
};

/**
 * ميزة البحث والفلترة المضافة جراحياً
 */
window.filterBooks = function(query) {
    const cards = document.querySelectorAll('.book-card-h');
    const searchTerm = query.trim().toLowerCase();
    cards.forEach(card => {
        const title = card.querySelector('.b-name').innerText.toLowerCase();
        if (title.includes(searchTerm)) {
            card.style.display = 'flex';
        } else {
            card.style.display = 'none';
        }
    });
};

window.selectTab = function(el, type) {
    document.querySelectorAll('.tab-item').forEach(t => t.classList.remove('active'));
    el.classList.add('active');

    const cards = document.querySelectorAll('.book-card-h');
    cards.forEach(card => {
        if (type === 'all' || card.getAttribute('data-type') === type) {
            card.style.display = 'flex';
        } else {
            card.style.display = 'none';
        }
    });
};

window.onload = function() {
    window.checkDownloads();
    setInterval(window.checkDownloads, 3000);
};
