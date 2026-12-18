<?php
declare(strict_types=1);

require __DIR__ . '/lib.php';

/**
 * 回傳 [width, height]，失敗丟 ApiException。
 */
function g_validate_uploaded_jpeg(array $file, int $maxBytes, string $label): array
{
    $error = $file['error'] ?? UPLOAD_ERR_NO_FILE;
    if ($error !== UPLOAD_ERR_OK) {
        $message = match ($error) {
            UPLOAD_ERR_INI_SIZE, UPLOAD_ERR_FORM_SIZE => $label . '超過伺服器上傳上限',
            UPLOAD_ERR_PARTIAL => $label . '上傳不完整，請重試',
            UPLOAD_ERR_NO_FILE => '沒有收到' . $label,
            default => $label . '上傳失敗',
        };
        throw new ApiException($message, 400, 'upload');
    }
    $size = (int)($file['size'] ?? 0);
    if ($size <= 0) {
        throw new ApiException($label . '是空檔案', 400, 'upload');
    }
    if ($size > $maxBytes) {
        throw new ApiException($label . '太大，請重新拍攝', 413, 'too_large');
    }
    $tmp = (string)($file['tmp_name'] ?? '');
    if ($tmp === '' || !is_uploaded_file($tmp)) {
        throw new ApiException($label . '來源不正確', 400, 'upload');
    }
    $finfo = new finfo(FILEINFO_MIME_TYPE);
    if ($finfo->file($tmp) !== 'image/jpeg') {
        throw new ApiException('只接受 JPEG 照片', 400, 'mime');
    }
    $info = @getimagesize($tmp);
    if ($info === false || ($info[2] ?? null) !== IMAGETYPE_JPEG) {
        throw new ApiException('照片格式無法辨識', 400, 'image');
    }
    $width = (int)$info[0];
    $height = (int)$info[1];
    if ($width < 1 || $height < 1 || $width > 10000 || $height > 10000) {
        throw new ApiException('照片尺寸異常', 400, 'image');
    }
    return [$width, $height];
}

function g_api_bootstrap(): void
{
    $payload = g_mutate_data(function (array &$data): array {
        $pending = g_normalize_pending($data['pending'] ?? null);
        if ($pending === null) {
            $pending = g_new_pending();
        }
        $data['pending'] = $pending;
        return g_bootstrap_payload($data);
    });
    g_json(['ok' => true] + $payload);
}

function g_api_discard_pending(): void
{
    g_require_post();
    $req = g_json_request();
    $ticketId = (string)($req['ticket_id'] ?? '');
    if (!g_valid_id($ticketId)) {
        g_fail('ticket 參數錯誤', 400);
    }

    $oldPhotos = [];
    $payload = g_mutate_data(function (array &$data) use ($ticketId, &$oldPhotos): array {
        $pending = g_normalize_pending($data['pending'] ?? null);
        if ($pending === null || $pending['id'] !== $ticketId) {
            throw new ApiException('這張 ticket 已失效，請重新整理頁面', 409, 'stale');
        }
        $oldPhotos = $pending['photos'];
        $data['pending'] = g_new_pending();
        return g_bootstrap_payload($data);
    });

    g_delete_photos($oldPhotos);
    g_json(['ok' => true] + $payload);
}

function g_api_set_meal(): void
{
    g_require_post();
    $req = g_json_request();
    $ticketId = (string)($req['ticket_id'] ?? '');
    $meal = (string)($req['meal'] ?? '');
    if (!g_valid_id($ticketId) || !array_key_exists($meal, g_meals())) {
        g_fail('參數錯誤', 400);
    }

    $result = g_mutate_data(function (array &$data) use ($ticketId, $meal): array {
        $pending = g_normalize_pending($data['pending'] ?? null);
        if ($pending === null || $pending['id'] !== $ticketId) {
            throw new ApiException('這張 ticket 已失效，請重新整理頁面', 409, 'stale');
        }
        $pending['meal'] = $meal;
        $pending['updated_at'] = g_now();
        $data['pending'] = $pending;
        return ['meal' => $meal];
    });

    g_json(['ok' => true] + $result);
}

