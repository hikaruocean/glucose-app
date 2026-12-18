<?php
declare(strict_types=1);

date_default_timezone_set('Asia/Taipei');

const G_MAX_PHOTOS = 10;
const G_GLUCOSE_WARN_LOW = 20;
const G_GLUCOSE_WARN_HIGH = 600;
const G_GLUCOSE_HARD_MIN = 1;
const G_GLUCOSE_HARD_MAX = 9999;

final class ApiException extends RuntimeException
{
    public function __construct(
        string $message,
        public int $status = 400,
        public string $errorCode = 'error',
        public array $extra = []
    ) {
        parent::__construct($message);
    }
}

function g_private_dir(): string
{
    return dirname(__DIR__, 1) . '/private/glucose';
}

function g_photos_dir(): string
{
    return g_private_dir() . '/photos';
}

function g_data_file(): string
{
    return g_private_dir() . '/data.json';
}

function g_lock_file(): string
{
    return g_private_dir() . '/data.lock';
}

function g_ensure_storage(): void
{
    $dir = g_private_dir();
    if (!is_dir($dir) && !@mkdir($dir, 0775, true) && !is_dir($dir)) {
        throw new RuntimeException('無法建立資料目錄');
    }
    $photos = g_photos_dir();
    if (!is_dir($photos) && !@mkdir($photos, 0775, true) && !is_dir($photos)) {
        throw new RuntimeException('無法建立照片目錄');
    }
    if (!file_exists(g_data_file())) {
        g_write_data_unlocked(['pending' => null, 'records' => []]);
    }
}

function g_empty_data(): array
{
    return ['pending' => null, 'records' => []];
}

function g_load_data(): array
{
    $raw = @file_get_contents(g_data_file());
    if ($raw === false || trim($raw) === '') {
        return g_empty_data();
    }
    $data = json_decode($raw, true);
    if (!is_array($data)) {
        throw new RuntimeException('資料檔格式錯誤，請檢查 private/glucose/data.json');
    }
    if (!array_key_exists('pending', $data)) {
        $data['pending'] = null;
    }
    if (!is_array($data['records'] ?? null)) {
        $data['records'] = [];
    }
    return $data;
}

function g_write_data_unlocked(array $data): void
{
    $json = json_encode(
        $data,
        JSON_PRETTY_PRINT | JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES
    );
    if ($json === false) {
        throw new RuntimeException('無法編碼資料');
    }
    $tmp = tempnam(g_private_dir(), 'data-');
    if ($tmp === false) {
        throw new RuntimeException('無法建立暫存檔');
    }
    if (file_put_contents($tmp, $json . "\n") === false || !rename($tmp, g_data_file())) {
        @unlink($tmp);
        throw new RuntimeException('無法寫入資料檔');
    }
    @chmod(g_data_file(), 0664);
}

/**
 * 在檔案鎖內讀取、修改、寫回資料。callback 以 reference 接收資料。
 */
function g_mutate_data(callable $fn): mixed
{
    $lock = @fopen(g_lock_file(), 'c');
    if ($lock === false) {
        throw new RuntimeException('無法取得資料鎖定');
    }
    if (!flock($lock, LOCK_EX)) {
        fclose($lock);
        throw new RuntimeException('無法鎖定資料檔');
    }
    try {
        $data = g_load_data();
        $result = $fn($data);
        g_write_data_unlocked($data);
        return $result;
    } finally {
        flock($lock, LOCK_UN);
        fclose($lock);
    }
}

function g_new_id(): string
{
    return bin2hex(random_bytes(16));
}

function g_valid_id(string $id): bool
{
    return preg_match('/^[a-f0-9]{32}$/', $id) === 1;
}

function g_now(): string
{
    return date('Y-m-d H:i:s');
}

function g_today(): string
{
    return date('Y-m-d');
}

function g_meals(): array
{
    return [
        'fasting' => '起床空腹',
        'breakfast' => '早餐',
        'lunch' => '中餐',
        'dinner' => '晚餐',
    ];
}

