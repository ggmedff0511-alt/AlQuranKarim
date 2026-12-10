/**
 * المنطق البرمجي المطور لصحيح البخاري - المصحف الكوني
 * تعليق جراحي: تم توحيد المنطق ودعم ميزة "التعليقات والملاحظات" الشخصية لكل حديث مع تحسين العرض.
 */

let currentView = 'index';
let lastBookId = null;
let lastBookTitle = "";

window.onload = function() {
    loadIndex();
};

function loadIndex() {
    currentView = 'index';
    const titleEl = document.querySelector('.lib-title');
    if (titleEl) titleEl.innerText = "صحيح البخاري";

    document.getElementById('hadith-container').innerHTML = '<div class="loader-spinner"></div>';
    if (window.parent && window.parent.callNative) {
        window.parent.callNative('getHadiths', 'sahih_bukhari', 'onHadithsLoaded');
    }
}

window.openChapters = function(bookId, bookTitle) {
    currentView = 'reading';
    lastBookId = bookId;
    lastBookTitle = bookTitle;
    document.querySelector('.lib-title').innerText = bookTitle;
    document.getElementById('hadith-container').innerHTML = '<div class="loader-spinner"></div>';
    window.parent.callNative('getHadiths', 'hadiths_' + bookId, 'onHadithsLoaded');
};

window.onHadithsLoaded = function(jsonB64) {
    try {
        const data = JSON.parse(window.parent.decodeSafeData(jsonB64));
        let html = '';

        if (currentView === 'index') {
            data.forEach(item => {
                html += `
                    <div class="chapter-card" onclick="openChapters(${item.id}, '${item.title}')">
                        <div class="chapter-num-box">${window.parent.toAr ? window.parent.toAr(item.id) : item.id}</div>
                        <div class="chapter-info">
                            <span class="chapter-name">${item.title}</span>
                            <span class="chapter-meta">${item.subtitle}</span>
                        </div>
                        <span class="material-symbols-rounded arrow-left">chevron_left</span>
                    </div>`;
            });
        }
        else if (currentView === 'reading') {
            if (!data || data.length === 0) {
                html = '<div style="text-align:center; padding:40px; opacity:0.7;">لم يتم العثور على أحاديث.</div>';
            } else {
                data.forEach((h, index) => {
                    const hNum = h.hadithNumber || index;
                    const noteKey = `note_bukhari_${hNum}`;
                    const savedNote = localStorage.getItem(noteKey) || "";

                    html += `
                        <div class="hadith-card-full">
                            <div class="hadith-header">
                                <span class="hadith-tag">${h.title || 'حديث نبوي'}</span>
                                <div class="hadith-actions">
                                    <span class="material-symbols-rounded" onclick="copyHadith('${h.matn || h.text}')">content_copy</span>
                                    <span class="material-symbols-rounded" onclick="shareHadith('${h.matn || h.text}')">share</span>
                                </div>
                            </div>
                            <div class="hadith-matn">${h.matn || h.text}</div>
                            <div class="hadith-footer">درجة الحديث: <span class="gold-text">صحيح البخاري</span></div>

                            <!-- جراحة: إضافة ميزة التعليقات والملاحظات بتنسيق احترافي -->
                            <div class="hadith-notes-wrap">
                                <div class="notes-label">
                                    <span class="material-symbols-rounded" style="font-size: 1.1rem !important;">edit_note</span>
                                    <span>تعليقاتك وملاحظاتك الشخصية:</span>
                                </div>
                                <textarea class="notes-input" placeholder="اكتب ملاحظة حول هذا الحديث..."
                                    oninput="saveNote('${noteKey}', this.value)">${savedNote}</textarea>
                            </div>
                        </div>`;
                });
            }
        }

        document.getElementById('hadith-container').innerHTML = html;
        window.scrollTo(0, 0);
    } catch(e) {
        document.getElementById('hadith-container').innerHTML = '<p style="text-align:center;">تعذر تحميل البيانات.</p>';
    }
};

window.saveNote = function(key, val) {
    localStorage.setItem(key, val);
};

window.copyHadith = function(text) {
    window.parent.AndroidBridge.showToast("تم نسخ الحديث");
};

window.shareHadith = function(text) {
    window.parent.AndroidBridge.shareText(text);
};

window.goBack = function() {
    if (currentView === 'reading') loadIndex();
    else window.parent.loadPage('library');
};

window.filterChapters = function(query) {
    const cards = document.querySelectorAll('.chapter-card');
    cards.forEach(card => {
        const name = card.querySelector('.chapter-name').innerText;
        card.style.display = name.includes(query) ? 'flex' : 'none';
    });
};
