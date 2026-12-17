<?php
declare(strict_types=1);

require __DIR__ . '/lib.php';
require __DIR__ . '/layout.php';

function g_split_dt(?string $value): array
{
    if (!$value) {
        return ['', ''];
    }
    return [substr($value, 0, 10), substr($value, 11, 5)];
}

function g_record_fail_page(string $message, int $status = 404): never
{
    http_response_code($status);
    g_page_start('找不到紀錄', 'history', 'record');
    echo '<div class="page-heading"><a class="back-link" href="history.php">← 回週報表</a><h1>找不到紀錄</h1></div>';
    echo '<section class="card error-card"><p>' . g_h($message) . '</p>';
    echo '<p><a class="btn-secondary" href="history.php">回週報表</a></p></section>';
    g_page_end();
    exit;
}

$today = g_today();
$mealEmoji = ['fasting' => '🌤️', 'breakfast' => '🌅', 'lunch' => '☀️', 'dinner' => '🌙'];
$urlId = isset($_GET['id']) && is_string($_GET['id']) ? $_GET['id'] : '';
$isEdit = $urlId !== '';
$record = null;
$photos = [];
$recordId = '';
$data = null;
$errors = [];
$conflictUrl = '';
$notice = '';

$form = [
    'meal' => '',
    'glucose' => '',
    'meal_date' => '',
    'meal_time' => '',
    'measure_date' => '',
    'measure_time' => '',
];

try {
    $data = g_load_data();
} catch (Throwable $e) {
    error_log('[glucose] record load: ' . $e->getMessage());
    g_record_fail_page('資料讀取失敗：' . $e->getMessage(), 500);
}

if ($isEdit) {
    if (!g_valid_id($urlId)) {
        g_record_fail_page('這個紀錄連結不正確。', 400);
    }
    $record = g_find_record_by_id($data, $urlId);
    if ($record === null) {
        g_record_fail_page('這筆紀錄可能已經被刪除。', 404);
    }
    $recordId = (string)$record['id'];
    $photos = is_array($record['photos'] ?? null) ? $record['photos'] : [];
    $form['meal'] = (string)($record['meal'] ?? '');
    $form['glucose'] = (string)($record['glucose'] ?? '');
    [$form['meal_date'], $form['meal_time']] = g_split_dt((string)$record['meal_time']);
    [$form['measure_date'], $form['measure_time']] = g_split_dt((string)$record['measurement_time']);
    if (isset($_GET['saved'])) {
        $notice = isset($_GET['new']) ? '已建立 ♡ 現在可以加照片了。' : '已儲存 ♡';
    } elseif (isset($_GET['existing'])) {
        $notice = '這個時段已經有紀錄，已幫你打開。';
    }
} else {
    $date = isset($_GET['date']) && is_string($_GET['date']) ? $_GET['date'] : '';
    $meal = isset($_GET['meal']) && is_string($_GET['meal']) ? $_GET['meal'] : '';
    if (!g_valid_date($date) || !array_key_exists($meal, g_meals())) {
        g_record_fail_page('補登連結不完整，請從週報表重新點一次。', 400);
    }
    if ($date > $today) {
        g_record_fail_page('不能補登未來日期。', 400);
    }
    $existing = g_find_record_by_date_meal($data, $date, $meal);
    if ($existing !== null) {
        header('Location: record.php?id=' . rawurlencode($existing['id']) . '&existing=1', true, 303);
        exit;
    }
    $form['meal'] = $meal;
    $form['meal_date'] = $date;
}