function g_meal_label(string $meal): string
{
    return g_meals()[$meal] ?? $meal;
}

/**
 * 空腹紀錄沒有「用餐」，時間欄位改稱起床時間。
 */
function g_meal_time_label(string $meal): string
{
    return $meal === 'fasting' ? '起床時間' : '用餐時間';
}

function g_meal_time_word(string $meal): string
{
    return $meal === 'fasting' ? '起床' : '用餐';
}

/**
 * 讀數時距：空腹用 fasting，其餘餐別為餐後 1h／2h。
 */
function g_timing_types(string $meal): array
{
    return $meal === 'fasting' ? ['fasting'] : ['1h', '2h'];
}

function g_timing_label(string $type): string
{
    return match ($type) {
        'fasting' => '空腹',
        '1h' => '餐後1小時',
        '2h' => '餐後2小時',
        default => $type,
    };
}

function g_timing_short_label(string $type): string
{
    return match ($type) {
        'fasting' => '空腹',
        '1h' => '1小時',
        '2h' => '2小時',
        default => $type,
    };
}

/**
 * 將一筆紀錄正規化成讀數清單：[{type, glucose, measurement_time}]。
 * 空腹紀錄只有 fasting 一筆；非空腹優先使用 glucose_1h／glucose_2h，
 * 舊紀錄（只有 glucose／measurement_time）一律歸類為餐後 1 小時。
 */
function g_record_readings(array $record): array
{
    $meal = (string)($record['meal'] ?? '');
    if ($meal === 'fasting') {
        $glucose = g_validate_glucose($record['glucose'] ?? null);
        if ($glucose === null) {
            return [];
        }
        $measureTime = $record['measurement_time'] ?? null;
        return [[
            'type' => 'fasting',
            'glucose' => $glucose,
            'measurement_time' => is_string($measureTime) && $measureTime !== '' ? $measureTime : null,
        ]];
    }

    $readings = [];
    foreach (['1h', '2h'] as $type) {
        $glucose = g_validate_glucose($record['glucose_' . $type] ?? null);
        if ($glucose === null) {
            continue;
        }
        $measureTime = $record['measurement_time_' . $type] ?? null;
        $readings[] = [
            'type' => $type,
            'glucose' => $glucose,
            'measurement_time' => is_string($measureTime) && $measureTime !== '' ? $measureTime : null,
        ];
    }
    if ($readings !== []) {
        return $readings;
    }

    // 舊資料：只有單一 glucose／measurement_time，全部歸入餐後 1 小時。
    $glucose = g_validate_glucose($record['glucose'] ?? null);
    if ($glucose === null) {
        return [];
    }
    $measureTime = $record['measurement_time'] ?? null;
    return [[
        'type' => '1h',
        'glucose' => $glucose,
        'measurement_time' => is_string($measureTime) && $measureTime !== '' ? $measureTime : null,
    ]];
}

function g_readings_by_type(array $readings): array
{
    $byType = [];
    foreach ($readings as $reading) {
        $byType[(string)$reading['type']] = $reading;
    }
    return $byType;
}

function g_record_reading_by_type(array $record, string $type): ?array
{
    $byType = g_readings_by_type(g_record_readings($record));
    return $byType[$type] ?? null;
}

function g_readings_summary(array $record): string
{
    $parts = [];
    foreach (g_record_readings($record) as $reading) {
        $parts[] = g_timing_label((string)$reading['type']) . ' ' . $reading['glucose'] . ' mg/dL';
    }
    return implode('、', $parts);
}

function g_valid_date(string $date): bool
{
    if (!preg_match('/^\d{4}-\d{2}-\d{2}$/', $date)) {
        return false;
    }
    $d = DateTimeImmutable::createFromFormat('!Y-m-d', $date);
    return $d !== false && $d->format('Y-m-d') === $date;
}

