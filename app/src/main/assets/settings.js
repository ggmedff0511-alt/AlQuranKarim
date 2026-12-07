/**
 * settings.js - المنطق البرمجي لشاشة الإعدادات المطور
 * تم التحديث جراحياً لإضافة خيار تنبيهات أذكار الصباح والمساء
 */

window.onload = function() {
    renderSettings();
};

/**
 * تعليق جراحي: بناء واجهة الإعدادات ديناميكياً بناءً على الحالة المخزنة
 */
window.renderSettings = function() {
    const container = document.getElementById('settings-container');
    if (!container) return;

    // تعريف قائمة الإعدادات ومفاتيح التخزين الخاصة بها
    const settingsSchema = [
        {
            group: "التنبيهات والذكر",
            items: [
                { id: "azan_notify", title: "تنبيهات الأذان", desc: "صوت الأذان عند دخول الوقت", icon: "notifications" },
                { id: "azkar_notify", title: "تنبيهات الأذكار", desc: "تذكير بأذكار الصباح والمساء", icon: "auto_stories" },
                { id: "daily_ayah_notify", title: "تنبيه آية اليوم", desc: "يظهر كل يوم الساعة ٩ مساءً", icon: "menu_book" },
                { id: "salat_nabi_notify", title: "تذكير الصلاة على النبي", desc: "تنبيه صوتي دوري", icon: "favorite" }
            ]
        },
        {
            group: "",
            items: [
                { id: "salat_nabi_sound", title: "صوت التذكير الحالي", type: "select", icon: "person_pin", options: [
                    { val: "salli_ala_mohammad", text: "صل على محمد" },
                    { val: "salat_maher", text: "اللهم صل على محمد (ماهر)" },
                    { val: "in_allah_yasser", text: "إن الله وملائكته يصلون (ياسر)" }
                ]}
            ]
        },
        {
            group: "تفضيلات الواجهة",
            items: [
                { id: "splash_audio_notify", title: "صوت البداية", desc: "تشغيل آية قرآنية عند فتح التطبيق", icon: "volume_up" }
            ]
        }
    ];

    let html = '';
    settingsSchema.forEach(group => {
        if (group.group) {
            html += `<div class="settings-group-label">${group.group}</div>`;
        }

        group.items.forEach(item => {
            // جراحة: التأكد من القيمة الافتراضية true للأذكار والأذان
            let storedValue = localStorage.getItem(item.id);
            if (storedValue === null) {
                storedValue = 'true';
                localStorage.setItem(item.id, 'true');
            }
            const isChecked = storedValue === 'true';
            const selectedVal = localStorage.getItem(item.id) || (item.options ? item.options[0].val : '');

            html += `<div class="setting-card">
                <div class="setting-info">
                    <span class="material-symbols-rounded setting-icon-box">${item.icon}</span>
                    <div class="setting-texts">
                        <div class="setting-title">${item.title}</div>
                        ${item.desc ? `<div class="setting-desc">${item.desc}</div>` : ''}
                        ${item.type === 'select' ? `
                            <select class="setting-select-box" onchange="updateSelectSetting('${item.id}', this.value)">
                                ${item.options.map(opt => `<option value="${opt.val}" ${opt.val === selectedVal ? 'selected' : ''}>${opt.text}</option>`).join('')}
                            </select>
                        ` : ''}
                    </div>
                </div>
                ${item.type !== 'select' ? `
                <label class="m3-switch">
                    <input type="checkbox" id="${item.id}" ${isChecked ? 'checked' : ''} onchange="toggleSettingAction('${item.id}', this.checked)">
                    <span class="m3-slider"></span>
                </label>
                ` : ''}
            </div>`;
        });
    });

    container.innerHTML = html;
};

/**
 * تعليق جراحي: تحديث الإعدادات في التخزين المحلي والنظام الأصلي (أندرويد)
 */
window.toggleSettingAction = function(id, isChecked) {
    localStorage.setItem(id, isChecked);
    if (window.callNative) {
        window.callNative('onSettingChanged', id, isChecked);
        // عند تغيير حالة تنبيهات الأذكار، نحتاج لإعادة جدولة المنبهات في أندرويد
        if (id === 'azkar_notify' || id === 'azan_notify') {
             window.callNative('requestAudioStatus'); // وسيلة غير مباشرة لتحفيز التحديث أو يمكن استخدام أي واجهة متاحة
        }
        window.callNative('vibrate', 30);
    }
};

window.updateSelectSetting = function(id, value) {
    localStorage.setItem(id, value);
    if (window.callNative) {
        window.callNative('onSettingChanged', id, value);
        if (id === 'salat_nabi_sound') {
            window.callNative('playSalatSoundSample', value);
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
