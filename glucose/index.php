<?php
declare(strict_types=1);

require __DIR__ . '/lib.php';
require __DIR__ . '/layout.php';

g_page_start('記錄', 'ticket', 'ticket');
?>
<div id="ticket-root" class="ticket-root">
    <section class="card loading-card">
        <div class="loading-heart" aria-hidden="true">🍓</div>
        <p>正在準備今天的記錄…</p>
    </section>
</div>
<noscript>
    <section class="card">
        <h2>需要開啟 JavaScript</h2>
        <p>這個頁面需要 JavaScript 才能拍照、上傳與儲存記錄，請在瀏覽器設定中開啟後重新整理。</p>
    </section>
</noscript>
<?php
g_page_end();
