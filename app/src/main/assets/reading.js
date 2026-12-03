/**
 * نسخة التناغم المطلق (v26.0) - المصحف الكوني
 * تم التحديث لدعم المزامنة الدقيقة عبر الطوابع الزمنية (High-Precision Timestamps).
 */

window.AudioStatus = 'PAUSED';
window._lastProcessedKey = null;
window.followAudio = true;
window._lastClickTime = 0;
window._lastClickKey = null;
window.currentTimestamps = null;

window.onload = function() {
    var urlParams = new URLSearchParams(window.location.search);
    var surah = urlParams.get('surah') || localStorage.getItem('lastSurah') || 1;
    var ayah = urlParams.get('ayah') || localStorage.getItem('lastAyah') || 1;

    window.currentId = parseInt(surah);
    window.currentAyah = parseInt(ayah);
    window.followAudio = true;

    if (typeof renderSurahContents === 'function') {
        renderSurahContents(window.currentId, false);
    }

    // جراحة: طلب الطوابع الزمنية فوراً لضمان دقة التظليل في نمط السورة الكاملة
    var reciterId = localStorage.getItem('q_rec') || "Maher_AlMuaiqly_64kbps";
    window.callNative('fetchTimestamps', window.currentId, reciterId, 'onTimestampsReceived');

    window.callNative('requestAudioStatus');
    window.callNative('getDownloadedSurahs');
    initTafsirDrag();
};

/**
 * دالة استقبال الطوابع الزمنية من النظام
 */
window.onTimestampsReceived = function(b64) {
    try {
        var json = window.decodeSafeData(b64);
        window.currentTimestamps = JSON.parse(json);
        console.log("Timestamps loaded for surah " + window.currentId);
    } catch(e) {
        console.error("Error parsing timestamps", e);
    }
};

/**
 * دالة استقبال تحديثات الصوت - الربط الجراحي مع نبض النظام (Native Pulse Bridge)
 */
window.onAudioUpdate = function(status, surah, ayah, repeat, reciterName, progress) {
    window.AudioStatus = status;
    var sInt = parseInt(surah);
    var aInt = parseInt(ayah);
    var key = sInt + ":" + aInt;

    if (!isNaN(sInt) && sInt > 0 && !isNaN(aInt) && aInt > 0) {
        if (status && /playing|buffering/i.test(status.toString())) {
            window.followAudio = true;
        }

        if (document.getElementById('mushaf-surah-title') && window.surahNames) {
            document.getElementById('mushaf-surah-title').innerText = "سورة " + window.surahNames[sInt];
        }
        if (document.getElementById('mushaf-reciter-name') && reciterName) {
            document.getElementById('mushaf-reciter-name').innerText = "بصوت " + reciterName;
        }

        if (sInt !== window.currentId) {
            window.currentId = sInt;
            window.currentAyah = aInt;
            window._lastProcessedKey = null;
            // طلب طوابع السورة الجديدة
            var reciterId = localStorage.getItem('q_rec') || "Maher_AlMuaiqly_64kbps";
            window.callNative('fetchTimestamps', sInt, reciterId, 'onTimestampsReceived');
            if (typeof renderSurahContents === 'function') renderSurahContents(sInt, false);
        } else {
            window.currentAyah = aInt;
            // التظليل اللحظي (الدقة العالية مفعلة الآن من جانب الأندرويد)
            window.highlightAyah(key, window.followAudio);
            window._lastProcessedKey = key;
        }
    }
    updatePlayerUI(status, repeat, reciterName);
};

window.highlightAyah = function(key, shouldScroll) {
    var el = document.getElementById('v-' + key);
    var viewport = document.querySelector('.mushaf-viewport');

    if(el && viewport) {
        if (!el.classList.contains('active')) {
            var actives = document.querySelectorAll('.verse-item.active');
            for (var i = 0; i < actives.length; i++) actives[i].classList.remove('active');
            el.classList.add('active');
        }

        if (shouldScroll) {
            var viewportRect = viewport.getBoundingClientRect();
            var elRect = el.getBoundingClientRect();
            var relativeTop = elRect.top - viewportRect.top;
            var targetScroll = viewport.scrollTop + relativeTop - (viewport.clientHeight / 2) + (elRect.height / 2);

            if (Math.abs(viewport.scrollTop - targetScroll) > 5) {
                viewport.scrollTo({
                    top: targetScroll,
                    behavior: 'smooth'
                });
            }
        }
        return true;
    }
    return false;
};

window.handleViewportClick = function() {
    var popup = document.getElementById('sleep-timer-popup');
    if (popup) popup.classList.remove('active');
    window.followAudio = true;
};

window.handleVerseClick = function(key) {
    var now = Date.now();
    var delta = now - window._lastClickTime;
    if (delta < 300 && window._lastClickKey === key) {
        var parts = key.split(':');
        window.showTafsir(parts[0], parts[1]);
    } else {
        window._lastProcessedKey = null;
        var p = key.split(':');
        window.currentId = parseInt(p[0]);
        window.currentAyah = parseInt(p[1]);
        window.callNative('playAyah', window.currentId, window.currentAyah);
        window.followAudio = true;
        window.highlightAyah(key, true);
    }
    window._lastClickTime = now;
    window._lastClickKey = key;
};

