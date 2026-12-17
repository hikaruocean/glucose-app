package com.hikaruocean.glucose.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.hikaruocean.glucose.reminder.ReminderScheduler
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * 本地資料儲存：data.json（原子寫入）＋ photos/ 圖片檔。
 * 資料格式沿用 web 版的概念（id、meal_time 字串、{id}-full/-thumb.jpg），
 * 方便未來互相匯入匯出。
 */
class GlucoseStore(private val context: Context) {

    companion object {
        const val MAX_PHOTOS = 10
        const val MAX_FULL_DIM = 1440
        const val MAX_THUMB_DIM = 360
    }

    private val baseDir: File get() = File(context.filesDir, "glucose").apply { mkdirs() }
    val photoDir: File get() = File(baseDir, "photos").apply { mkdirs() }
    val inboxDir: File get() = File(photoDir, "inbox").apply { mkdirs() }
    private val dataFile: File get() = File(baseDir, "data.json")

    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun now(): String = fmt.format(Date())
    fun today(): String = now().substring(0, 10)
    fun newId(): String = UUID.randomUUID().toString().replace("-", "")

    data class Data(val records: List<Record>, val pending: PendingTicket?)

    fun load(): Data {
        if (!dataFile.exists()) return Data(emptyList(), null)
        return try {
            val json = JSONObject(dataFile.readText())
            val records = json.optJSONArray("records")?.let { arr ->
                (0 until arr.length()).map { Record.fromJson(arr.getJSONObject(it)) }
            } ?: emptyList()
            val pending = json.optJSONObject("pending")?.let { PendingTicket.fromJson(it) }
            Data(records, pending)
        } catch (e: Exception) {
            Data(emptyList(), null)
        }
    }

    fun save(data: Data) {
        val json = JSONObject()
        json.put("version", 1)
        json.put("records", JSONArray().apply { data.records.forEach { put(it.toJson()) } })
        json.put("pending", data.pending?.toJson() ?: JSONObject.NULL)
        val tmp = File(dataFile.parentFile, "data.json.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(json.toString(2).toByteArray())
            out.fd.sync()
        }
        if (!tmp.renameTo(dataFile)) {
            dataFile.delete()
            tmp.renameTo(dataFile)
        }
    }

    // ---------- pending ticket ----------

    fun ensurePending(): PendingTicket {
        val data = load()
        data.pending?.let { return it }
        val pending = PendingTicket(newId(), null, null, false, now(), emptyList())
        save(data.copy(pending = pending))
        return pending
    }

    fun setMeal(meal: String) = mutatePending { it.copy(meal = meal) }

    fun setMealTime(time: String) = mutatePending { it.copy(mealTime = time, mealTimeManual = true) }

    private fun mutatePending(transform: (PendingTicket) -> PendingTicket) {
        val data = load()
        val pending = data.pending ?: return
        save(data.copy(pending = transform(pending)))
    }

    /** 新增照片；第一張成功上传且未手動設定過時間時，以現在時間作為用餐時間。 */
    fun addPhoto(source: Uri): Photo? {
        val photo = compressToFiles(source) ?: return null
        mutatePending { p ->
            val newTime = if (p.mealTime == null && !p.mealTimeManual) now() else p.mealTime
            p.copy(photos = p.photos + photo, mealTime = newTime)
        }
        return photo
    }

    fun removePhoto(id: String) {
        mutatePending { p -> p.copy(photos = p.photos.filterNot { it.id == id }) }
        deletePhotoFiles(id)
    }

    fun discardPending() {
        val data = load()
        val pending = data.pending
        save(data.copy(pending = null))
        pending?.photos?.forEach { deletePhotoFiles(it.id) }
    }

    sealed class SubmitResult {
        data class Success(val record: Record) : SubmitResult()
        data class Duplicate(val record: Record) : SubmitResult()
        data object NoPending : SubmitResult()
    }

    /** 同一天同一時段是否已有紀錄（排除自己）。 */
    fun findDuplicate(meal: String, date: String, excludeId: String? = null): Record? =
        load().records.find {
            it.meal == meal &&
                it.mealTime.length >= 10 &&
                it.mealTime.substring(0, 10) == date &&
                it.id != excludeId
        }

    /** 某天的所有紀錄（今天打卡列用）。 */
    fun recordsForDate(date: String): List<Record> =
        load().records.filter { it.mealTime.length >= 10 && it.mealTime.substring(0, 10) == date }

    /** 送出：同一天同一時段只能一筆。 */
    fun submit(glucose: Int): SubmitResult {
        val data = load()
        val pending = data.pending ?: return SubmitResult.NoPending
        val meal = pending.meal ?: return SubmitResult.NoPending
        val mealTime = pending.mealTime ?: now()
        val date = mealTime.substring(0, 10)
        val duplicate = data.records.find { it.meal == meal && it.mealTime.substring(0, 10) == date }
        if (duplicate != null) return SubmitResult.Duplicate(duplicate)
        val record = Record(
            id = pending.id,
            meal = meal,
            glucose = glucose,
            mealTime = mealTime,
            measurementTime = now(),
            photos = pending.photos,
        )
        save(data.copy(records = data.records + record, pending = null))
        ReminderScheduler.scheduleForRecord(context, record)
        return SubmitResult.Success(record)
    }