if (($_SERVER['REQUEST_METHOD'] ?? 'GET') === 'POST') {
    $action = (string)($_POST['action'] ?? '');

    if ($action === 'delete') {
        if (!$isEdit || $record === null) {
            g_record_fail_page('找不到要刪除的紀錄。', 404);
        }
        $removedPhotos = [];
        try {
            $removedPhotos = g_mutate_data(function (array &$data) use ($recordId): array {
                $found = null;
                $kept = [];
                foreach ($data['records'] as $item) {
                    if (($item['id'] ?? '') === $recordId) {
                        $found = $item;
                    } else {
                        $kept[] = $item;
                    }
                }
                if ($found === null) {
                    throw new ApiException('這筆紀錄已經不存在了。', 404, 'not_found');
                }
                $data['records'] = $kept;
                return is_array($found['photos'] ?? null) ? $found['photos'] : [];
            });
            g_delete_photos($removedPhotos);
            header('Location: ' . g_week_url((string)$record['meal_time']), true, 303);
            exit;
        } catch (Throwable $e) {
            error_log('[glucose] record delete: ' . $e->getMessage());
            $errors[] = '刪除失敗，請稍後再試。';
        }
    } elseif ($action === 'save') {
        $form = [
            'meal' => (string)($_POST['meal'] ?? ''),
            'glucose' => trim((string)($_POST['glucose'] ?? '')),
            'meal_date' => (string)($_POST['meal_date'] ?? ''),
            'meal_time' => (string)($_POST['meal_time'] ?? ''),
            'measure_date' => (string)($_POST['measure_date'] ?? ''),
            'measure_time' => (string)($_POST['measure_time'] ?? ''),
        ];

        $glucose = g_validate_glucose($form['glucose']);
        $mealTime = g_combine_datetime($form['meal_date'], $form['meal_time']);
        $measureTime = g_combine_datetime($form['measure_date'], $form['measure_time']);

        if (!array_key_exists($form['meal'], g_meals())) {
            $errors[] = '請選擇' . implode('、', array_values(g_meals())) . '。';
        }
        if ($glucose === null) {
            $errors[] = '血糖值請填 ' . G_GLUCOSE_HARD_MIN . '–' . G_GLUCOSE_HARD_MAX . ' 的整數。';
        }
        if ($mealTime === null) {
            $errors[] = '用餐日期與時間請填完整。';
        }
        if ($measureTime === null) {
            $errors[] = '測量日期與時間請填完整。';
        }
        if ($form['meal_date'] > $today || $form['measure_date'] > $today) {
            $errors[] = '日期不能是未來。';
        }
        if (!$isEdit && $mealTime !== null && strtotime($mealTime) > time()) {
            $errors[] = '不能補登還沒發生的時間。';
        }

        if (!$errors && $glucose !== null && $mealTime !== null && $measureTime !== null) {
            try {
                $newId = g_mutate_data(function (array &$data) use ($isEdit, $recordId, $form, $glucose, $mealTime, $measureTime): string {
                    $excludeId = $isEdit ? $recordId : null;
                    $conflict = g_find_record_by_date_meal($data, substr($mealTime, 0, 10), $form['meal'], $excludeId);
                    if ($conflict !== null) {
                        throw new ApiException(
                            '這天的' . g_meal_label($form['meal']) . '已經有紀錄了。',
                            409,
                            'duplicate',
                            ['edit_url' => 'record.php?id=' . rawurlencode($conflict['id'])]
                        );
                    }
                    $now = g_now();
                    if ($isEdit) {
                        foreach ($data['records'] as $i => $item) {
                            if (($item['id'] ?? '') !== $recordId) {
                                continue;
                            }
                            $item['meal'] = $form['meal'];
                            $item['glucose'] = $glucose;
                            $item['meal_time'] = $mealTime;
                            $item['measurement_time'] = $measureTime;
                            $item['updated_at'] = $now;
                            $data['records'][$i] = $item;
                            return $recordId;
                        }
                        throw new ApiException('這筆紀錄已經不存在了。', 404, 'not_found');
                    }
                    $new = [
                        'id' => g_new_id(),
                        'meal' => $form['meal'],
                        'glucose' => $glucose,
                        'meal_time' => $mealTime,
                        'measurement_time' => $measureTime,
                        'photos' => [],
                        'created_at' => $now,
                        'updated_at' => $now,
                    ];
                    $data['records'][] = $new;
                    return (string)$new['id'];
                });

                $query = 'saved=1' . ($isEdit ? '' : '&new=1');
                header('Location: record.php?id=' . rawurlencode($newId) . '&' . $query, true, 303);
                exit;
            } catch (ApiException $e) {
                $errors[] = $e->getMessage();
                if ($e->errorCode === 'duplicate' && !empty($e->extra['edit_url'])) {
                    $conflictUrl = (string)$e->extra['edit_url'];
                }
            } catch (Throwable $e) {
                error_log('[glucose] record save: ' . $e->getMessage());
                $errors[] = '儲存失敗，請稍後再試。';
            }
        }
    }
}

$pageTitle = $isEdit ? '編輯紀錄' : '補登紀錄';
$backWeek = g_week_url(g_valid_date($form['meal_date']) ? $form['meal_date'] : $today);
$mealTimeLabel = g_meal_time_label($form['meal']);

g_page_start($pageTitle, 'history', 'record', ['record_id' => $recordId]);
?>
<div class="page-heading">
    <a class="back-link" href="<?= g_h($backWeek) ?>">← 回週報表</a>
    <h1><?= g_h($pageTitle) ?></h1>
    <p><?= $isEdit ? '修改後按儲存，照片可以另外增刪。' : '先填時間與血糖，儲存後就能加照片。' ?></p>
</div>

<?php if ($notice !== ''): ?>
    <div class="notice"><?= g_h($notice) ?></div>
<?php endif; ?>