function g_combine_datetime(string $date, string $time): ?string
{
    if (!g_valid_date($date)) {
        return null;
    }
    $time = trim($time);
    if (!preg_match('/^\d{2}:\d{2}(:\d{2})?$/', $time)) {
        return null;
    }
    $full = strlen($time) === 5 ? $time . ':00' : $time;
    $value = $date . ' ' . $full;
    $d = DateTimeImmutable::createFromFormat('!Y-m-d H:i:s', $value);
    if ($d === false || $d->format('Y-m-d H:i:s') !== $value) {
        return null;
    }
    return $value;
}

function g_normalize_datetime(string $value): ?string
{
    $value = trim(str_replace('T', ' ', $value));
    if (!preg_match('/^(\d{4}-\d{2}-\d{2})[ ](\d{2}:\d{2})(:\d{2})?$/', $value, $m)) {
        return null;
    }
    $full = $m[1] . ' ' . $m[2] . ($m[3] ?? ':00');
    return g_combine_datetime($m[1], substr($full, 11));
}

function g_record_date(array $record): string
{
    return substr((string)($record['meal_time'] ?? ''), 0, 10);
}

function g_find_record_by_id(array $data, string $id): ?array
{
    foreach ($data['records'] as $record) {
        if (($record['id'] ?? '') === $id) {
            return $record;
        }
    }
    return null;
}

function g_find_record_by_date_meal(array $data, string $date, string $meal, ?string $excludeId = null): ?array
{
    $found = null;
    foreach ($data['records'] as $record) {
        if (g_record_date($record) !== $date || ($record['meal'] ?? '') !== $meal) {
            continue;
        }
        if ($excludeId !== null && ($record['id'] ?? '') === $excludeId) {
            continue;
        }
        if ($found === null || ($record['updated_at'] ?? '') > ($found['updated_at'] ?? '')) {
            $found = $record;
        }
    }
    return $found;
}

function g_records_for_date(array $data, string $date): array
{
    $out = array_fill_keys(array_keys(g_meals()), null);
    foreach ($data['records'] as $record) {
        $meal = $record['meal'] ?? '';
        if (g_record_date($record) !== $date || !array_key_exists($meal, $out)) {
            continue;
        }
        $current = $out[$meal];
        if ($current === null || ($record['updated_at'] ?? '') > ($current['updated_at'] ?? '')) {
            $out[$meal] = $record;
        }
    }
    $public = [];
    foreach ($out as $meal => $record) {
        if ($record === null) {
            $public[$meal] = null;
            continue;
        }
        $readings = g_record_readings($record);
        $byType = g_readings_by_type($readings);
        $primary = $readings[0] ?? null;
        $public[$meal] = [
            'id' => $record['id'],
            'glucose' => $primary['glucose'] ?? null,
            'glucose_1h' => $byType['1h']['glucose'] ?? null,
            'glucose_2h' => $byType['2h']['glucose'] ?? null,
            'meal_time' => $record['meal_time'],
            'measurement_time' => $primary['measurement_time'] ?? ($record['measurement_time'] ?? null),
            'measurement_time_1h' => $byType['1h']['measurement_time'] ?? null,
            'measurement_time_2h' => $byType['2h']['measurement_time'] ?? null,
            'readings' => $readings,
        ];
    }
    return $public;
}

function g_photo_url(array $photo, string $size = 'thumb'): string
{
    $id = (string)($photo['id'] ?? '');
    $size = $size === 'full' ? 'full' : 'thumb';
    return 'photo.php?id=' . rawurlencode($id) . '&size=' . $size;
}

function g_public_photo(array $photo): array
{
    return [
        'id' => $photo['id'],
        'uploaded_at' => $photo['uploaded_at'] ?? null,
        'width' => $photo['width'] ?? null,
        'height' => $photo['height'] ?? null,
        'full_url' => g_photo_url($photo, 'full'),
        'thumb_url' => g_photo_url($photo, 'thumb'),
    ];
}