    // ---------- 補登／編輯／刪除（週報用） ----------

    /**
     * 補登：開一張預選時段與日期的新單。
     * 既有用餐時間設為該日目前的鐘點時間（可再手動改）。
     * 若目前沒有進行中的單（或空白單），直接沿用；否則作廢舊單重開。
     */
    fun startBackfill(meal: String, date: String) {
        val data = load()
        val pending = data.pending
        val clock = now().substring(11)
        if (pending != null && pending.meal == null && pending.photos.isEmpty()) {
            save(data.copy(pending = pending.copy(
                meal = meal,
                mealTime = "$date $clock",
                mealTimeManual = true,
            )))
        } else {
            pending?.photos?.forEach { deletePhotoFiles(it.id) }
            val fresh = PendingTicket(newId(), meal, "$date $clock", true, now(), emptyList())
            save(data.copy(pending = fresh))
        }
    }

    sealed class UpdateResult {
        data class Updated(val record: Record) : UpdateResult()
        data class Duplicate(val record: Record) : UpdateResult()
        data object NotFound : UpdateResult()
    }

    /**
     * 編輯紀錄：可改時段、用餐時間、測量時間、血糖。
     * 同一天同一時段已有別筆紀錄時回傳 Duplicate（對應 web 的 conflict）。
     */
    fun updateRecord(
        id: String,
        glucose: Int,
        meal: String,
        mealTime: String,
        measurementTime: String,
    ): UpdateResult {
        val data = load()
        val old = data.records.find { it.id == id } ?: return UpdateResult.NotFound
        val date = mealTime.substring(0, 10)
        val conflict = data.records.find {
            it.id != id && it.meal == meal &&
                it.mealTime.length >= 10 && it.mealTime.substring(0, 10) == date
        }
        if (conflict != null) return UpdateResult.Duplicate(conflict)
        val updated = old.copy(
            glucose = glucose,
            meal = meal,
            mealTime = mealTime,
            measurementTime = measurementTime,
        )
        save(data.copy(records = data.records.map { if (it.id == id) updated else it }))
        ReminderScheduler.cancelForRecord(context, id)
        ReminderScheduler.scheduleForRecord(context, updated)
        return UpdateResult.Updated(updated)
    }

    /** 替已送出的紀錄加照片（最多 MAX_PHOTOS 張）。 */
    fun addRecordPhoto(recordId: String, source: Uri): Photo? {
        val data = load()
        val record = data.records.find { it.id == recordId } ?: return null
        if (record.photos.size >= MAX_PHOTOS) return null
        val photo = compressToFiles(source) ?: return null
        val updated = record.copy(photos = record.photos + photo)
        save(data.copy(records = data.records.map { if (it.id == recordId) updated else it }))
        return photo
    }

    /** 刪除已送出紀錄的一張照片（檔案一併刪除）。 */
    fun removeRecordPhoto(recordId: String, photoId: String) {
        val data = load()
        val record = data.records.find { it.id == recordId } ?: return
        val updated = record.copy(photos = record.photos.filterNot { it.id == photoId })
        save(data.copy(records = data.records.map { if (it.id == recordId) updated else it }))
        deletePhotoFiles(photoId)
    }

    /** 重新載入某筆紀錄（編輯弹窗同步用）。 */
    fun recordById(id: String): Record? = load().records.find { it.id == id }

    fun deleteRecord(id: String) {
        val data = load()
        val record = data.records.find { it.id == id } ?: return
        save(data.copy(records = data.records.filterNot { it.id == id }))
        record.photos.forEach { deletePhotoFiles(it.id) }
        ReminderScheduler.cancelForRecord(context, id)
    }

    // ---------- photos ----------

    fun photoFile(id: String, full: Boolean): File =
        File(photoDir, "${id}${if (full) "-full" else "-thumb"}.jpg")

    fun deletePhotoFiles(id: String) {
        photoFile(id, true).delete()
        photoFile(id, false).delete()
    }

    private fun compressToFiles(source: Uri): Photo? {
        return try {
            val id = newId()
            val orientation = readOrientation(source)
            val raw = decodeScaled(source, MAX_FULL_DIM) ?: return null
            val rotated = applyOrientation(raw, orientation)
            if (rotated !== raw) raw.recycle()
            val full = scaleTo(rotated, MAX_FULL_DIM)
            FileOutputStream(File(photoDir, "$id-full.jpg")).use { out ->
                full.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            val thumb = scaleTo(full, MAX_THUMB_DIM)
            FileOutputStream(File(photoDir, "$id-thumb.jpg")).use { out ->
                thumb.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
            val width = full.width
            val height = full.height
            if (thumb !== full) thumb.recycle()
            if (full !== rotated) full.recycle()
            rotated.recycle()
            Photo(id, now(), width, height)
        } catch (e: Exception) {
            null
        }
    }

    private fun readOrientation(uri: Uri): Int = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            ExifInterface(input).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    } catch (e: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    private fun decodeScaled(uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleTo(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }
}