<?php if ($errors): ?>
    <div class="error-box" role="alert">
        <?php foreach ($errors as $error): ?>
            <p><?= g_h($error) ?></p>
        <?php endforeach; ?>
        <?php if ($conflictUrl !== ''): ?>
            <p><a class="text-link" href="<?= g_h($conflictUrl) ?>">打開那一筆紀錄 →</a></p>
        <?php endif; ?>
    </div>
<?php endif; ?>

<section class="card record-card">
    <form method="post" id="record-form">
        <input type="hidden" name="action" value="save">

        <div class="field">
            <span class="field-label">哪個時段？</span>
            <div class="meal-choice">
                <?php foreach (g_meals() as $meal => $label): ?>
                    <label class="meal-option<?= $form['meal'] === $meal ? ' is-selected' : '' ?>">
                        <input type="radio" name="meal" value="<?= g_h($meal) ?>" <?= $form['meal'] === $meal ? 'checked' : '' ?> required>
                        <span class="meal-emoji" aria-hidden="true"><?= $mealEmoji[$meal] ?></span>
                        <span><?= g_h($label) ?></span>
                    </label>
                <?php endforeach; ?>
            </div>
        </div>

        <div class="field">
            <label class="field-label" for="glucose">血糖值</label>
            <div class="glucose-input">
                <input id="glucose" name="glucose" type="text" inputmode="numeric" pattern="[0-9]*" autocomplete="off" value="<?= g_h($form['glucose']) ?>" placeholder="120" required>
                <span class="unit">mg/dL</span>
            </div>
        </div>

        <div class="field">
            <span class="field-label" id="record-meal-time-label"><?= g_h($mealTimeLabel) ?></span>
            <div class="datetime-row">
                <input type="date" name="meal_date" value="<?= g_h($form['meal_date']) ?>" max="<?= g_h($today) ?>" required aria-label="<?= g_h(str_replace('時間', '日期', $mealTimeLabel)) ?>">
                <input type="time" name="meal_time" value="<?= g_h($form['meal_time']) ?>" required aria-label="<?= g_h($mealTimeLabel) ?>">
            </div>
        </div>

        <div class="field">
            <span class="field-label">測量時間</span>
            <div class="datetime-row">
                <input type="date" name="measure_date" value="<?= g_h($form['measure_date']) ?>" max="<?= g_h($today) ?>" required aria-label="測量日期">
                <input type="time" name="measure_time" value="<?= g_h($form['measure_time']) ?>" required aria-label="測量時間">
            </div>
        </div>

        <button class="btn-primary" type="submit">儲存紀錄 ♡</button>
    </form>

    <?php if ($isEdit): ?>
        <div class="photo-manage" id="record-photo-manage" data-record-id="<?= g_h($recordId) ?>">
            <div class="section-head">
                <span class="field-label">吃了什麼的照片</span>
                <span class="photo-count" id="record-photo-count"><?= count($photos) ?> / <?= G_MAX_PHOTOS ?></span>
            </div>
            <div class="photo-grid" id="record-photo-grid">
                <?php foreach ($photos as $photo): ?>
                    <div class="photo-item" data-photo-id="<?= g_h($photo['id']) ?>" data-full-url="<?= g_h(g_photo_url($photo, 'full')) ?>">
                        <button type="button" class="photo-open" aria-label="放大照片">
                            <img src="<?= g_h(g_photo_url($photo, 'thumb')) ?>" alt="餐點照片" loading="lazy" decoding="async">
                        </button>
                        <button type="button" class="photo-del" aria-label="刪除這張照片">×</button>
                    </div>
                <?php endforeach; ?>
                <?php if (count($photos) < G_MAX_PHOTOS): ?>
                    <button type="button" class="photo-add" id="record-add-tile">
                        <span class="plus" aria-hidden="true">＋</span>
                        <span>加照片</span>
                    </button>
                <?php endif; ?>
            </div>
            <div class="photo-actions" id="record-photo-actions"<?= count($photos) >= G_MAX_PHOTOS ? ' hidden' : '' ?>>
                <button type="button" class="btn-soft" data-camera>📷 拍照</button>
                <button type="button" class="btn-soft" data-library>🖼 從相簿選</button>
            </div>
            <p class="hint">照片選完會立刻上傳，最多 <?= G_MAX_PHOTOS ?> 張。</p>
            <input type="file" accept="image/*" capture="environment" hidden data-camera-input>
            <input type="file" accept="image/*" multiple hidden data-library-input>
        </div>

        <form method="post" class="delete-form" id="delete-form">
            <input type="hidden" name="action" value="delete">
            <button class="btn-danger" type="submit">刪除這筆紀錄</button>
        </form>
    <?php else: ?>
        <div class="photo-locked">
            <span class="photo-locked-emoji" aria-hidden="true">📷</span>
            <p>先儲存這筆紀錄，儲存後就能加照片。</p>
        </div>
    <?php endif; ?>
</section>
<?php
g_page_end();
