package ru.kwt39.cardmaker

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max

data class SpecItem(val label: String, val value: String)

object CardGenerator {
    const val CARD_WIDTH = 1200
    const val CARD_HEIGHT = 900
    private const val PHOTO_AREA_WIDTH = 680f

    fun loadCorrectedBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
            var sampleSize = 1
            while (opts.outWidth / sampleSize > 2000 || opts.outHeight / sampleSize > 2000) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val rotation = context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f

            if (rotation == 0f) rawBitmap else {
                val matrix = Matrix().apply { postRotate(rotation) }
                val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                if (rotated != rawBitmap) rawBitmap.recycle()
                rotated
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun generateCard(
        sourcePhoto: Bitmap?,
        title: String,
        specs: List<SpecItem>,
        photoScale: Float = 1f,
        photoOffsetX: Float = 0f,
        photoOffsetY: Float = 0f
    ): Bitmap {
        val result = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)

        val bgDark = Color.parseColor("#0D1117")
        val cardSurface = Color.parseColor("#161B22")
        val borderStroke = Color.parseColor("#26303D")
        val mintAccent = Color.parseColor("#00E5A0")
        val textPrimary = Color.parseColor("#F0F6FC")
        val textSecondary = Color.parseColor("#8B949E")

        canvas.drawColor(bgDark)

        // 1. Левая область: фото товара (680 x 900)
        canvas.save()
        canvas.clipRect(0f, 0f, PHOTO_AREA_WIDTH, CARD_HEIGHT.toFloat())
        if (sourcePhoto != null) {
            val baseScale = max(
                PHOTO_AREA_WIDTH / sourcePhoto.width.toFloat(),
                CARD_HEIGHT.toFloat() / sourcePhoto.height.toFloat()
            )
            val totalScale = baseScale * photoScale.coerceIn(0.8f, 3.0f)
            val drawnW = sourcePhoto.width * totalScale
            val drawnH = sourcePhoto.height * totalScale
            val left = (PHOTO_AREA_WIDTH - drawnW) / 2f + photoOffsetX * PHOTO_AREA_WIDTH
            val top = (CARD_HEIGHT - drawnH) / 2f + photoOffsetY * CARD_HEIGHT

            val matrix = Matrix().apply {
                postScale(totalScale, totalScale)
                postTranslate(left, top)
            }
            val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(sourcePhoto, matrix, photoPaint)
        } else {
            val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardSurface }
            canvas.drawRect(0f, 0f, PHOTO_AREA_WIDTH, CARD_HEIGHT.toFloat(), placeholderPaint)
            val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textSecondary
                textSize = 30f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Выберите или сфотографируйте товар", PHOTO_AREA_WIDTH / 2f, CARD_HEIGHT / 2f, hintPaint)
        }
        canvas.restore()

        // 2. Вертикальная мятная разделительная линия
        val dividerPaint = Paint().apply { color = mintAccent }
        canvas.drawRect(PHOTO_AREA_WIDTH, 0f, PHOTO_AREA_WIDTH + 4f, CARD_HEIGHT.toFloat(), dividerPaint)

        // 3. Правая панель 39kWt
        val panelLeft = PHOTO_AREA_WIDTH + 4f
        val panelPad = 36f
        val contentLeft = panelLeft + panelPad
        val contentWidth = (CARD_WIDTH - contentLeft - panelPad).toInt()

        val badgeRect = RectF(contentLeft, 36f, contentLeft + 168f, 84f)
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#132A24") }
        val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mintAccent
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(badgeRect, 12f, 12f, badgeBgPaint)
        canvas.drawRoundRect(badgeRect, 12f, 12f, badgeBorderPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mintAccent
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("39 kWt", badgeRect.centerX(), badgeRect.centerY() + 10f, brandPaint)

        // Заголовок товара
        val safeTitle = title.trim().ifEmpty { "Наименование товара" }
        val titleSize = when {
            safeTitle.length > 42 -> 34f
            safeTitle.length > 26 -> 40f
            else -> 46f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = titleSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleLayout = StaticLayout.Builder
            .obtain(safeTitle, 0, safeTitle.length, titlePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1f)
            .setMaxLines(3)
            .build()

        canvas.save()
        canvas.translate(contentLeft, 114f)
        titleLayout.draw(canvas)
        canvas.restore()

        // Плашки характеристик (до 4 штук)
        val validSpecs = specs.filter { it.label.isNotBlank() || it.value.isNotBlank() }.take(4)
        var currentY = 114f + titleLayout.height + 34f
        if (currentY < 280f) currentY = 280f

        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardSurface }
        val boxStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderStroke
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mintAccent }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondary
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 31f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val boxHeight = 118f
        val boxGap = 18f

        validSpecs.forEach { spec ->
            if (currentY + boxHeight <= CARD_HEIGHT - 28f) {
                val rect = RectF(contentLeft, currentY, CARD_WIDTH - panelPad, currentY + boxHeight)
                canvas.drawRoundRect(rect, 18f, 18f, boxPaint)
                canvas.drawRoundRect(rect, 18f, 18f, boxStrokePaint)

                val stripRect = RectF(contentLeft + 14f, currentY + 22f, contentLeft + 20f, currentY + boxHeight - 22f)
                canvas.drawRoundRect(stripRect, 3f, 3f, dotPaint)

                val textX = contentLeft + 36f
                val lbl = spec.label.trim().ifEmpty { "Параметр" }
                val valTxt = spec.value.trim().ifEmpty { "—" }

                canvas.drawText(lbl, textX, currentY + 44f, labelPaint)
                canvas.drawText(valTxt, textX, currentY + 88f, valuePaint)

                currentY += boxHeight + boxGap
            }
        }

        return result
    }

    fun saveToGallery(context: Context, bitmap: Bitmap, title: String): Uri? {
        val cleanName = title.trim()
            .replace(Regex("[^a-zA-Zа-яА-Я0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(30)
            .ifEmpty { "Card" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "39kWt_${cleanName}_$stamp.jpg"

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/39kWt_Cards")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
                uri
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "39kWt_Cards"
                )
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                }
                Uri.fromFile(file)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun shareBitmap(context: Context, bitmap: Bitmap) {
        try {
            val cacheDir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
            val file = File(cacheDir, "39kWt_share_card.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Отправить карточку 39kWt"))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