function g_delete_photos(array $photos): void
{
    foreach ($photos as $photo) {
        $id = (string)($photo['id'] ?? '');
        if (!g_valid_id($id)) {
            continue;
        }
        @unlink(g_photos_dir() . '/' . $id . '-full.jpg');
        @unlink(g_photos_dir() . '/' . $id . '-thumb.jpg');
    }
}

function g_new_pending(): array
{
    $now = g_now();
    return [
        'id' => g_new_id(),
        'created_at' => $now,
        'meal' => null,
        'meal_time' => null,
        'meal_time_manual' => false,
        'photos' => [],
        'updated_at' => $now,
    ];
}

function g_normalize_pending(?array $pending): ?array
{
    if ($pending === null) {
        return null;
    }
    $now = g_now();
    return [
        'id' => $pending['id'] ?? g_new_id(),
        'created_at' => $pending['created_at'] ?? $now,
        'meal' => $pending['meal'] ?? null,
        'meal_time' => $pending['meal_time'] ?? null,
        'meal_time_manual' => (bool)($pending['meal_time_manual'] ?? false),
        'photos' => is_array($pending['photos'] ?? null) ? $pending['photos'] : [],
        'updated_at' => $pending['updated_at'] ?? $now,
    ];
}

function g_bootstrap_payload(array $data): array
{
    $today = g_today();
    $pending = g_normalize_pending($data['pending'] ?? null);
    if ($pending === null) {
        $pending = g_new_pending();
    }
    $mealDate = !empty($pending['meal_time']) ? substr($pending['meal_time'], 0, 10) : $today;

    return [
        'now' => g_now(),
        'today' => $today,
        'pending' => [
            'id' => $pending['id'],
            'created_at' => $pending['created_at'],
            'created_date' => substr($pending['created_at'], 0, 10),
            'is_old' => substr($pending['created_at'], 0, 10) < $today,
            'meal' => $pending['meal'],
            'meal_time' => $pending['meal_time'],
            'meal_time_manual' => $pending['meal_time_manual'],
            'meal_date' => $mealDate,
            'photos' => array_map('g_public_photo', $pending['photos']),
        ],
        'records_for_pending_date' => g_records_for_date($data, $mealDate),
        'today_records' => g_records_for_date($data, $today),
        'max_photos' => G_MAX_PHOTOS,
    ];
}

function g_record_public(array $record): array
{
    $readings = g_record_readings($record);
    $byType = g_readings_by_type($readings);
    $primary = $readings[0] ?? null;
    return [
        'id' => $record['id'],
        'meal' => $record['meal'],
        'meal_label' => g_meal_label($record['meal']),
        'glucose' => $primary['glucose'] ?? null,
        'glucose_1h' => $byType['1h']['glucose'] ?? null,
        'glucose_2h' => $byType['2h']['glucose'] ?? null,
        'meal_time' => $record['meal_time'],
        'measurement_time' => $primary['measurement_time'] ?? ($record['measurement_time'] ?? null),
        'measurement_time_1h' => $byType['1h']['measurement_time'] ?? null,
        'measurement_time_2h' => $byType['2h']['measurement_time'] ?? null,
        'readings' => $readings,
        'photos' => array_map('g_public_photo', $record['photos'] ?? []),
    ];
}

function g_week_start(string $date): string
{
    if (!g_valid_date($date)) {
        $date = g_today();
    }
    $d = new DateTimeImmutable($date . ' 00:00:00');
    $n = (int)$d->format('N');
    return $d->modify('-' . ($n - 1) . ' days')->format('Y-m-d');
}

function g_week_dates(string $start): array
{
    $d = new DateTimeImmutable($start . ' 00:00:00');
    $out = [];
    for ($i = 0; $i < 7; $i++) {
        $out[] = $d->modify('+' . $i . ' days')->format('Y-m-d');
    }
    return $out;
}

