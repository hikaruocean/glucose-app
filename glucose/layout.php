<?php
declare(strict_types=1);

function g_page_start(string $title, string $active, string $page, array $options = []): void
{
    $recordId = (string)($options['record_id'] ?? '');
    $extraBody = $recordId !== '' ? ' data-record-id="' . g_h($recordId) . '"' : '';
    ?>
<!DOCTYPE html>
<html lang="zh-TW">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0, viewport-fit=cover">
    <meta name="theme-color" content="#f27bae">
    <title><?= g_h($title) ?> · 血糖小日記</title>
    <link rel="icon" href="favicon.svg" type="image/svg+xml">
    <link rel="stylesheet" href="style.css">
</head>
<body data-page="<?= g_h($page) ?>" data-max-photos="<?= G_MAX_PHOTOS ?>"<?= $extraBody ?>>
    <div class="app-shell">
        <header class="app-header">
            <a class="brand" href="./">
                <span class="brand-emoji" aria-hidden="true">🍓</span>
                <span class="brand-text">血糖小日記</span>
            </a>
            <nav class="tabs" aria-label="主要頁面">
                <a class="tab<?= $active === 'ticket' ? ' is-active' : '' ?>" href="./"<?= $active === 'ticket' ? ' aria-current="page"' : '' ?>>記錄</a>
                <a class="tab<?= $active === 'history' ? ' is-active' : '' ?>" href="history.php"<?= $active === 'history' ? ' aria-current="page"' : '' ?>>本週</a>
            </nav>
        </header>
        <main class="app-main">
    <?php
}

function g_page_end(): void
{
    ?>
        </main>
        <footer class="app-footer">
            <span>🍓 血糖小日記</span>
            <span>資料只存在這台主機</span>
        </footer>
    </div>

    <dialog id="lightbox" class="lightbox" aria-label="餐點照片">
        <div class="lightbox-head">
            <span id="lightbox-caption"></span>
            <button type="button" class="icon-btn" id="lightbox-close" aria-label="關閉">×</button>
        </div>
        <div class="lightbox-body">
            <button type="button" class="lightbox-nav" id="lightbox-prev" aria-label="上一張">‹</button>
            <img id="lightbox-img" alt="餐點照片">
            <button type="button" class="lightbox-nav" id="lightbox-next" aria-label="下一張">›</button>
        </div>
        <div class="lightbox-dots" id="lightbox-dots"></div>
    </dialog>

    <div id="toast" class="toast" role="status" aria-live="polite"></div>
    <script src="app.js" defer></script>
</body>
</html>
    <?php
}