window.togglePlayAction = function() {
    window.followAudio = true;
    if (window.AudioStatus === 'PLAYING' || window.AudioStatus === 'BUFFERING') {
        window.callNative('togglePlay');
    } else {
        window.callNative('playAyah', window.currentId, window.currentAyah);
    }
};

window.nextAyahAction = function() { window.followAudio = true; window.callNative('nextAyah'); };
window.prevAyahAction = function() { window.followAudio = true; window.callNative('prevAyah'); };

function updatePlayerUI(status, repeat, reciterName) {
    var playBtn = document.getElementById('play-pause-btn');
    if (playBtn) {
        var icon = playBtn.querySelector('.material-symbols-rounded');
        if (icon) icon.innerText = (status && /playing|buffering/i.test(status.toString())) ? 'pause' : 'play_arrow';
    }
    var repeatBtn = document.querySelector('button[onclick*="toggleRepeat"]');
    if (repeatBtn) {
        var rIcon = repeatBtn.querySelector('.material-symbols-rounded');
        if (rIcon) {
            rIcon.innerText = repeat ? 'repeat_one' : 'repeat';
            rIcon.style.color = repeat ? 'var(--gold-main)' : '#FFFFFF';
        }
    }
}

window.toggleUI = function() {
    var player = document.getElementById('audio-player-ui');
    if (player) player.style.display = (player.style.display === 'none') ? 'flex' : 'none';
};

window.toggleBookmark = function() {
    var icon = document.getElementById('bookmark-icon');
    if (icon) {
        if (icon.innerText === 'star') {
            icon.innerText = 'star_outline';
            window.callNative('removeBookmark', window.currentId, window.currentAyah);
        } else {
            icon.innerText = 'star';
            window.callNative('addBookmark', window.currentId, window.currentAyah);
        }
    }
};

window.toggleSleepPopup = function(e) {
    if (e) e.stopPropagation();
    var popup = document.getElementById('sleep-timer-popup');
    if (popup) popup.classList.toggle('active');
};

window.setSleepTimer = function(minutes) {
    window.callNative('setSleepTimer', minutes);
    var popup = document.getElementById('sleep-timer-popup');
    if (popup) popup.classList.remove('active');
};

window.showTafsir = function(s, a) {
    var sheet = document.getElementById('tafsir-bottom-sheet');
    var body = document.getElementById('tafsir-body-text');
    if (body) body.innerHTML = '<div style="text-align:center;padding:20px;"><div class="loader-spinner"></div><p>جاري تحميل التفسير...</p></div>';
    if (sheet) { sheet.classList.add('active'); sheet.style.height = '60vh'; }
    window.callNative('fetchTafsir', parseInt(s), parseInt(a), 'onTafsirReceived');
};

window.onTafsirReceived = function(b64) {
    var body = document.getElementById('tafsir-body-text');
    if (!body || !b64) return;
    try {
        var dataStr = window.decodeSafeData(b64);
        body.innerHTML = '<div style="padding:15px; font-size:1.1rem; line-height:1.6; color:#EEE;">' + (dataStr || "لا يوجد تفسير متاح لهذه الآية حالياً.") + '</div>';
    } catch(e) { body.innerText = "خطأ في تحميل التفسير."; }
};

window.closeTafsir = function() { document.getElementById('tafsir-bottom-sheet').classList.remove('active'); };

function initTafsirDrag() {
    var sheet = document.getElementById('tafsir-bottom-sheet');
    var handle = document.querySelector('.tafsir-handle');
    if (!sheet || !handle) return;
    var isDragging = false, startY, startH;
    handle.addEventListener('touchstart', function(e) {
        isDragging = true; startY = e.touches[0].clientY; startH = sheet.offsetHeight;
        sheet.style.transition = 'none';
    });
    window.addEventListener('touchmove', function(e) {
        if (!isDragging) return;
        var diff = startY - e.touches[0].clientY;
        var newH = startH + diff;
        if (newH > 30) sheet.style.height = newH + 'px';
    });
    window.addEventListener('touchend', function() {
        if (!isDragging) return;
        isDragging = false; sheet.style.transition = 'height 0.4s ease';
        if (sheet.offsetHeight > window.innerHeight * 0.6) sheet.style.height = '92vh';
        else if (sheet.offsetHeight < window.innerHeight * 0.2) window.closeTafsir();
        else sheet.style.height = '60vh';
    });
}

window.downloadCurrentSurah = function() {
    var reciterId = localStorage.getItem('q_rec') || "Maher_AlMuaiqly_64kbps";
    var surahName = window.surahNames[window.currentId] || "السورة";
    window.callNative('downloadSurah', window.currentId, reciterId);
    window.callNative('showToast', 'بدء تحميل ' + surahName);
};

window.onDownloadedSurahsReceived = function(b64) {
    try {
        var json = window.decodeSafeData(b64);
        var downloadedIds = JSON.parse(json);
        var btn = document.getElementById('download-surah-btn');
        if (btn && downloadedIds.indexOf(window.currentId) !== -1) {
            var icon = btn.querySelector('.material-symbols-rounded');
            if (icon) { icon.innerText = 'check_circle'; btn.style.color = 'var(--gold-main)'; }
        }
    } catch(e) { console.error("Error updating download icon", e); }
};
