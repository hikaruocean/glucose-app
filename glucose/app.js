'use strict';

const MEALS = [
    { key: 'fasting', label: '起床空腹', emoji: '🌤️' },
    { key: 'breakfast', label: '早餐', emoji: '🌅' },
    { key: 'lunch', label: '中餐', emoji: '☀️' },
    { key: 'dinner', label: '晚餐', emoji: '🌙' },
];
const MEAL_MAP = Object.fromEntries(MEALS.map(m => [m.key, m]));
const MAX_PHOTOS = Number(document.body.dataset.maxPhotos) || 10;
const WEEKDAYS = ['日', '一', '二', '三', '四', '五', '六'];

const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));

function esc(value) {
    return String(value ?? '').replace(/[&<>"']/g, ch => ({
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#39;',
    }[ch]));
}

function mealLabel(key) {
    return MEAL_MAP[key]?.label || '';
}

function timeWord(key) {
    return key === 'fasting' ? '起床' : '用餐';
}

function formatDateLabel(date) {
    if (!date) return '';
    const [y, m, d] = date.split('-').map(Number);
    if (!y || !m || !d) return date;
    const dt = new Date(y, m - 1, d);
    return `${m}/${d}（${WEEKDAYS[dt.getDay()]}）`;
}

function formatShortDateTime(value) {
    if (!value) return '';
    return `${value.slice(5, 7)}/${value.slice(8, 10)} ${value.slice(11, 16)}`;
}

function formatShortDate(value) {
    if (!value) return '';
    return `${value.slice(5, 7)}/${value.slice(8, 10)}`;
}

function formatTime(value) {
    return value ? value.slice(11, 16) : '';
}

function timingLabel(type) {
    if (type === 'fasting') return '空腹';
    if (type === '1h') return '餐後1小時';
    if (type === '2h') return '餐後2小時';
    return '';
}

function timingBadge(type) {
    if (type === 'fasting') return '空腹';
    if (type === '1h') return '1h';
    if (type === '2h') return '2h';
    return '';
}

function getReadings(record, mealKey = '') {
    if (!record) return [];
    if (Array.isArray(record.readings) && record.readings.length) return record.readings;
    const meal = mealKey || record.meal || '';
    const out = [];
    if (meal === 'fasting') {
        if (record.glucose != null) {
            out.push({ type: 'fasting', glucose: record.glucose, measurement_time: record.measurement_time || null });
        }
        return out;
    }
    if (record.glucose_1h != null) {
        out.push({ type: '1h', glucose: record.glucose_1h, measurement_time: record.measurement_time_1h || null });
    } else if (record.glucose_2h == null && record.glucose != null) {
        // 舊格式資料一律歸類為餐後 1 小時。
        out.push({ type: '1h', glucose: record.glucose, measurement_time: record.measurement_time || null });
    }
    if (record.glucose_2h != null) {
        out.push({ type: '2h', glucose: record.glucose_2h, measurement_time: record.measurement_time_2h || null });
    }
    return out;
}

function readingsSummary(record, mealKey = '') {
    return getReadings(record, mealKey)
        .map(reading => `${timingLabel(reading.type)} ${reading.glucose} mg/dL`)
        .join('、');
}

function parseServerTime(value) {
    if (!value) return NaN;
    return new Date(String(value).replace(' ', 'T')).getTime();
}

function suggestTiming(mealTime) {
    const base = parseServerTime(mealTime);
    if (!Number.isFinite(base)) return '1h';
    const elapsedMinutes = (Date.now() - base) / 60000;
    return elapsedMinutes >= 90 ? '2h' : '1h';
}

function intervalCompact(mealTime, measureTime) {
    const a = parseServerTime(mealTime);
    const b = parseServerTime(measureTime);
    if (!Number.isFinite(a) || !Number.isFinite(b) || b < a) return '';
    const minutes = Math.floor((b - a) / 60000);
    if (minutes < 1) return '不到1分';
    const h = Math.floor(minutes / 60);
    const m = minutes % 60;
    if (h > 0) return `${h}h${m > 0 ? String(m).padStart(2, '0') + 'm' : ''}`;
    return `${m}m`;
}

const REMINDER_OFFSETS = [60, 120];

function futureReminderOffsets(mealTime) {
    if (!mealTime) return [];
    const base = new Date(String(mealTime).replace(' ', 'T')).getTime();
    if (!Number.isFinite(base)) return [];
    const now = Date.now();
    return REMINDER_OFFSETS.filter(minutes => base + minutes * 60000 > now + 60000);
}

function reminderBlockHtml(ownerId, mealTime, mealKey) {
    if (mealKey === 'fasting') return '';
    const offsets = futureReminderOffsets(mealTime);
    if (!ownerId || offsets.length === 0) return '';
    const label = mealLabel(mealKey);
    const buttons = offsets.map(minutes => `
        <a class="reminder-link" href="reminder.php?id=${encodeURIComponent(ownerId)}&amp;min=${minutes}">${minutes / 60} 小時後</a>`).join('');
    return `
        <div class="reminder-box">
            <div class="reminder-title">⏰ 提醒量血糖</div>
            <p class="reminder-sub">${label ? `${esc(label)}用餐` : '用餐'} ${esc(formatShortDateTime(mealTime))} 起算，加入行事曆後手機會在時間到時提醒你。</p>
            <div class="reminder-actions">${buttons}</div>
            <p class="reminder-note">iPhone 直接開啟行事曆；Android 下載後點一下檔案加入。</p>
        </div>`;
}