function g_api_set_meal_time(): void
{
    g_require_post();
    $req = g_json_request();
    $ticketId = (string)($req['ticket_id'] ?? '');
    $normalized = g_normalize_datetime((string)($req['meal_time'] ?? ''));
    if (!g_valid_id($ticketId) || $normalized === null) {
        g_fail('時間格式錯誤', 400);
    }

    $payload = g_mutate_data(function (array &$data) use ($ticketId, $normalized): array {
        $pending = g_normalize_pending($data['pending'] ?? null);
        if ($pending === null || $pending['id'] !== $ticketId) {
            throw new ApiException('這張 ticket 已失效，請重新整理頁面', 409, 'stale');
        }
        $pending['meal_time'] = $normalized;
        $pending['meal_time_manual'] = true;
        $pending['updated_at'] = g_now();
        $data['pending'] = $pending;
        return g_bootstrap_payload($data);
    });

    g_json(['ok' => true] + $payload);
}

function g_api_upload_photo(): void
{
    g_require_post();
    $ownerType = (string)($_POST['owner_type'] ?? '');
    $ownerId = (string)($_POST['owner_id'] ?? '');
    if (!in_array($ownerType, ['pending', 'record'], true) || !g_valid_id($ownerId)) {
        g_fail('照片擁有者參數錯誤', 400);
    }
    $full = $_FILES['photo'] ?? null;
    $thumb = $_FILES['thumb'] ?? null;
    if (!is_array($full) || !is_array($thumb)) {
        g_fail('缺少照片或縮圖', 400);
    }

    $photoId = g_new_id();
    $fullPath = g_photos_dir() . '/' . $photoId . '-full.jpg';
    $thumbPath = g_photos_dir() . '/' . $photoId . '-thumb.jpg';

    try {
        [$width, $height] = g_validate_uploaded_jpeg($full, 1_000_000, '照片');
        g_validate_uploaded_jpeg($thumb, 300_000, '縮圖');
        if (!move_uploaded_file($full['tmp_name'], $fullPath)) {
            throw new ApiException('無法儲存照片', 500, 'save');
        }
        if (!move_uploaded_file($thumb['tmp_name'], $thumbPath)) {
            throw new ApiException('無法儲存縮圖', 500, 'save');
        }
        @chmod($fullPath, 0664);
        @chmod($thumbPath, 0664);

        $result = g_mutate_data(function (array &$data) use ($ownerType, $ownerId, $photoId, $width, $height, $full): array {
            $now = g_now();
            $photo = [
                'id' => $photoId,
                'uploaded_at' => $now,
                'width' => $width,
                'height' => $height,
                'bytes' => (int)($full['size'] ?? 0),
            ];
            if ($ownerType === 'pending') {
                $pending = g_normalize_pending($data['pending'] ?? null);
                if ($pending === null || $pending['id'] !== $ownerId) {
                    throw new ApiException('這張 ticket 已失效，請重新整理頁面', 409, 'stale');
                }
                if (count($pending['photos']) >= G_MAX_PHOTOS) {
                    throw new ApiException('這個 ticket 已經有 ' . G_MAX_PHOTOS . ' 張照片了', 409, 'limit');
                }
                $pending['photos'][] = $photo;
                $pending['updated_at'] = $now;
                if (empty($pending['meal_time'])) {
                    $pending['meal_time'] = $now;
                    $pending['meal_time_manual'] = false;
                }
                $data['pending'] = $pending;
                return [
                    'photo' => g_public_photo($photo),
                    'meal_time' => $pending['meal_time'],
                    'meal_time_manual' => $pending['meal_time_manual'],
                    'meal_date' => substr($pending['meal_time'], 0, 10),
                    'records_for_pending_date' => g_records_for_date($data, substr($pending['meal_time'], 0, 10)),
                ];
            }

            $index = null;
            foreach ($data['records'] as $i => $record) {
                if (($record['id'] ?? '') === $ownerId) {
                    $index = $i;
                    break;
                }
            }
            if ($index === null) {
                throw new ApiException('找不到這筆紀錄', 404, 'not_found');
            }
            $record = $data['records'][$index];
            $record['photos'] = is_array($record['photos'] ?? null) ? $record['photos'] : [];
            if (count($record['photos']) >= G_MAX_PHOTOS) {
                throw new ApiException('這筆紀錄已經有 ' . G_MAX_PHOTOS . ' 張照片了', 409, 'limit');
            }
            $record['photos'][] = $photo;
            $record['updated_at'] = $now;
            $data['records'][$index] = $record;
            return ['photo' => g_public_photo($photo)];
        });

        g_json(['ok' => true] + $result);
    } catch (Throwable $e) {
        @unlink($fullPath);
        @unlink($thumbPath);
        throw $e;
    }
}

