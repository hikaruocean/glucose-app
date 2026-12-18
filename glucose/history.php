<?php
declare(strict_types=1);

require __DIR__ . '/lib.php';
require __DIR__ . '/layout.php';

$weekParam = isset($_GET['week']) && is_string($_GET['week']) ? $_GET['week'] : '';
$weekStart = g_week_start(g_valid_date($weekParam) ? $weekParam : g_today());
$weekEnd = (new DateTimeImmutable($weekStart . ' 00:00:00'))->modify('+6 days')->format('Y-m-d');
$days = g_week_dates($weekStart);
$today = g_today();
$currentWeek = g_week_start($today);
$isCurrent = $weekStart === $currentWeek;
$prevWeek = (new DateTimeImmutable($weekStart . ' 00:00:00'))->modify('-7 days')->format('Y-m-d');
$nextWeek = (new DateTimeImmutable($weekStart . ' 00:00:00'))->modify('+7 days')->format('Y-m-d');
$mealEmoji = ['fasting' => '🌤️', 'breakfast' => '🌅', 'lunch' => '☀️', 'dinner' => '🌙'];
$dow = ['1' => '一', '2' => '二', '3' => '三', '4' => '四', '5' => '五', '6' => '六', '7' => '日'];

$recordIndex = [];
$photoMap = [];
$stats = null;
$loadError = '';

try {
    $data = g_load_data();
    foreach ($data['records'] as $record) {
        $date = g_record_date($record);
        $meal = $record['meal'] ?? '';
        if ($date < $weekStart || $date > $weekEnd || !array_key_exists($meal, g_meals())) {
            continue;
        }
        $previous = $recordIndex[$date][$meal] ?? null;
        if ($previous === null || ($record['updated_at'] ?? '') >= ($previous['updated_at'] ?? '')) {
            $recordIndex[$date][$meal] = $record;
        }
    }
    foreach ($recordIndex as $meals) {
        foreach ($meals as $record) {
            $photos = [];
            foreach (($record['photos'] ?? []) as $photo) {
                $photos[] = [
                    'full_url' => g_photo_url($photo, 'full'),
                    'thumb_url' => g_photo_url($photo, 'thumb'),
                ];
            }
            $photoMap[$record['id']] = $photos;
        }
    }
    $stats = g_week_stats($data['records'], $weekStart, $weekEnd);
} catch (Throwable $e) {
    error_log('[glucose] history: ' . $e->getMessage());
    $loadError = $e->getMessage();
}

g_page_start('本週', 'history', 'history');
?>
<div class="page-heading">
    <h1>這一週的血糖 ♡</h1>
    <p>點空白格補登、點照片放大，點紀錄可以編輯。</p>
</div>

<?php if ($loadError !== ''): ?>
    <section class="card error-card">
        <h2>資料讀取失敗</h2>
        <p><?= g_h($loadError) ?></p>
        <p>請檢查 <code>private/glucose/data.json</code>，或重新整理再試一次。</p>
    </section>