function nowLocalInput() {
    const d = new Date();
    const pad = n => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

function serverToInput(value) {
    return value ? `${value.slice(0, 10)}T${value.slice(11, 16)}` : nowLocalInput();
}

let toastTimer = null;
function showToast(message, type = '') {
    const el = $('#toast');
    if (!el) return;
    el.textContent = message;
    el.classList.toggle('is-error', type === 'error');
    el.classList.add('is-show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove('is-show'), 3200);
}

async function api(action, payload) {
    const options = {
        method: payload === undefined ? 'GET' : 'POST',
        cache: 'no-store',
        headers: { Accept: 'application/json' },
    };
    if (payload !== undefined) {
        options.headers['Content-Type'] = 'application/json';
        options.body = JSON.stringify(payload);
    }
    let response;
    try {
        response = await fetch(`api.php?action=${encodeURIComponent(action)}`, options);
    } catch (error) {
        throw new Error('連線失敗，請確認網路後再試');
    }
    let json = null;
    try {
        json = await response.json();
    } catch (error) {
        if (response.status === 413) {
            throw new Error('照片太大，伺服器拒絕接收');
        }
        throw new Error('伺服器回應格式錯誤，請重新整理');
    }
    if (!response.ok || !json.ok) {
        const err = new Error(json.error || '操作失敗，請再試一次');
        err.code = json.code || '';
        err.data = json;
        err.status = response.status;
        throw err;
    }
    return json;
}

/* ---------------- Lightbox ---------------- */

const lightbox = {
    el: null,
    img: null,
    caption: null,
    dots: null,
    prev: null,
    next: null,
    images: [],
    index: 0,
    title: '',
};

function initLightbox() {
    lightbox.el = $('#lightbox');
    if (!lightbox.el) return;
    lightbox.img = $('#lightbox-img');
    lightbox.caption = $('#lightbox-caption');
    lightbox.dots = $('#lightbox-dots');
    lightbox.prev = $('#lightbox-prev');
    lightbox.next = $('#lightbox-next');

    $('#lightbox-close').addEventListener('click', closeLightbox);
    lightbox.prev.addEventListener('click', () => moveLightbox(-1));
    lightbox.next.addEventListener('click', () => moveLightbox(1));
    lightbox.el.addEventListener('click', event => {
        if (event.target === lightbox.el) closeLightbox();
    });
    lightbox.el.addEventListener('close', () => {
        document.body.classList.remove('no-scroll');
        lightbox.img.removeAttribute('src');
    });
    lightbox.el.addEventListener('keydown', event => {
        if (event.key === 'ArrowLeft') {
            event.preventDefault();
            moveLightbox(-1);
        } else if (event.key === 'ArrowRight') {
            event.preventDefault();
            moveLightbox(1);
        }
    });
}

function openLightbox(images, index = 0, title = '') {
    if (!lightbox.el || !Array.isArray(images) || images.length === 0) return;
    lightbox.images = images;
    lightbox.index = Math.max(0, Math.min(index, images.length - 1));
    lightbox.title = title;
    renderLightbox();
    if (!lightbox.el.open) {
        lightbox.el.showModal();
        document.body.classList.add('no-scroll');
    }
}

function renderLightbox() {
    const current = lightbox.images[lightbox.index];
    if (!current) return;
    lightbox.img.src = current.full_url || current;
    const counter = lightbox.images.length > 1 ? ` · ${lightbox.index + 1}/${lightbox.images.length}` : '';
    lightbox.caption.textContent = `${lightbox.title}${counter}`;
    lightbox.prev.hidden = lightbox.images.length < 2;
    lightbox.next.hidden = lightbox.images.length < 2;
    lightbox.dots.innerHTML = lightbox.images.length > 1
        ? lightbox.images.map((_, i) => `<i class="${i === lightbox.index ? 'is-active' : ''}"></i>`).join('')
        : '';
}

function moveLightbox(step) {
    if (lightbox.images.length < 2) return;
    lightbox.index = (lightbox.index + step + lightbox.images.length) % lightbox.images.length;
    renderLightbox();
}

function closeLightbox() {
    if (lightbox.el?.open) lightbox.el.close();
}

/* ---------------- Photo compression / upload ---------------- */

async function decodeImage(file) {
    if (window.createImageBitmap) {
        try {
            const bitmap = await createImageBitmap(file, { imageOrientation: 'from-image' });
            return {
                source: bitmap,
                width: bitmap.width,
                height: bitmap.height,
                close: () => bitmap.close?.(),
            };
        } catch (error) {
            /* fall through to <img> */
        }
    }
    const url = URL.createObjectURL(file);
    try {
        const img = await new Promise((resolve, reject) => {
            const image = new Image();
            image.onload = () => resolve(image);
            image.onerror = () => reject(new Error('無法讀取這張照片，若是 iPhone 的 HEIC，請把相機格式改成「最相容」再拍。'));
            image.src = url;
        });
        return {
            source: img,
            width: img.naturalWidth,
            height: img.naturalHeight,
            close: () => URL.revokeObjectURL(url),
        };
    } catch (error) {
        URL.revokeObjectURL(url);
        throw error;
    }
}

async function renderJpeg(image, maxDimension, quality) {
    const scale = Math.min(1, maxDimension / Math.max(image.width, image.height));
    const width = Math.max(1, Math.round(image.width * scale));
    const height = Math.max(1, Math.round(image.height * scale));
    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext('2d');
    if (!ctx) throw new Error('這個瀏覽器無法處理照片');
    ctx.fillStyle = '#ffffff';
    ctx.fillRect(0, 0, width, height);
    ctx.imageSmoothingEnabled = true;
    ctx.imageSmoothingQuality = 'high';
    ctx.drawImage(image.source, 0, 0, width, height);
    const blob = await new Promise(resolve => canvas.toBlob(resolve, 'image/jpeg', quality));
    if (!blob) throw new Error('照片壓縮失敗，請再試一次');
    return blob;
}

async function compressPhoto(file) {
    const image = await decodeImage(file);
    try {
        let quality = 0.82;
        let full = await renderJpeg(image, 1440, quality);
        const thumb = await renderJpeg(image, 360, 0.8);
        while (full.size + thumb.size > 900 * 1024 && quality > 0.5) {
            quality -= 0.1;
            full = await renderJpeg(image, 1440, quality);
        }
        if (full.size + thumb.size > 980 * 1024) {
            full = await renderJpeg(image, 1100, 0.72);
        }
        if (full.size > 990 * 1024) {
            full = await renderJpeg(image, 900, 0.65);
        }
        return { full, thumb };
    } finally {
        image.close();
    }
}

async function uploadPhoto(ownerType, ownerId, full, thumb) {
    const form = new FormData();
    form.append('photo', full, 'photo.jpg');
    form.append('thumb', thumb, 'thumb.jpg');
    form.append('owner_type', ownerType);
    form.append('owner_id', ownerId);
    let response;
    try {
        response = await fetch('api.php?action=upload_photo', {
            method: 'POST',
            body: form,
            headers: { Accept: 'application/json' },
        });
    } catch (error) {
        throw new Error('照片上傳失敗，請確認網路後再試');
    }
    let json = null;
    try {
        json = await response.json();
    } catch (error) {
        throw new Error(response.status === 413 ? '照片太大，伺服器拒絕接收' : '照片上傳失敗，請再試一次');
    }
    if (!response.ok || !json.ok) {
        const err = new Error(json.error || '照片上傳失敗');
        err.code = json.code || '';
        err.data = json;
        throw err;
    }
    return json;
}

/**
 * 依序壓縮、上傳選取的照片。
 * opts: { ownerType, ownerId, remaining, onBusy(bool), onPhoto(photo, response), onMealTime(string) }
 */
async function handlePhotoFiles(files, opts) {
    if (!files || files.length === 0) return;
    const remaining = Math.max(0, opts.remaining ?? 0);
    if (remaining <= 0) {
        showToast(`最多只能存 ${MAX_PHOTOS} 張照片`, 'error');
        return;
    }
    const list = Array.from(files).slice(0, remaining);
    if (files.length > remaining) {
        showToast(`只能再存 ${remaining} 張，已忽略其他照片`);
    }

    opts.onBusy?.(true);
    let firstMealTime = null;
    try {
        for (const [index, file] of list.entries()) {
            if (!file.type.startsWith('image/')) {
                showToast('只能選照片檔', 'error');
                continue;
            }
            showToast(`照片處理中 ${index + 1}/${list.length}…`);
            const { full, thumb } = await compressPhoto(file);
            const result = await uploadPhoto(opts.ownerType, opts.ownerId, full, thumb);
            opts.onPhoto?.(result.photo, result);
            if (result.meal_time) firstMealTime = result.meal_time;
        }
        showToast('照片已儲存 ♡');
    } catch (error) {
        showToast(error.message || '照片處理失敗', 'error');
        if (error.code === 'stale') {
            setTimeout(() => location.reload(), 1400);
        }
    } finally {
        opts.onBusy?.(false);
    }
}

function createPhotoItem(photo) {
    const item = document.createElement('div');
    item.className = 'photo-item';
    item.dataset.photoId = photo.id;
    item.dataset.fullUrl = photo.full_url;
    item.innerHTML = `
        <button type="button" class="photo-open" aria-label="放大照片">
            <img src="${esc(photo.thumb_url)}" alt="餐點照片" loading="lazy" decoding="async">
        </button>
        <button type="button" class="photo-del" aria-label="刪除這張照片">×</button>
    `;
    return item;
}

/* ---------------- Ticket page ---------------- */

const ticketState = {
    data: null,
    selectedMeal: null,
    glucose: '',
    timing: '1h',
    timingTouched: false,
    busy: false,
    uploading: false,
    oldAcknowledged: false,
    duplicateError: null,
};

async function initTicket() {
    const root = $('#ticket-root');
    try {
        const data = await api('bootstrap');
        ticketState.data = data;
        ticketState.selectedMeal = data.pending.meal;
        ticketState.glucose = '';
        ticketState.timing = suggestTiming(data.pending.meal_time);
        ticketState.timingTouched = false;
        ticketState.busy = false;
        ticketState.uploading = false;
        ticketState.oldAcknowledged = false;
        ticketState.duplicateError = null;
        renderTicket();
        if (data.pending.is_old) showOldTicketDialog();
    } catch (error) {
        if (!root) return;
        root.innerHTML = `
            <section class="card error-card">
                <h2>載入失敗</h2>
                <p>${esc(error.message)}</p>
                <button type="button" class="btn-secondary" id="ticket-reload">重新整理</button>
            </section>`;
        $('#ticket-reload')?.addEventListener('click', () => location.reload());
    }
}

function todayStripHtml(records) {
    const today = ticketState.data.today;
    const chips = MEALS.map(meal => {
        const record = records?.[meal.key];
        const readings = getReadings(record, meal.key);
        if (record && readings.length) {
            const values = readings.map(reading => meal.key === 'fasting'
                ? `<strong>${esc(reading.glucose)}</strong>`
                : `<strong>${esc(timingBadge(reading.type))} ${esc(reading.glucose)}</strong>`).join('');
            return `<a class="today-chip has-record" href="record.php?id=${encodeURIComponent(record.id)}">
                <span>${meal.label}</span>${values}
            </a>`;
        }
        return `<span class="today-chip"><span>${meal.label}</span><strong>—</strong></span>`;
    }).join('');
    return `
        <section class="today-strip">
            <div class="today-title">今天 ${esc(formatDateLabel(today))}</div>
            <div class="today-chips">${chips}</div>
        </section>`;
}

function ticketPhotoGridHtml(pending) {
    const items = pending.photos.map(photo => `
        <div class="photo-item" data-photo-id="${esc(photo.id)}" data-full-url="${esc(photo.full_url)}">
            <button type="button" class="photo-open" aria-label="放大照片">
                <img src="${esc(photo.thumb_url)}" alt="餐點照片" loading="lazy" decoding="async">
            </button>
            <button type="button" class="photo-del" aria-label="刪除這張照片">×</button>
        </div>`).join('');
    const canAdd = pending.photos.length < MAX_PHOTOS;
    const addTile = canAdd ? `
        <button type="button" class="photo-add${ticketState.uploading ? ' is-busy' : ''}" id="ticket-add-tile">
            <span class="plus" aria-hidden="true">${ticketState.uploading ? '…' : '＋'}</span>
            <span>${ticketState.uploading ? '上傳中' : '加照片'}</span>
        </button>` : '';
    return `
        <div class="photo-grid" id="ticket-photo-grid">
            ${items}${addTile}
        </div>
        <div class="photo-actions" id="ticket-photo-actions"${canAdd ? '' : ' hidden'}>
            <button type="button" class="btn-soft" data-camera>📷 拍照</button>
            <button type="button" class="btn-soft" data-library>🖼 從相簿選</button>
        </div>
        <p class="hint" id="photo-status">${pending.photos.length} / ${MAX_PHOTOS} 張 · 拍完立刻儲存</p>`;
}

function renderTicket(options = {}) {
    const root = $('#ticket-root');
    if (!root || !ticketState.data) return;
    const current = $('#glucose');
    if (current && options.resetGlucose !== true) {
        ticketState.glucose = current.value.replace(/\D/g, '').slice(0, 4);
    }
    const pending = ticketState.data.pending;
    const mealTimeText = pending.meal_time
        ? `${timeWord(ticketState.selectedMeal || pending.meal)} ${formatShortDateTime(pending.meal_time)}`
        : '拍照就會記錄時間';
    const mealButtons = MEALS.map(meal => `
        <button type="button" class="meal-option${ticketState.selectedMeal === meal.key ? ' is-selected' : ''}" data-meal="${meal.key}">
            <span class="meal-emoji" aria-hidden="true">${meal.emoji}</span>
            <span>${meal.label}</span>
        </button>`).join('');
    const oldNote = pending.is_old ? `
        <div class="old-note">這張 ticket 是 ${esc(formatDateLabel(pending.created_date))} 開始的，送出後會記在那一天。</div>` : '';

    root.innerHTML = `
        ${todayStripHtml(ticketState.data.today_records)}
        <section class="card ticket-card">
            ${oldNote}
            <div class="ticket-head">
                <span class="ticket-label">本次記錄</span>
                <button type="button" class="meal-time-chip" id="meal-time-chip">
                    ${esc(mealTimeText)}<span class="pencil" aria-hidden="true">✎</span>
                </button>
            </div>
            <div class="time-editor" id="time-editor" hidden>
                <input type="datetime-local" id="meal-time-input" value="${esc(serverToInput(pending.meal_time || ticketState.data.now))}" aria-label="用餐日期與時間">
                <div class="time-editor-actions">
                    <button type="button" class="btn-soft" id="time-cancel">取消</button>
                    <button type="button" class="btn-soft" id="time-save">儲存時間</button>
                </div>
            </div>

            ${ticketPhotoGridHtml(pending)}

            ${reminderBlockHtml(pending.id, pending.meal_time, ticketState.selectedMeal)}

            <div class="field">
                <span class="field-label">哪個時段？</span>
                <div class="meal-choice" id="meal-choice">${mealButtons}</div>
            </div>

            <div class="field" id="timing-field"${ticketState.selectedMeal === 'fasting' ? ' hidden' : ''}>
                <span class="field-label">餐後多久量？</span>
                <div class="timing-choice" id="timing-choice">
                    <button type="button" class="meal-option timing-option${ticketState.timing === '1h' ? ' is-selected' : ''}" data-timing="1h"><span>餐後1小時</span></button>
                    <button type="button" class="meal-option timing-option${ticketState.timing === '2h' ? ' is-selected' : ''}" data-timing="2h"><span>餐後2小時</span></button>
                </div>
            </div>

            <div class="field">
                <label class="field-label" id="glucose-label" for="glucose">血糖值</label>
                <div class="glucose-input">
                    <input id="glucose" type="text" inputmode="numeric" pattern="[0-9]*" autocomplete="off"
                           value="${esc(ticketState.glucose)}" placeholder="120" aria-label="血糖值 mg/dL">
                    <span class="unit">mg/dL</span>
                </div>
            </div>

            <p class="hint warn" id="no-photo-hint"${pending.photos.length > 0 ? ' hidden' : ''}>這次沒有照片，時間會用按下送出的時間。</p>
            <div class="duplicate-hint" id="duplicate-hint"></div>
            <button type="button" class="btn-primary" id="submit-ticket">完成送出 ♡</button>
            <p class="hint"><button type="button" class="text-link link-button" id="discard-ticket">丟棄這張 ticket</button></p>

            <input type="file" accept="image/*" capture="environment" hidden id="ticket-camera-input">
            <input type="file" accept="image/*" multiple hidden id="ticket-library-input">
        </section>`;

    bindTicketEvents();
    updateTicketUI();
}

function ticketDuplicateRecord() {
    const meal = ticketState.selectedMeal;
    if (!meal) return null;
    if (ticketState.duplicateError?.record_id) return ticketState.duplicateError;
    return ticketState.data.records_for_pending_date?.[meal] || null;
}

function updateTicketUI() {
    if (!ticketState.data) return;
    const pending = ticketState.data.pending;
    const photos = pending.photos;
    const submit = $('#submit-ticket');
    const meal = ticketState.selectedMeal;
    const duplicate = ticketDuplicateRecord();
    const glucoseValue = ticketState.glucose;
    const glucoseNumber = Number(glucoseValue);
    const validGlucose = /^\d{1,4}$/.test(glucoseValue) && glucoseNumber >= 1;
    const maxed = photos.length >= MAX_PHOTOS;

    if (submit) {
        submit.disabled = ticketState.busy || ticketState.uploading || !meal || !validGlucose || !!duplicate;
        submit.textContent = ticketState.busy
            ? '送出中…'
            : ticketState.uploading
                ? '照片上傳中…'
                : '完成送出 ♡';
    }

    $$('.meal-option', $('#meal-choice') || document).forEach(button => {
        button.classList.toggle('is-selected', button.dataset.meal === meal);
    });

    const timingField = $('#timing-field');
    if (timingField) timingField.hidden = meal === 'fasting';
    $$('.timing-option', $('#timing-choice') || document).forEach(button => {
        button.classList.toggle('is-selected', button.dataset.timing === ticketState.timing);
    });
    const glucoseLabel = $('#glucose-label');
    if (glucoseLabel) {
        glucoseLabel.textContent = meal === 'fasting'
            ? '空腹血糖值'
            : meal
                ? `${timingLabel(ticketState.timing)}血糖值`
                : '血糖值';
    }

    const noPhotoHint = $('#no-photo-hint');
    if (noPhotoHint) noPhotoHint.hidden = photos.length > 0;

    const hint = $('#duplicate-hint');
    if (hint) {
        if (duplicate) {
            const dateText = pending.meal_date === ticketState.data.today
                ? '今天'
                : formatDateLabel(pending.meal_date);
            let editUrl = duplicate.edit_url || `record.php?id=${encodeURIComponent(duplicate.id || duplicate.record_id)}`;
            let linkText = '去編輯那一筆 →';
            if (meal && meal !== 'fasting') {
                const existingReadings = getReadings(duplicate, meal);
                const hasSelected = existingReadings.some(reading => reading.type === ticketState.timing);
                const otherTiming = ticketState.timing === '1h' ? '2h' : '1h';
                const hasOther = existingReadings.some(reading => reading.type === otherTiming);
                const focus = hasSelected && !hasOther ? otherTiming : ticketState.timing;
                if (!duplicate.edit_url) {
                    editUrl += `&focus=${encodeURIComponent(focus)}`;
                }
                linkText = hasOther && hasSelected
                    ? '去編輯那一筆 →'
                    : `去編輯補${timingLabel(focus)} →`;
            }
            const summary = readingsSummary(duplicate, meal);
            const message = duplicate.error || (summary
                ? `${dateText}的${mealLabel(meal)}已經有紀錄（${summary}）。`
                : `${dateText}的${mealLabel(meal)}已經有紀錄。`);
            hint.innerHTML = `${esc(message)} <a class="text-link" href="${esc(editUrl)}">${esc(linkText)}</a>`;
            hint.classList.add('is-visible');
        } else {
            hint.innerHTML = '';
            hint.classList.remove('is-visible');
        }
    }

    const actions = $('#ticket-photo-actions');
    if (actions) actions.hidden = maxed;
    const addTile = $('#ticket-add-tile');
    if (addTile) addTile.classList.toggle('is-busy', ticketState.uploading);
    const status = $('#photo-status');
    if (status) status.textContent = `${photos.length} / ${MAX_PHOTOS} 張 · 拍完立刻儲存`;

    const chip = $('#meal-time-chip');
    if (chip) {
        const text = pending.meal_time
            ? `${timeWord(meal || pending.meal)} ${formatShortDateTime(pending.meal_time)}`
            : '拍照就會記錄時間';
        chip.innerHTML = `${esc(text)}<span class="pencil" aria-hidden="true">✎</span>`;
    }
}

function bindTicketEvents() {
    const pending = ticketState.data.pending;

    $('#meal-time-chip')?.addEventListener('click', () => {
        const editor = $('#time-editor');
        if (!editor) return;
        editor.hidden = !editor.hidden;
        if (!editor.hidden) {
            const input = $('#meal-time-input');
            input.value = serverToInput(pending.meal_time || ticketState.data.now);
            input.focus();
        }
    });

    $('#time-cancel')?.addEventListener('click', () => {
        const editor = $('#time-editor');
        if (editor) editor.hidden = true;
    });

    $('#time-save')?.addEventListener('click', saveTicketMealTime);

    $$('.meal-option', $('#meal-choice') || document).forEach(button => {
        button.addEventListener('click', () => selectTicketMeal(button.dataset.meal));
    });

    $$('.timing-option', $('#timing-choice') || document).forEach(button => {
        button.addEventListener('click', () => {
            ticketState.timing = button.dataset.timing || '1h';
            ticketState.timingTouched = true;
            updateTicketUI();
        });
    });

    const glucose = $('#glucose');
    glucose?.addEventListener('input', () => {
        glucose.value = glucose.value.replace(/\D/g, '').slice(0, 4);
        ticketState.glucose = glucose.value;
        updateTicketUI();
    });

    $('#submit-ticket')?.addEventListener('click', submitTicket);
    $('#discard-ticket')?.addEventListener('click', discardTicket);

    const cameraInput = $('#ticket-camera-input');
    const libraryInput = $('#ticket-library-input');

    $('#ticket-add-tile')?.addEventListener('click', () => cameraInput?.click());
    $('[data-camera]', $('#ticket-photo-actions') || document)?.addEventListener('click', () => cameraInput?.click());
    $('[data-library]', $('#ticket-photo-actions') || document)?.addEventListener('click', () => libraryInput?.click());

    cameraInput?.addEventListener('change', () => {
        const files = Array.from(cameraInput.files || []);
        cameraInput.value = '';
        if (files.length) uploadTicketFiles(files);
    });
    libraryInput?.addEventListener('change', () => {
        const files = Array.from(libraryInput.files || []);
        libraryInput.value = '';
        if (files.length) uploadTicketFiles(files);
    });

    const grid = $('#ticket-photo-grid');
    grid?.addEventListener('click', async event => {
        const del = event.target.closest('.photo-del');
        if (del) {
            const item = del.closest('.photo-item');
            await deleteTicketPhoto(item?.dataset.photoId || '');
            return;
        }
        const open = event.target.closest('.photo-open');
        if (open) {
            const item = open.closest('.photo-item');
            const photos = pending.photos.map(photo => ({ full_url: photo.full_url }));
            const index = pending.photos.findIndex(photo => photo.id === item?.dataset.photoId);
            openLightbox(photos, Math.max(0, index), mealLabel(ticketState.selectedMeal) ? `${mealLabel(ticketState.selectedMeal)}的照片` : '這次用餐的照片');
        }
    });
}

function selectTicketMeal(meal) {
    if (!meal || ticketState.selectedMeal === meal) return;
    ticketState.selectedMeal = meal;
    if (meal !== 'fasting' && !ticketState.timingTouched) {
        ticketState.timing = suggestTiming(ticketState.data?.pending?.meal_time);
    }
    ticketState.duplicateError = null;
    updateTicketUI();
    api('set_meal', { ticket_id: ticketState.data.pending.id, meal }).catch(error => {
        showToast(error.message, 'error');
        if (error.code === 'stale') setTimeout(() => location.reload(), 1200);
    });
}

async function saveTicketMealTime() {
    const input = $('#meal-time-input');
    const value = input?.value || '';
    if (!value) {
        showToast('請選用餐日期與時間', 'error');
        return;
    }
    if (ticketState.busy) return;
    ticketState.busy = true;
    updateTicketUI();
    try {
        const data = await api('set_meal_time', {
            ticket_id: ticketState.data.pending.id,
            meal_time: value,
        });
        ticketState.data = data;
        ticketState.selectedMeal = data.pending.meal || ticketState.selectedMeal;
        if (!ticketState.timingTouched) {
            ticketState.timing = suggestTiming(data.pending.meal_time);
        }
        ticketState.oldAcknowledged = true;
        ticketState.duplicateError = null;
        renderTicket();
        showToast('用餐時間已更新 ♡');
    } catch (error) {
        showToast(error.message, 'error');
        if (error.code === 'stale') setTimeout(() => location.reload(), 1200);
    } finally {
        ticketState.busy = false;
        updateTicketUI();
    }
}

async function uploadTicketFiles(files) {
    const pending = ticketState.data.pending;
    const remaining = MAX_PHOTOS - pending.photos.length;
    await handlePhotoFiles(files, {
        ownerType: 'pending',
        ownerId: pending.id,
        remaining,
        onBusy: busy => {
            ticketState.uploading = busy;
            renderTicket();
        },
        onPhoto: (photo, response) => {
            pending.photos.push(photo);
            if (response.meal_time) {
                pending.meal_time = response.meal_time;
                pending.meal_time_manual = !!response.meal_time_manual;
                pending.meal_date = response.meal_date || pending.meal_date;
            }
            if (response.records_for_pending_date) {
                ticketState.data.records_for_pending_date = response.records_for_pending_date;
            }
            renderTicket();
        },
    });
}

async function deleteTicketPhoto(photoId) {
    if (!photoId) return;
    if (!confirm('刪除這張照片？時間不會改變。')) return;
    try {
        await api('delete_photo', {
            owner_type: 'pending',
            owner_id: ticketState.data.pending.id,
            photo_id: photoId,
        });
        ticketState.data.pending.photos = ticketState.data.pending.photos.filter(photo => photo.id !== photoId);
        renderTicket();
        showToast('照片已刪除');
    } catch (error) {
        showToast(error.message, 'error');
        if (error.code === 'stale') setTimeout(() => location.reload(), 1200);
    }
}

async function submitTicket() {
    const pending = ticketState.data.pending;
    const meal = ticketState.selectedMeal;
    const glucose = ticketState.glucose;
    if (!meal) {
        showToast('請先選一個時段', 'error');
        return;
    }
    const number = Number(glucose);
    if (!/^\d{1,4}$/.test(glucose) || number < 1) {
        showToast('請填血糖值', 'error');
        return;
    }
    if (number < 20 || number > 600) {
        const word = number < 20 ? '偏低' : '偏高';
        const label = meal === 'fasting' ? '空腹血糖值' : `${timingLabel(ticketState.timing)}血糖值`;
        if (!confirm(`${label} ${number} ${word}（合理範圍 20–600），確定要儲存嗎？`)) return;
    }
    if (pending.photos.length === 0 && !confirm('這次沒有照片，時間會用現在時間，確定送出嗎？')) {
        return;
    }
    if (ticketState.busy) return;
    ticketState.busy = true;
    ticketState.duplicateError = null;
    updateTicketUI();
    try {
        const result = await api('submit', {
            ticket_id: pending.id,
            meal,
            glucose: number,
            timing: meal === 'fasting' ? 'fasting' : ticketState.timing,
        });
        renderTicketSuccess(result);
    } catch (error) {
        if (error.code === 'stale') {
            showToast('這張 ticket 已失效，正在重新整理…', 'error');
            setTimeout(() => location.reload(), 1400);
            return;
        }
        if (error.code === 'duplicate') {
            ticketState.duplicateError = { ...error.data, meal };
            showToast('這個時段已經有紀錄了', 'error');
        } else {
            showToast(error.message, 'error');
        }
        ticketState.busy = false;
        updateTicketUI();
    }
}

function renderTicketSuccess(result) {
    const root = $('#ticket-root');
    if (!root) return;
    const record = result.record;
    const readings = getReadings(record, record.meal);
    const readingRows = readings.map(reading => `<div class="summary-row"><span>${esc(timingLabel(reading.type))}血糖</span><strong>${esc(reading.glucose)} mg/dL</strong></div>`).join('');
    const missingTiming = record.meal !== 'fasting'
        ? ['1h', '2h'].find(type => !readings.some(reading => reading.type === type))
        : null;
    const photos = record.photos || [];
    const photoStrip = photos.length ? `
        <div class="summary-photos">
            ${photos.map(photo => `<img src="${esc(photo.thumb_url)}" alt="餐點照片" loading="lazy">`).join('')}
        </div>` : '';
    root.innerHTML = `
        ${todayStripHtml(result.today_records)}
        <section class="card success-card">
            <div class="success-emoji" aria-hidden="true">🍓</div>
            <h2 class="success-title">已記錄 ♡</h2>
            <p class="success-sub">今天也辛苦了，記得喝水。</p>
            <div class="success-summary">
                <div class="summary-row"><span>時段</span><strong>${esc(record.meal_label)}</strong></div>
                ${readingRows || `<div class="summary-row"><span>血糖</span><strong>${esc(record.glucose)} mg/dL</strong></div>`}
                <div class="summary-row"><span>${timeWord(record.meal)}時間</span><strong>${esc(formatShortDateTime(record.meal_time))}</strong></div>
                <div class="summary-row"><span>測量時間</span><strong>${esc(formatShortDateTime(record.measurement_time))}</strong></div>
                <div class="summary-row"><span>照片</span><strong>${photos.length} 張</strong></div>
                ${photoStrip}
            </div>
            <div class="success-actions">
                ${missingTiming ? `<a class="btn-secondary" href="record.php?id=${encodeURIComponent(record.id)}&focus=${encodeURIComponent(missingTiming)}">補上${esc(timingLabel(missingTiming))}血糖</a>` : ''}
                <a class="btn-primary" href="${esc(result.history_url)}">看本週</a>
                <button type="button" class="btn-secondary" id="record-again">再記一餐</button>
            </div>
            ${reminderBlockHtml(record.id, record.meal_time, record.meal)}
        </section>`;
    $('#record-again')?.addEventListener('click', () => location.reload());
    window.scrollTo({ top: 0, behavior: 'smooth' });
}

async function discardTicket() {
    if (!confirm('丟棄這張 ticket？已上傳的照片也會一起刪除。')) return;
    await discardPending('已重新開始，可以記下一餐了');
}

async function discardPending(successMessage) {
    try {
        const data = await api('discard_pending', { ticket_id: ticketState.data.pending.id });
        ticketState.data = data;
        ticketState.selectedMeal = data.pending.meal;
        ticketState.glucose = '';
        ticketState.timing = suggestTiming(data.pending.meal_time);
        ticketState.timingTouched = false;
        ticketState.duplicateError = null;
        ticketState.oldAcknowledged = false;
        renderTicket({ resetGlucose: true });
        if (successMessage) showToast(successMessage);
    } catch (error) {
        showToast(error.message, 'error');
        if (error.code === 'stale') setTimeout(() => location.reload(), 1200);
    }
}

function showOldTicketDialog() {
    const pending = ticketState.data.pending;
    const photoText = pending.photos.length
        ? `已經有 ${pending.photos.length} 張照片${pending.meal_time ? `，第一張是 ${formatShortDateTime(pending.meal_time)}` : ''}。`
        : '還沒有照片。';
    const dialog = document.createElement('dialog');
    dialog.className = 'app-dialog';
    dialog.innerHTML = `
        <h2>有一張未完成的紀錄</h2>
        <p class="dialog-body">
            這是 <strong>${esc(formatDateLabel(pending.created_date))}</strong> 留下的 ticket。<br>
            ${esc(photoText)}<br>
            要繼續完成，還是丟棄重開一張？
        </p>
        <div class="dialog-actions">
            <button type="button" class="btn-primary" id="old-continue">繼續這張</button>
            <button type="button" class="btn-secondary" id="old-discard">丟棄，重新開始</button>
        </div>`;
    document.body.appendChild(dialog);
    dialog.addEventListener('cancel', event => event.preventDefault());
    dialog.showModal();

    $('#old-continue', dialog).addEventListener('click', () => {
        ticketState.oldAcknowledged = true;
        dialog.close();
        dialog.remove();
    });

    $('#old-discard', dialog).addEventListener('click', async () => {
        const button = $('#old-discard', dialog);
        button.disabled = true;
        button.textContent = '丟棄中…';
        try {
            const data = await api('discard_pending', { ticket_id: pending.id });
            ticketState.data = data;
            ticketState.selectedMeal = data.pending.meal;
            ticketState.glucose = '';
            ticketState.timing = suggestTiming(data.pending.meal_time);
            ticketState.timingTouched = false;
            ticketState.duplicateError = null;
            ticketState.oldAcknowledged = false;
            renderTicket({ resetGlucose: true });
            dialog.close();
            dialog.remove();
            showToast('已開一張新的 ticket');
        } catch (error) {
            showToast(error.message, 'error');
            button.disabled = false;
            button.textContent = '丟棄，重新開始';
        }
    });
}

/* ---------------- Record edit / backfill page ---------------- */

function initRecordPage() {
    const timeLabel = $('#record-meal-time-label');
    const blocks = $$('[data-glucose-block]');
    const slotConfigs = [
        { name: 'glucose', label: '空腹血糖值', dateName: 'measure_date', timeName: 'measure_time' },
        { name: 'glucose_1h', label: '餐後1小時血糖值', dateName: 'measure_1h_date', timeName: 'measure_1h_time', type: '1h', minutes: 60 },
        { name: 'glucose_2h', label: '餐後2小時血糖值', dateName: 'measure_2h_date', timeName: 'measure_2h_time', type: '2h', minutes: 120 },
    ];
    const lastAutoMeasure = { '1h': '', '2h': '' };

    function mealDateTimeValue() {
        const date = $('input[name="meal_date"]')?.value || '';
        const time = $('input[name="meal_time"]')?.value || '';
        return date && time ? `${date}T${time}` : '';
    }

    function plusMinutesValue(value, minutes) {
        const base = new Date(value).getTime();
        if (!Number.isFinite(base)) return '';
        const target = new Date(base + minutes * 60000);
        const pad = n => String(n).padStart(2, '0');
        return `${target.getFullYear()}-${pad(target.getMonth() + 1)}-${pad(target.getDate())}T${pad(target.getHours())}:${pad(target.getMinutes())}`;
    }

    function updateIntervals() {
        const mealAt = mealDateTimeValue();
        slotConfigs.filter(config => config.type).forEach(config => {
            const hint = $(`[data-interval-for="${config.type}"]`);
            if (!hint) return;
            const date = $(`input[name="${config.dateName}"]`)?.value || '';
            const time = $(`input[name="${config.timeName}"]`)?.value || '';
            const interval = mealAt && date && time ? intervalCompact(mealAt, `${date}T${time}`) : '';
            hint.hidden = !interval;
            if (interval) hint.textContent = `距用餐時間 ${interval}`;
        });
    }

    function syncAutoMeasure(forceType = '') {
        const mealAt = mealDateTimeValue();
        if (!mealAt) return;
        slotConfigs.filter(config => config.type).forEach(config => {
            const dateInput = $(`input[name="${config.dateName}"]`);
            const timeInput = $(`input[name="${config.timeName}"]`);
            if (!dateInput || !timeInput || dateInput.disabled) return;
            const target = plusMinutesValue(mealAt, config.minutes);
            if (!target) return;
            const current = dateInput.value && timeInput.value ? `${dateInput.value}T${timeInput.value}` : '';
            if (forceType === config.type || !current || current === lastAutoMeasure[config.type]) {
                const [date, time] = target.split('T');
                dateInput.value = date;
                timeInput.value = time;
                lastAutoMeasure[config.type] = target;
            }
        });
        updateIntervals();
    }

    function syncMealUI() {
        $$('.meal-option').forEach(label => {
            label.classList.toggle('is-selected', !!label.querySelector('input')?.checked);
        });
        const meal = $('input[name="meal"]:checked')?.value || '';
        if (timeLabel) {
            timeLabel.textContent = meal === 'fasting' ? '起床時間' : '用餐時間';
        }
        const dateInput = $('input[name="meal_date"]');
        const timeInput = $('input[name="meal_time"]');
        if (dateInput) dateInput.setAttribute('aria-label', meal === 'fasting' ? '起床日期' : '用餐日期');
        if (timeInput) timeInput.setAttribute('aria-label', meal === 'fasting' ? '起床時間' : '用餐時間');

        const isFasting = meal === 'fasting';
        blocks.forEach(block => {
            const show = block.dataset.glucoseBlock === 'fasting' ? isFasting : !isFasting;
            block.hidden = !show;
            $$('input, select, textarea', block).forEach(input => {
                input.disabled = !show;
            });
        });
        syncAutoMeasure();
        updateIntervals();
    }

    $$('.meal-option input').forEach(input => {
        input.addEventListener('change', syncMealUI);
    });

    ['meal_date', 'meal_time'].forEach(name => {
        const input = $(`input[name="${name}"]`);
        input?.addEventListener('input', () => {
            syncAutoMeasure();
            updateIntervals();
        });
        input?.addEventListener('change', () => {
            syncAutoMeasure();
            updateIntervals();
        });
    });

    slotConfigs.filter(config => config.type).forEach(config => {
        const glucoseInput = $(`input[name="${config.name}"]`);
        glucoseInput?.addEventListener('input', () => {
            if (glucoseInput.value.trim() !== '') syncAutoMeasure(config.type);
            updateIntervals();
        });
        [`input[name="${config.dateName}"]`, `input[name="${config.timeName}"]`].forEach(selector => {
            $(selector)?.addEventListener('input', updateIntervals);
            $(selector)?.addEventListener('change', updateIntervals);
        });
    });

    syncMealUI();

    const focusType = new URLSearchParams(location.search).get('focus');
    if (focusType === '1h' || focusType === '2h') {
        const block = $(`[data-glucose-block="${focusType}"]`);
        const input = $(`input[name="glucose_${focusType}"]`);
        if (block && input && !input.disabled) {
            block.classList.add('is-focused');
            block.scrollIntoView({ behavior: 'smooth', block: 'center' });
            setTimeout(() => input.focus({ preventScroll: true }), 350);
        }
    }

    const form = $('#record-form');
    form?.addEventListener('submit', event => {
        let cancelled = false;
        const meal = $('input[name="meal"]:checked')?.value || '';
        const word = meal === 'fasting' ? '起床時間' : '用餐時間';
        const mealAt = mealDateTimeValue();

        slotConfigs.forEach(config => {
            const input = form.querySelector(`[name="${config.name}"]`);
            if (!input || input.disabled || input.value.trim() === '') return;
            const glucose = Number(input.value);
            if (glucose && (glucose < 20 || glucose > 600)) {
                const warnWord = glucose < 20 ? '偏低' : '偏高';
                if (!confirm(`${config.label} ${glucose} ${warnWord}（合理範圍 20–600），確定要儲存嗎？`)) {
                    cancelled = true;
                    return;
                }
            }
            const measureDate = form.querySelector(`[name="${config.dateName}"]`)?.value || '';
            const measureTime = form.querySelector(`[name="${config.timeName}"]`)?.value || '';
            if (mealAt && measureDate && measureTime) {
                const measureAt = `${measureDate}T${measureTime}`;
                if (measureAt < mealAt && !confirm(`${config.label}的測量時間早於${word}，確定要儲存嗎？`)) {
                    cancelled = true;
                }
            }
        });

        if (cancelled) event.preventDefault();
    });

    $('#delete-form')?.addEventListener('submit', event => {
        if (!confirm('刪除這筆紀錄？這餐的所有照片也會一起刪除。')) {
            event.preventDefault();
        }
    });

    initRecordPhotos();
}

function createRecordAddTile() {
    const tile = document.createElement('button');
    tile.type = 'button';
    tile.className = 'photo-add';
    tile.innerHTML = '<span class="plus" aria-hidden="true">＋</span><span>加照片</span>';
    return tile;
}

function initRecordPhotos() {
    const manage = $('#record-photo-manage');
    if (!manage) return;
    const recordId = manage.dataset.recordId || '';
    if (!recordId) return;

    const grid = $('#record-photo-grid');
    const countEl = $('#record-photo-count');
    const actions = $('#record-photo-actions');
    const cameraInput = manage.querySelector('[data-camera-input]');
    const libraryInput = manage.querySelector('[data-library-input]');
    let uploading = false;

    if (!grid) return;

    function sync() {
        const count = $$('.photo-item', grid).length;
        if (countEl) countEl.textContent = `${count} / ${MAX_PHOTOS}`;
        if (actions) actions.hidden = count >= MAX_PHOTOS;

        let tile = grid.querySelector('.photo-add');
        if (count < MAX_PHOTOS) {
            if (!tile) {
                tile = createRecordAddTile();
                grid.appendChild(tile);
            }
            tile.classList.toggle('is-busy', uploading);
            const plus = tile.querySelector('.plus');
            const label = tile.querySelectorAll('span')[1];
            if (plus) plus.textContent = uploading ? '…' : '＋';
            if (label) label.textContent = uploading ? '上傳中' : '加照片';
        } else if (tile) {
            tile.remove();
        }

        $$('.btn-soft', manage).forEach(button => {
            button.disabled = uploading;
        });
    }

    function setBusy(busy) {
        uploading = busy;
        sync();
    }

    async function handleFiles(files) {
        const count = $$('.photo-item', grid).length;
        if (count >= MAX_PHOTOS) {
            showToast(`最多只能存 ${MAX_PHOTOS} 張照片`, 'error');
            return;
        }
        await handlePhotoFiles(files, {
            ownerType: 'record',
            ownerId: recordId,
            remaining: MAX_PHOTOS - count,
            onBusy: setBusy,
            onPhoto: photo => {
                const item = createPhotoItem(photo);
                const tile = grid.querySelector('.photo-add');
                if (tile) grid.insertBefore(item, tile);
                else grid.appendChild(item);
                sync();
            },
        });
    }

    $('[data-camera]', manage)?.addEventListener('click', () => cameraInput?.click());
    $('[data-library]', manage)?.addEventListener('click', () => libraryInput?.click());

    cameraInput?.addEventListener('change', () => {
        const files = Array.from(cameraInput.files || []);
        cameraInput.value = '';
        if (files.length) handleFiles(files);
    });
    libraryInput?.addEventListener('change', () => {
        const files = Array.from(libraryInput.files || []);
        libraryInput.value = '';
        if (files.length) handleFiles(files);
    });

    grid.addEventListener('click', async event => {
        if (event.target.closest('.photo-add')) {
            if (!uploading) cameraInput?.click();
            return;
        }

        const del = event.target.closest('.photo-del');
        if (del) {
            const item = del.closest('.photo-item');
            const photoId = item?.dataset.photoId || '';
            if (!photoId || !confirm('刪除這張照片？')) return;
            try {
                await api('delete_photo', {
                    owner_type: 'record',
                    owner_id: recordId,
                    photo_id: photoId,
                });
                item.remove();
                sync();
                showToast('照片已刪除');
            } catch (error) {
                showToast(error.message, 'error');
                if (error.code === 'not_found') setTimeout(() => location.reload(), 1200);
            }
            return;
        }

        const open = event.target.closest('.photo-open');
        if (open) {
            const items = $$('.photo-item', grid);
            const index = items.indexOf(open.closest('.photo-item'));
            const photos = items.map(item => ({ full_url: item.dataset.fullUrl || '' })).filter(photo => photo.full_url);
            const meal = $('input[name="meal"]:checked')?.value || '';
            const date = $('input[name="meal_date"]')?.value || '';
            const caption = [date ? formatDateLabel(date) : '', mealLabel(meal), '照片'].filter(Boolean).join(' ');
            openLightbox(photos, Math.max(0, index), caption);
        }
    });

    sync();
}

/* ---------------- History page ---------------- */

function initHistory() {
    const map = window.GLUCOSE_PHOTO_MAP || {};
    $$('.cell-thumb').forEach(button => {
        button.addEventListener('click', () => {
            const recordId = button.dataset.recordId || '';
            const photos = map[recordId] || [];
            if (!photos.length) return;
            openLightbox(photos, Number(button.dataset.index) || 0, button.dataset.caption || '餐點照片');
        });
    });
}

/* ---------------- Boot ---------------- */

document.addEventListener('DOMContentLoaded', () => {
    initLightbox();
    const page = document.body.dataset.page;
    if (page === 'ticket') initTicket();
    if (page === 'record') initRecordPage();
    if (page === 'history') initHistory();
});