function g_api_delete_photo(): void
{
    g_require_post();
    $req = g_json_request();
    $ownerType = (string)($req['owner_type'] ?? '');
    $ownerId = (string)($req['owner_id'] ?? '');
    $photoId = (string)($req['photo_id'] ?? '');
    if (!in_array($ownerType, ['pending', 'record'], true) || !g_valid_id($ownerId) || !g_valid_id($photoId)) {
        g_fail('參數錯誤', 400);
    }

    $removed = g_mutate_data(function (array &$data) use ($ownerType, $ownerId, $photoId): array {
        if ($ownerType === 'pending') {
            $pending = g_normalize_pending($data['pending'] ?? null);
            if ($pending === null || $pending['id'] !== $ownerId) {
                throw new ApiException('這張 ticket 已失效，請重新整理頁面', 409, 'stale');
            }
            $found = null;
            $kept = [];
            foreach ($pending['photos'] as $photo) {
                if (($photo['id'] ?? '') === $photoId && $found === null) {
                    $found = $photo;
                } else {
                    $kept[] = $photo;
                }
            }
            if ($found === null) {
                throw new ApiException('找不到這張照片', 404, 'not_found');
            }
            $pending['photos'] = $kept;
            $pending['updated_at'] = g_now();
            $data['pending'] = $pending;
            return $found;
        }

        $index = null;
        foreach ($data['records'] as $i => $record) {
            if (($record['id'] ?? '') === $ownerId) {
                $index = $i;
                break;
            }
        }
        if ($index === null) {
            throw new ApiException('找不到這筆紀錄', 404, 'not_found');
        }
        $record = $data['records'][$index];
        $found = null;
        $kept = [];
        foreach (($record['photos'] ?? []) as $photo) {
            if (($photo['id'] ?? '') === $photoId && $found === null) {
                $found = $photo;
            } else {
                $kept[] = $photo;
            }
        }
        if ($found === null) {
            throw new ApiException('找不到這張照片', 404, 'not_found');
        }
        $record['photos'] = $kept;
        $record['updated_at'] = g_now();
        $data['records'][$index] = $record;
        return $found;
    });

    g_delete_photos([$removed]);
    g_json(['ok' => true]);
}