<?php else: ?>
<section class="week-card card">
    <div class="week-nav">
        <a class="week-btn" href="history.php?week=<?= g_h($prevWeek) ?>" aria-label="上一週">‹<span>上一週</span></a>
        <div class="week-title">
            <strong><?= g_h(g_week_label($weekStart)) ?></strong>
            <?php if ($isCurrent): ?><span class="badge">本週</span><?php endif; ?>
        </div>
        <a class="week-btn next" href="history.php?week=<?= g_h($nextWeek) ?>" aria-label="下一週"><span>下一週</span>›</a>
    </div>
    <?php if (!$isCurrent): ?>
        <div class="week-return"><a href="history.php">回到本週</a></div>
    <?php endif; ?>

    <div class="table-scroll">
        <table class="week-table">
            <caption class="sr-only"><?= g_h(g_week_label($weekStart)) ?> 血糖紀錄</caption>
            <thead>
                <tr>
                    <th class="day-col" scope="col">日期</th>
                    <?php foreach (g_meals() as $meal => $label): ?>
                        <th scope="col"><?= g_h($label) ?></th>
                    <?php endforeach; ?>
                </tr>
            </thead>
            <tbody>
            <?php foreach ($days as $day): $isToday = $day === $today; ?>
                <tr class="<?= $isToday ? 'is-today' : '' ?>">
                    <th class="day-col" scope="row">
                        <span class="day-num"><?= g_h(substr($day, 5, 2)) ?>/<?= g_h(substr($day, 8, 2)) ?></span>
                        <span class="dow">（<?= g_h($dow[(new DateTimeImmutable($day . ' 00:00:00'))->format('N')]) ?>）</span>
                        <?php if ($isToday): ?><span class="today-badge">今天</span><?php endif; ?>
                    </th>
                    <?php foreach (g_meals() as $meal => $label): ?>
                        <?php $record = $recordIndex[$day][$meal] ?? null; ?>
                        <td class="meal-cell">
                        <?php if ($record !== null): ?>
                            <?php
                            $mealShort = g_short_time($record['meal_time']);
                            $readings = g_record_readings($record);
                            $photoCount = count($record['photos'] ?? []);
                            $timeWord = g_meal_time_word($meal);
                            $cellCaption = substr($day, 5, 2) . '/' . substr($day, 8, 2) . ' ' . $label . ' · ' . g_readings_summary($record);
                            ?>
                            <div class="cell-inner">
                                <a class="cell-main" href="record.php?id=<?= g_h($record['id']) ?>" aria-label="編輯 <?= g_h(substr($day, 5)) ?> <?= g_h($label) ?> 紀錄">
                                    <?php foreach ($readings as $reading): ?>
                                        <span class="cell-glucose"><span class="cell-timing"><?= g_h(g_timing_short_label((string)$reading['type'])) ?></span><?= (int)$reading['glucose'] ?><small>mg/dL</small></span>
                                    <?php endforeach; ?>
                                    <span class="cell-meal-time"><?= g_h($timeWord) ?> <?= g_h($mealShort) ?></span>
                                    <?php foreach ($readings as $reading): ?>
                                        <?php
                                        $measureTime = (string)($reading['measurement_time'] ?? '');
                                        $measureShort = substr($measureTime, 0, 10) === $day
                                            ? g_short_time($measureTime)
                                            : g_short_datetime($measureTime);
                                        $interval = $meal === 'fasting' || $measureTime === ''
                                            ? null
                                            : g_interval_compact((string)$record['meal_time'], $measureTime);
                                        ?>
                                        <span class="cell-measure">測 <?= g_h($measureShort) ?><?php if ($interval !== null): ?> · 餐後<?= g_h($interval) ?><?php endif; ?></span>
                                    <?php endforeach; ?>
                                </a>
                                <?php if ($photoCount > 0): ?>
                                    <button type="button" class="cell-thumb" data-record-id="<?= g_h($record['id']) ?>" data-index="0" data-caption="<?= g_h($cellCaption) ?>" aria-label="看 <?= g_h($label) ?> 的照片">
                                        <img src="<?= g_h(g_photo_url($record['photos'][0], 'thumb')) ?>" alt="" loading="lazy" decoding="async">
                                        <?php if ($photoCount > 1): ?><span class="thumb-count">+<?= $photoCount - 1 ?></span><?php endif; ?>
                                    </button>
                                <?php endif; ?>
                            </div>
                        <?php else: ?>
                            <div class="cell-empty">
                                <span class="dash">—</span>
                                <?php if ($day <= $today): ?>
                                    <a class="backfill-link" href="<?= g_h('record.php?date=' . $day . '&meal=' . $meal) ?>">＋ 補登</a>
                                <?php endif; ?>
                            </div>
                        <?php endif; ?>
                        </td>
                    <?php endforeach; ?>
                </tr>
            <?php endforeach; ?>
            </tbody>
        </table>
    </div>

    <div class="stats-head">本週統計</div>
    <div class="week-stats">
        <?php foreach (g_meals() as $meal => $label): ?>
            <div class="stat-card">
                <div class="stat-name"><?= $mealEmoji[$meal] ?> <?= g_h($label) ?></div>
                <?php $mealStats = $stats[$meal] ?? []; $hasAnyStat = false; foreach ($mealStats as $typeStat) { if ($typeStat !== null) { $hasAnyStat = true; break; } } ?>
                <?php if (!$hasAnyStat): ?>
                    <div class="stat-none">尚無資料</div>
                <?php elseif ($meal === 'fasting'): ?>
                    <?php $stat = $mealStats['fasting']; ?>
                    <div class="stat-avg"><?= (int)$stat['avg'] ?><small>mg/dL</small></div>
                    <div class="stat-minmax">最高 <?= (int)$stat['max'] ?> · 最低 <?= (int)$stat['min'] ?></div>
                    <div class="stat-count"><?= (int)$stat['count'] ?> 筆</div>
                <?php else: ?>
                    <?php foreach (['1h', '2h'] as $type): $stat = $mealStats[$type] ?? null; ?>
                        <?php if ($stat !== null): ?>
                            <div class="stat-reading">
                                <span class="stat-reading-label"><?= g_h(g_timing_label($type)) ?></span>
                                <span class="stat-avg"><?= (int)$stat['avg'] ?><small>mg/dL</small></span>
                                <span class="stat-minmax">最高 <?= (int)$stat['max'] ?> · 最低 <?= (int)$stat['min'] ?></span>
                                <span class="stat-count"><?= (int)$stat['count'] ?> 筆</span>
                            </div>
                        <?php endif; ?>
                    <?php endforeach; ?>
                <?php endif; ?>
            </div>
        <?php endforeach; ?>
    </div>
</section>

<script>
window.GLUCOSE_PHOTO_MAP = <?= json_encode(
    $photoMap,
    JSON_HEX_TAG | JSON_HEX_AMP | JSON_HEX_APOS | JSON_HEX_QUOT | JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES
) ?: '{}' ?>;
</script>
<?php endif; ?>
<?php
g_page_end();
