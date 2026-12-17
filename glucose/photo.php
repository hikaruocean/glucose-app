<?php
declare(strict_types=1);

require __DIR__ . '/lib.php';

$id = (string)($_GET['id'] ?? '');
$size = ($_GET['size'] ?? 'thumb') === 'full' ? 'full' : 'thumb';

if (!g_valid_id($id)) {
    http_response_code(400);
    header('Content-Type: text/plain; charset=utf-8');
    exit('bad request');
}

$path = g_photos_dir() . '/' . $id . '-' . $size . '.jpg';
if (!is_file($path)) {
    http_response_code(404);
    header('Content-Type: text/plain; charset=utf-8');
    exit('not found');
}

header('Content-Type: image/jpeg');
header('Content-Length: ' . (string)filesize($path));
header('Cache-Control: public, max-age=31536000, immutable');
header('X-Content-Type-Options: nosniff');
readfile($path);