function g_api_submit(): void
{
    g_require_post();
    $req = g_json_request();
    $ticketId = (string)($req['ticket_id'] ?? '');
    $meal = (string)($req['meal'] ?? '');
    $glucose = g_validate_glucose($req['glucose'] ?? null);
    if (!g_valid_id($ticketId) || !array_key_exists($meal, g_meals())) {
        g_fail('請選擇餐別並確認 ticket 狀態', 400);
    }
    if ($glucose === null) {
        g_fail('血糖值請填 ' . G_GLUCOSE_HARD_MIN . '–' . G_GLUCOSE_HARD_MAX . ' 的整數', 400);
    }
    $isFasting = $meal === 'fasting';
    $timing = '1h';
    if ($isFasting) {
        $timing = 'fasting';
    } elseif (isset($req['timing'])) {
        $timing = (string)$req['timing'];
        if (!in_array($timing, ['1h', '2h'], true)) {
            g_fail('請選擇餐後1小時或餐後2小時', 400);
        }
    }

    $result = g_mutate_data(function (array &$data) use ($ticketId, $meal, $glucose, $timing, $isFasting): array {
        $pending = g_normalize_pending($data['pending'] ?? null);
        if ($pending === null || $pending['id'] !== $ticketId) {
            throw new ApiException('這張 ticket 已失效，請重新整理頁面', 409, 'stale');
        }
        $now = g_now();
        $mealTime = $pending['meal_time'] ?: $now;
        $date = substr($mealTime, 0, 10);

        $conflict = g_find_record_by_date_meal($data, $date, $meal);
        if ($conflict !== null) {
            // ticket 只建立第一筆讀數；同餐已有紀錄時一律導向編輯頁補另一欄。
            $focus = '';
            $message = '這天的' . g_meal_label($meal) . '已經有紀錄了，請直接編輯那一筆。';
            if (!$isFasting) {
                $hasSlot = g_record_reading_by_type($conflict, $timing) !== null;
                $otherTiming = $timing === '1h' ? '2h' : '1h';
                $focus = $timing;
                $message = $hasSlot
                    ? '這天的' . g_meal_label($meal) . g_timing_label($timing) . '已經有紀錄了，請到編輯頁修改，或補上' . g_timing_label($otherTiming) . '。'
                    : '這天的' . g_meal_label($meal) . '已經有紀錄了，請到編輯頁補上' . g_timing_label($timing) . '的血糖。';
            }
            throw new ApiException(
                $message,
                409,
                'duplicate',
                [
                    'record_id' => $conflict['id'],
                    'edit_url' => 'record.php?id=' . rawurlencode($conflict['id']) . ($focus !== '' ? '&focus=' . rawurlencode($focus) : ''),
                    'timing' => $timing,
                    'focus' => $focus,
                ]
            );
        }

        $record = [
            'id' => g_new_id(),
            'meal' => $meal,
            'meal_time' => $mealTime,
            'photos' => $pending['photos'],
            'created_at' => $now,
            'updated_at' => $now,
        ];
        if ($isFasting) {
            $record['glucose'] = $glucose;
            $record['measurement_time'] = $now;
        } else {
            $record['glucose_1h'] = $timing === '1h' ? $glucose : null;
            $record['measurement_time_1h'] = $timing === '1h' ? $now : null;
            $record['glucose_2h'] = $timing === '2h' ? $glucose : null;
            $record['measurement_time_2h'] = $timing === '2h' ? $now : null;
            // 鏡像欄位：第一筆讀數，供舊格式消費端使用。
            $record['glucose'] = $glucose;
            $record['measurement_time'] = $now;
        }
        $data['records'][] = $record;
        $data['pending'] = null;

        return [
            'record' => g_record_public($record),
            'today_records' => g_records_for_date($data, g_today()),
            'history_url' => g_week_url($mealTime),
        ];
    });

    g_json(['ok' => true] + $result);
}

$action = (string)($_GET['action'] ?? $_POST['action'] ?? '');

try {
    switch ($action) {
        case 'bootstrap':
            g_api_bootstrap();
        case 'discard_pending':
            g_api_discard_pending();
        case 'set_meal':
            g_api_set_meal();
        case 'set_meal_time':
            g_api_set_meal_time();
        case 'upload_photo':
            g_api_upload_photo();
        case 'delete_photo':
            g_api_delete_photo();
        case 'submit':
            g_api_submit();
        default:
            g_fail('未知的操作', 400);
    }
} catch (ApiException $e) {
    g_json(['ok' => false, 'error' => $e->getMessage(), 'code' => $e->errorCode] + $e->extra, $e->status);
} catch (Throwable $e) {
    error_log('[glucose] ' . $e->getMessage());
    g_fail('系統發生錯誤，請稍後再試', 500);
}