function g_week_label(string $start): string
{
    $a = new DateTimeImmutable($start . ' 00:00:00');
    $b = $a->modify('+6 days');
    return $a->format('Y/m/d') . ' – ' . $b->format('m/d');
}

function g_week_url(string $date): string
{
    return 'history.php?week=' . rawurlencode(g_week_start($date));
}

/**
 * 回傳 [meal][type] → 統計或 null。空腹只有 fasting，其餘餐別分 1h／2h。
 */
function g_week_stats(array $records, string $start, string $end): array
{
    $values = [];
    foreach (g_meals() as $meal => $label) {
        foreach (g_timing_types($meal) as $type) {
            $values[$meal][$type] = [];
        }
    }
    foreach ($records as $record) {
        $date = g_record_date($record);
        $meal = $record['meal'] ?? '';
        if ($date < $start || $date > $end || !isset($values[$meal])) {
            continue;
        }
        foreach (g_record_readings($record) as $reading) {
            $type = (string)$reading['type'];
            if (isset($values[$meal][$type])) {
                $values[$meal][$type][] = (int)$reading['glucose'];
            }
        }
    }
    $stats = [];
    foreach ($values as $meal => $byTypeValues) {
        foreach ($byTypeValues as $type => $list) {
            if (!$list) {
                $stats[$meal][$type] = null;
                continue;
            }
            $stats[$meal][$type] = [
                'avg' => (int)round(array_sum($list) / count($list)),
                'max' => max($list),
                'min' => min($list),
                'count' => count($list),
            ];
        }
    }
    return $stats;
}

function g_interval_compact(string $mealTime, string $measureTime): ?string
{
    $a = strtotime($mealTime);
    $b = strtotime($measureTime);
    if ($a === false || $b === false || $b < $a) {
        return null;
    }
    $minutes = intdiv($b - $a, 60);
    if ($minutes < 1) {
        return '不到1分';
    }
    $h = intdiv($minutes, 60);
    $m = $minutes % 60;
    if ($h > 0) {
        return $h . 'h' . ($m > 0 ? sprintf('%02d', $m) . 'm' : '');
    }
    return $m . 'm';
}

function g_short_time(?string $value): string
{
    if (!$value) {
        return '';
    }
    return substr($value, 11, 5);
}

function g_short_datetime(?string $value): string
{
    if (!$value) {
        return '';
    }
    return substr($value, 5, 2) . '/' . substr($value, 8, 2) . ' ' . substr($value, 11, 5);
}

function g_h(mixed $value): string
{
    return htmlspecialchars((string)$value, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
}

function g_json(mixed $payload, int $status = 200): never
{
    http_response_code($status);
    header('Content-Type: application/json; charset=utf-8');
    header('Cache-Control: no-store, no-cache, must-revalidate');
    header('X-Content-Type-Options: nosniff');
    echo json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

function g_fail(string $message, int $status = 400, array $extra = []): never
{
    g_json(['ok' => false, 'error' => $message] + $extra, $status);
}

function g_require_post(): void
{
    if (($_SERVER['REQUEST_METHOD'] ?? 'GET') !== 'POST') {
        g_fail('這個操作只接受 POST', 405);
    }
}

function g_json_request(): array
{
    $raw = file_get_contents('php://input');
    if ($raw === false || trim($raw) === '') {
        return [];
    }
    if (strlen($raw) > 200000) {
        g_fail('請求內容過大', 413);
    }
    $data = json_decode($raw, true);
    if (!is_array($data)) {
        g_fail('請求格式錯誤', 400);
    }
    return $data;
}

function g_validate_glucose(mixed $value): ?int
{
    if (is_int($value)) {
        $n = $value;
    } elseif (is_string($value) && preg_match('/^\d{1,4}$/', trim($value))) {
        $n = (int)trim($value);
    } else {
        return null;
    }
    if ($n < G_GLUCOSE_HARD_MIN || $n > G_GLUCOSE_HARD_MAX) {
        return null;
    }
    return $n;
}

g_ensure_storage();
