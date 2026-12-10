/**
 * المنطق البرمجي للأربعين النووية - المصحف الكوني
 * تعليق جراحي: توحيد المنطق مع الصحاح ودعم ميزة "التعليقات والملاحظات" الشخصية لكل حديث.
 */

let currentView = 'index';
let lastBookId = null;

window.onload = function() {
    loadIndex();
};

function loadIndex() {
    currentView = 'index';
    const titleEl = document.querySelector('.lib-title');
    if (titleEl) titleEl.innerText = "الأربعون النووية";

    document.getElementById('hadith-container').innerHTML = '<div class="loader-spinner"></div>';
    if (window.parent && window.parent.callNative) {
        window.parent.callNative('getHadiths', 'forty_hadith', 'onHadithsLoaded');
    }
}

window.openChapters = function(bookId, bookTitle) {
    currentView = 'reading';
    lastBookId = bookId;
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
        } else {
            data.forEach((h, index) => {
                const noteKey = `note_forty_${h.hadithnumber || index}`;
                const savedNote = localStorage.getItem(noteKey) || "";

                html += `
                    <div class="hadith-card-full">
                        <div class="hadith-header">
                            <span class="hadith-tag">${h.title || 'حديث نبوي'}</span>
                            <div class="hadith-actions">
                                <span class="material-symbols-rounded" onclick="copyHadith('${h.text}')">content_copy</span>
                                <span class="material-symbols-rounded" onclick="shareHadith('${h.text}')">share</span>
                            </div>
                        </div>
                        <div class="hadith-matn">${h.text}</div>
                        <div class="hadith-footer">درجة الحديث: <span class="gold-text">الأربعون النووية</span></div>

                        <div class="hadith-notes-wrap" style="margin-top:15px; padding-top:15px; border-top:1px solid rgba(255,255,255,0.05);">
                            <textarea class="notes-input" style="width:100%; background:rgba(0,0,0,0.2); border:1px solid rgba(217,178,76,0.2); border-radius:12px; padding:10px; color:#fff; font-family:inherit; font-size:0.9rem; outline:none; resize:none;"
                                placeholder="أضف تعليقك أو ملاحظتك هنا..."
                                oninput="saveNote('${noteKey}', this.value)">${savedNote}</textarea>
                        </div>
                    </div>`;
            });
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
