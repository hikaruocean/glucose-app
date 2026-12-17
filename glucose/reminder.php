<?php
declare(strict_types=1);

require __DIR__ . '/lib.php';
require __DIR__ . '/layout.php';

/**
 * 產生「用餐後 N 分鐘量血糖」的行事曆檔（含鬧鐘）。
 * 時間使用浮動時區（floating time），由手機依當地時區顯示。
 */

function g_reminder_error(string $message, int $status = 400): never
{
    http_response_code($status);
    g_page_start('提醒', 'ticket', 'ticket');
    ?>
    <section class="card">
        <h2>無法建立提醒</h2>
        <p><?= g_h($message) ?></p>
        <p><a class="text-link" href="./">回記錄頁</a></p>
    </section>
    <?php
    g_page_end();
    exit;
}

function g_reminder_offset_label(int $minutes): string
{
    if ($minutes % 60 === 0) {
        return ($minutes / 60) . ' 小時';
    }
    if ($minutes > 60) {
        return intdiv($minutes, 60) . ' 小時 ' . ($minutes % 60) . ' 分';
    }
    return $minutes . ' 分鐘';
}

function g_ics_escape(string $value): string
{
    return str_replace(
        ['\\', ';', ',', "\r\n", "\n", "\r"],
        ['\\\\', '\\;', '\\,', '\\n', '\\n', '\\n'],
        $value
    );
}

function g_ics_fold(string $line): string
{
    $chars = preg_split('//u', $line, -1, PREG_SPLIT_NO_EMPTY);
    if ($chars === false) {
        return $line;
    }
    $out = '';
    $current = '';
    $limit = 73;
    foreach ($chars as $char) {
        if (strlen($current) + strlen($char) > $limit) {
            $out .= $current . "\r\n ";
            $current = '';
            $limit = 72;
        }
        $current .= $char;
    }
    return $out . $current;
}

$id = (string)($_GET['id'] ?? '');
$minutes = (int)($_GET['min'] ?? 0);

if ($minutes < 15 || $minutes > 480) {
    g_reminder_error('提醒時間必須介於 15 分鐘到 8 小時之間。');
}

$mealTime = null;
$meal = '';

if (g_valid_id($id)) {
    $data = g_load_data();
    $pending = g_normalize_pending($data['pending'] ?? null);
    if ($pending !== null && $pending['id'] === $id) {
        $mealTime = $pending['meal_time'];
        $meal = (string)($pending['meal'] ?? '');
    } else {
        $record = g_find_record_by_id($data, $id);
        if ($record !== null) {
            $mealTime = $record['meal_time'] ?? null;
            $meal = (string)($record['meal'] ?? '');
        }
    }
}

if ($meal === 'fasting') {
    g_reminder_error('起床空腹不需要餐後提醒。');
}

if ($mealTime === null || g_normalize_datetime((string)$mealTime) === null) {
    g_reminder_error('這筆紀錄還沒有用餐時間，請先加照片或手動設定用餐時間。', 404);
}

$base = strtotime((string)$mealTime);
if ($base === false) {
    g_reminder_error('用餐時間格式有誤。');
}

$target = $base + $minutes * 60;
$end = $target + 15 * 60;
$offsetLabel = g_reminder_offset_label($minutes);
$mealLabel = $meal !== '' ? g_meal_label($meal) : '用餐';
$summary = '量血糖（' . $mealLabel . '後 ' . $offsetLabel . '）';
$description = '用餐時間 ' . substr((string)$mealTime, 5, 2) . '/'
    . substr((string)$mealTime, 8, 2) . ' ' . substr((string)$mealTime, 11, 5)
    . '。量完記得回血糖小日記記錄結果。';

$lines = [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'PRODID:-//Glucose Diary//ZH-TW//EN',
    'CALSCALE:GREGORIAN',
    'METHOD:PUBLISH',
    'X-WR-TIMEZONE:Asia/Taipei',
    'BEGIN:VEVENT',
    'UID:' . $id . '-' . $minutes . '@glucose-diary',
    'DTSTAMP:' . gmdate('Ymd\THis\Z'),
    'DTSTART:' . date('Ymd\THis', $target),
    'DTEND:' . date('Ymd\THis', $end),
    'SUMMARY:' . g_ics_escape($summary),
    'DESCRIPTION:' . g_ics_escape($description),
    'TRANSP:TRANSPARENT',
    'BEGIN:VALARM',
    'ACTION:DISPLAY',
    'DESCRIPTION:' . g_ics_escape('量血糖囉｜' . $summary),
    'TRIGGER:PT0M',
    'END:VALARM',
    'END:VEVENT',
    'END:VCALENDAR',
];

$ics = implode("\r\n", array_map('g_ics_fold', $lines)) . "\r\n";

header('Content-Type: text/calendar; charset=utf-8');
header('Content-Disposition: inline; filename="glucose-reminder.ics"');
header('Cache-Control: no-store, no-cache, must-revalidate');
header('X-Content-Type-Options: nosniff');
echo $ics;
