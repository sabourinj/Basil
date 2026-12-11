package com.basil.grocyscanner.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.basil.grocyscanner.MainActivity
import com.basil.grocyscanner.R
import com.basil.grocyscanner.domain.model.ExpirationHelper
import com.basil.grocyscanner.domain.model.InventoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class LowStockNotifier(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "basil_low_stock"
        const val CHANNEL_ID_EXPIRING = "basil_expiring_soon"
        const val EXTRA_OPEN_RESTOCK = "extra_open_restock"
        private const val SUMMARY_NOTIFICATION_ID = 4200
        private const val EXPIRING_NOTIFICATION_ID = 4201
        private const val BANNER_WIDTH = 960
        private const val BANNER_HEIGHT = 480
        private const val IMAGE_LOAD_TIMEOUT_MS = 4_000L
        private const val PILL_HEIGHT = 54f
    }

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val lowStockChannel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_low_stock_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notification_channel_low_stock_desc)
            }

            val expiringChannel = NotificationChannel(
                CHANNEL_ID_EXPIRING,
                context.getString(R.string.notification_channel_expiring_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notification_channel_expiring_desc)
            }

            manager.createNotificationChannel(lowStockChannel)
            manager.createNotificationChannel(expiringChannel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    suspend fun notifyItemLowStock(item: InventoryItem) {
        if (!item.hasDefinedMinimum || !item.isLowStock || !hasNotificationPermission()) return
        ensureChannel()

        val photo = loadProductBitmap(item.imageUrl, sizePx = 320)
        val banner = withContext(Dispatchers.Default) {
            renderSingleLowStockCard(item = item, photo = photo)
        }

        val title = if (item.quantity <= 0) {
            "Out of stock: ${item.name}"
        } else {
            "Running low: ${item.name}"
        }
        val body = "${item.effectiveLocationName} • ${item.quantity} ${item.unit} left (min ${item.lowStockThreshold})"
        val accentColor = if (item.quantity <= 0) Color.parseColor("#D9383A") else Color.parseColor("#D97706")

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_basil)
            .setColor(accentColor)
            .setContentTitle(title)
            .setContentText(body)
            .setLargeIcon(photo ?: renderAvatarThumbnail(item.name, accentColor))
            .setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(banner)
                    .bigLargeIcon(null as Bitmap?)
                    .setSummaryText(body),
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(createRestockPendingIntent(requestCode = 101))

        try {
            NotificationManagerCompat.from(context).notify((item.id.hashCode() and 0x0FFFFFFF) + 1000, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked between check and notify
        }
    }

    suspend fun notifyLowStockSummary(lowItems: List<InventoryItem>) {
        val alertItems = lowItems
            .filter { it.hasDefinedMinimum && it.isLowStock }
            .distinctBy { it.productKey }
            .sortedWith(compareBy<InventoryItem> { it.quantity }.thenBy { it.name.lowercase() })
        if (alertItems.isEmpty() || !hasNotificationPermission()) return
        ensureChannel()

        if (alertItems.size == 1) {
            val single = alertItems.first()
            val photo = loadProductBitmap(single.imageUrl, sizePx = 320)
            val banner = withContext(Dispatchers.Default) {
                renderSingleLowStockCard(item = single, photo = photo)
            }
            val title = if (single.quantity <= 0) {
                "Out of stock: ${single.name}"
            } else {
                "1 item running low: ${single.name}"
            }
            val body = "${single.effectiveLocationName} • ${single.quantity} ${single.unit} left (min ${single.lowStockThreshold})"
            val accentColor = if (single.quantity <= 0) Color.parseColor("#D9383A") else Color.parseColor("#D97706")

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_basil)
                .setColor(accentColor)
                .setContentTitle(title)
                .setContentText(body)
                .setLargeIcon(photo ?: renderAvatarThumbnail(single.name, accentColor))
                .setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(banner)
                        .bigLargeIcon(null as Bitmap?)
                        .setSummaryText(body),
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(createRestockPendingIntent(requestCode = 102))
                .build()

            try {
                NotificationManagerCompat.from(context).notify(SUMMARY_NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
                // Permission revoked
            }
            return
        }

        val featuredItems = alertItems.take(3)
        val featuredBitmaps = loadProductBitmaps(featuredItems)
        val banner = withContext(Dispatchers.Default) {
            renderMultiLowStockCollage(
                featuredItems = featuredItems,
                featuredBitmaps = featuredBitmaps,
                totalCount = alertItems.size,
            )
        }

        val title = "${alertItems.size} items running low in Basil"
        // A picture notification shows one line of text collapsed and one expanded,
        // so neither tries to list items: the picture names them.
        val firstLow = alertItems.first()
        val contentText = "${if (firstLow.quantity <= 0) "Out of stock" else "Running low"}: ${firstLow.name}"
        val outCount = alertItems.count { it.quantity <= 0 }
        val summaryText = listOfNotNull(
            "$outCount out of stock".takeIf { outCount > 0 },
            "${alertItems.size - outCount} running low".takeIf { alertItems.size > outCount },
        ).joinToString(" · ")
        val firstPhoto = featuredBitmaps.firstOrNull { it != null }
            ?: renderAvatarThumbnail(featuredItems.first().name, Color.parseColor("#D97706"))

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_basil)
            .setColor(Color.parseColor("#D97706"))
            .setContentTitle(title)
            .setContentText(contentText)
            .setLargeIcon(firstPhoto)
            .setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(banner)
                    .bigLargeIcon(null as Bitmap?)
                    .setSummaryText(summaryText),
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(createRestockPendingIntent(requestCode = 103))
            .build()

        try {
            NotificationManagerCompat.from(context).notify(SUMMARY_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked
        }
    }

    suspend fun notifyExpiringSoonSummary(
        items: List<InventoryItem>,
        windowDays: Int,
        todayMillis: Long = System.currentTimeMillis(),
    ) {
        val expiringWithDays = items
            .filter { ExpirationHelper.isExpiringSoon(it, windowDays, todayMillis) }
            .mapNotNull { item ->
                val days = ExpirationHelper.daysUntilExpiration(item.bestBeforeDate, todayMillis)
                days?.let { item to it }
            }
            .sortedWith(compareBy<Pair<InventoryItem, Int>> { it.second }.thenBy { it.first.name.lowercase() })

        if (expiringWithDays.isEmpty() || !hasNotificationPermission()) return
        ensureChannel()

        val hasExpired = expiringWithDays.any { it.second < 0 }
        val accentColor = if (hasExpired) Color.parseColor("#DC2626") else Color.parseColor("#EA580C")

        if (expiringWithDays.size == 1) {
            val (item, daysUntil) = expiringWithDays.first()
            val photo = loadProductBitmap(item.imageUrl, sizePx = 320)
            val banner = withContext(Dispatchers.Default) {
                renderSingleExpiringCard(item = item, daysUntil = daysUntil, photo = photo)
            }
            val statusLabel = ExpirationHelper.formatExpirationLabel(daysUntil)
            val title = "$statusLabel: ${item.name}"
            val body = "${item.effectiveLocationName} • ${item.quantity} ${item.unit} • Best before ${item.bestBeforeDate}"

            val notification = NotificationCompat.Builder(context, CHANNEL_ID_EXPIRING)
                .setSmallIcon(R.drawable.ic_stat_basil)
                .setColor(accentColor)
                .setContentTitle(title)
                .setContentText(body)
                .setLargeIcon(photo ?: renderAvatarThumbnail(item.name, accentColor))
                .setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(banner)
                        .bigLargeIcon(null as Bitmap?)
                        .setSummaryText(body),
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(createRestockPendingIntent(requestCode = 201))
                .build()

            try {
                NotificationManagerCompat.from(context).notify(EXPIRING_NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
                // Permission revoked
            }
            return
        }

        val featured = expiringWithDays.take(3)
        val featuredBitmaps = loadProductBitmaps(featured.map { it.first })
        val banner = withContext(Dispatchers.Default) {
            renderMultiExpiringCollage(
                featured = featured,
                featuredBitmaps = featuredBitmaps,
                totalCount = expiringWithDays.size,
                hasExpired = hasExpired,
            )
        }

        val expiredCount = expiringWithDays.count { it.second < 0 }
        val title = when {
            expiredCount == expiringWithDays.size -> "$expiredCount expired items in Basil"
            expiredCount > 0 -> "${expiringWithDays.size} items expired or expiring soon"
            else -> "${expiringWithDays.size} items expiring within ${windowDays}d"
        }
        // One line each, collapsed and expanded: lead with what to use first, then
        // break the rest down by urgency. The picture names the first three.
        // Collapsed, the line has room for about 25 characters beside the thumbnail,
        // so the urgency leads and only the end of the name gets cut.
        val (firstItem, firstDays) = expiringWithDays.first()
        val contentText = "${ExpirationHelper.formatExpirationLabel(firstDays)}: ${firstItem.name}"
        val dueToday = expiringWithDays.count { it.second == 0 }
        val dueLater = expiringWithDays.size - expiredCount - dueToday
        val summaryText = listOfNotNull(
            "$expiredCount expired".takeIf { expiredCount > 0 },
            "$dueToday due today".takeIf { dueToday > 0 },
            "$dueLater due within $windowDays days".takeIf { dueLater > 0 },
        ).joinToString(" · ")
        val firstPhoto = featuredBitmaps.firstOrNull { it != null }
            ?: renderAvatarThumbnail(featured.first().first.name, accentColor)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_EXPIRING)
            .setSmallIcon(R.drawable.ic_stat_basil)
            .setColor(accentColor)
            .setContentTitle(title)
            .setContentText(contentText)
            .setLargeIcon(firstPhoto)
            .setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(banner)
                    .bigLargeIcon(null as Bitmap?)
                    .setSummaryText(summaryText),
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(createRestockPendingIntent(requestCode = 202))
            .build()

        try {
            NotificationManagerCompat.from(context).notify(EXPIRING_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked
        }
    }

    private suspend fun loadProductBitmaps(items: List<InventoryItem>): List<Bitmap?> = coroutineScope {
        items.map { item ->
            async { loadProductBitmap(item.imageUrl, sizePx = 300) }
        }.awaitAll()
    }

    private suspend fun loadProductBitmap(imageUrl: String?, sizePx: Int): Bitmap? {
        val url = imageUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(IMAGE_LOAD_TIMEOUT_MS) {
                runCatching {
                    val request = ImageRequest.Builder(context)
                        .data(url)
                        .size(sizePx)
                        .allowHardware(false)
                        .build()
                    val result = context.imageLoader.execute(request)
                    val drawable = (result as? SuccessResult)?.drawable ?: return@runCatching null
                    val bmp = drawable.toBitmap(config = Bitmap.Config.ARGB_8888)
                    if (bmp.config != Bitmap.Config.ARGB_8888) {
                        bmp.copy(Bitmap.Config.ARGB_8888, false)
                    } else {
                        bmp
                    }
                }.getOrNull()
            }
        }
    }

    private fun renderSingleLowStockCard(item: InventoryItem, photo: Bitmap?): Bitmap {
        val bitmap = Bitmap.createBitmap(BANNER_WIDTH, BANNER_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val isOut = item.quantity <= 0
        val startColor = if (isOut) Color.parseColor("#2A1219") else Color.parseColor("#23192D")
        val endColor = if (isOut) Color.parseColor("#471A22") else Color.parseColor("#3B2446")
        val badgeColor = if (isOut) Color.parseColor("#EF4444") else Color.parseColor("#F59E0B")
        val badgeText = if (isOut) "OUT OF STOCK" else "RUNNING LOW"

        drawGradientBackground(canvas, startColor, endColor, accentGlowColor = badgeColor)

        // Left product photo card
        val photoRect = RectF(44f, 68f, 388f, 412f)
        drawProductPhotoTile(
            canvas = canvas,
            rect = photoRect,
            photo = photo,
            fallbackLabel = item.name,
            accentColor = badgeColor,
            cornerRadius = 32f,
        )

        // Right column details
        val textLeft = 428f
        val textRight = BANNER_WIDTH - 44f
        val textMaxWidth = textRight - textLeft

        drawPillBadge(
            canvas = canvas,
            text = badgeText,
            left = textLeft,
            top = 74f,
            bgColor = badgeColor,
            textColor = if (isOut) Color.WHITE else Color.parseColor("#1E1204"),
        )

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleBottom = drawWrappedText(
            canvas = canvas,
            text = item.name,
            paint = titlePaint,
            left = textLeft,
            top = 152f,
            maxWidth = textMaxWidth,
            maxLines = 2,
            lineSpacing = 10f,
        )

        val subtitleParts = buildList {
            add(item.effectiveLocationName)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D8CFE3")
            textSize = 32f
        }
        val subtitleText = TextUtils.ellipsize(
            subtitleParts.joinToString(" · "),
            subtitlePaint,
            textMaxWidth,
            TextUtils.TruncateAt.END,
        ).toString()
        canvas.drawText(subtitleText, textLeft, titleBottom + 40f, subtitlePaint)

        // Visual stock bar
        val barTop = 330f
        val barHeight = 20f
        val barBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(60, 255, 255, 255)
        }
        canvas.drawRoundRect(
            RectF(textLeft, barTop, textRight, barTop + barHeight),
            10f,
            10f,
            barBgPaint,
        )
        val targetMax = item.lowStockThreshold.coerceAtLeast(1)
        val fraction = (item.quantity.toFloat() / targetMax.toFloat()).coerceIn(0f, 1f)
        val fillWidth = (textMaxWidth * fraction).coerceAtLeast(if (item.quantity > 0) 24f else 0f)
        if (fillWidth > 0f) {
            val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = badgeColor }
            canvas.drawRoundRect(
                RectF(textLeft, barTop, textLeft + fillWidth, barTop + barHeight),
                10f,
                10f,
                barFillPaint,
            )
        }

        val countPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val countLabel = "${item.quantity} ${item.unit} left"
        canvas.drawText(countLabel, textLeft, barTop + 62f, countPaint)

        val minPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C7BCD6")
            textSize = 30f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Min ${item.lowStockThreshold}", textRight, barTop + 62f, minPaint)

        return bitmap
    }

    private fun renderMultiLowStockCollage(
        featuredItems: List<InventoryItem>,
        featuredBitmaps: List<Bitmap?>,
        totalCount: Int,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(BANNER_WIDTH, BANNER_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val hasOut = featuredItems.any { it.quantity <= 0 }
        val accent = if (hasOut) Color.parseColor("#EF4444") else Color.parseColor("#F59E0B")

        drawGradientBackground(
            canvas = canvas,
            startColor = Color.parseColor("#21182B"),
            endColor = Color.parseColor("#372244"),
            accentGlowColor = accent,
        )

        drawCollageHeader(
            canvas = canvas,
            badgeText = "LOW STOCK",
            badgeBgColor = accent,
            badgeTextColor = if (hasOut) Color.WHITE else Color.parseColor("#1E1204"),
            headline = "$totalCount items running low",
            extraCount = (totalCount - featuredItems.size).coerceAtLeast(0),
        )

        drawProductCardStrip(
            canvas = canvas,
            count = featuredItems.size,
        ) { index, cardRect ->
            val item = featuredItems[index]
            val photo = featuredBitmaps.getOrNull(index)
            val isOut = item.quantity <= 0
            val itemAccent = if (isOut) Color.parseColor("#EF4444") else Color.parseColor("#F59E0B")
            val badgeLabel = if (isOut) "OUT" else "${item.quantity} LEFT"
            drawMiniProductCard(
                canvas = canvas,
                rect = cardRect,
                photo = photo,
                title = item.name,
                subtitle = item.effectiveLocationName,
                badgeLabel = badgeLabel,
                badgeColor = itemAccent,
                badgeTextColor = if (isOut) Color.WHITE else Color.parseColor("#1E1204"),
            )
        }

        return bitmap
    }

    private fun renderSingleExpiringCard(
        item: InventoryItem,
        daysUntil: Int,
        photo: Bitmap?,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(BANNER_WIDTH, BANNER_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val isExpired = daysUntil < 0
        val startColor = if (isExpired) Color.parseColor("#2C1215") else Color.parseColor("#2B1C10")
        val endColor = if (isExpired) Color.parseColor("#4B1B20") else Color.parseColor("#4A2C14")
        val badgeColor = if (isExpired) Color.parseColor("#EF4444") else Color.parseColor("#F97316")
        val badgeText = ExpirationHelper.formatExpirationLabel(daysUntil).uppercase()

        drawGradientBackground(canvas, startColor, endColor, accentGlowColor = badgeColor)

        val photoRect = RectF(44f, 68f, 388f, 412f)
        drawProductPhotoTile(
            canvas = canvas,
            rect = photoRect,
            photo = photo,
            fallbackLabel = item.name,
            accentColor = badgeColor,
            cornerRadius = 32f,
        )

        val textLeft = 428f
        val textRight = BANNER_WIDTH - 44f
        val textMaxWidth = textRight - textLeft

        drawPillBadge(
            canvas = canvas,
            text = badgeText,
            left = textLeft,
            top = 74f,
            bgColor = badgeColor,
            textColor = Color.WHITE,
        )

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleBottom = drawWrappedText(
            canvas = canvas,
            text = item.name,
            paint = titlePaint,
            left = textLeft,
            top = 152f,
            maxWidth = textMaxWidth,
            maxLines = 2,
            lineSpacing = 10f,
        )

        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EBD9C8")
            textSize = 32f
        }
        val subtitleText = TextUtils.ellipsize(
            "${item.effectiveLocationName} · ${item.quantity} ${item.unit} in stock",
            subtitlePaint,
            textMaxWidth,
            TextUtils.TruncateAt.END,
        ).toString()
        canvas.drawText(subtitleText, textLeft, titleBottom + 44f, subtitlePaint)

        // Best-before date footer pill
        if (!item.bestBeforeDate.isNullOrBlank()) {
            val pillRect = RectF(textLeft, 338f, textRight, 404f)
            val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(46, 255, 255, 255)
            }
            canvas.drawRoundRect(pillRect, 18f, 18f, pillBg)

            val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 32f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(
                "Best before ${item.bestBeforeDate}",
                textLeft + 22f,
                pillRect.centerY() + 10f,
                datePaint,
            )
        }

        return bitmap
    }

    private fun renderMultiExpiringCollage(
        featured: List<Pair<InventoryItem, Int>>,
        featuredBitmaps: List<Bitmap?>,
        totalCount: Int,
        hasExpired: Boolean,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(BANNER_WIDTH, BANNER_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val accent = if (hasExpired) Color.parseColor("#EF4444") else Color.parseColor("#F97316")

        drawGradientBackground(
            canvas = canvas,
            startColor = if (hasExpired) Color.parseColor("#2B1316") else Color.parseColor("#2A1B10"),
            endColor = if (hasExpired) Color.parseColor("#471C21") else Color.parseColor("#472A14"),
            accentGlowColor = accent,
        )

        drawCollageHeader(
            canvas = canvas,
            badgeText = if (hasExpired) "EXPIRY ALERT" else "EXPIRING SOON",
            badgeBgColor = accent,
            badgeTextColor = Color.WHITE,
            headline = "$totalCount items to use soon",
            extraCount = (totalCount - featured.size).coerceAtLeast(0),
        )

        drawProductCardStrip(
            canvas = canvas,
            count = featured.size,
        ) { index, cardRect ->
            val (item, days) = featured[index]
            val photo = featuredBitmaps.getOrNull(index)
            val isExpired = days < 0
            val itemAccent = if (isExpired) Color.parseColor("#EF4444") else Color.parseColor("#F97316")
            drawMiniProductCard(
                canvas = canvas,
                rect = cardRect,
                photo = photo,
                title = item.name,
                subtitle = item.bestBeforeDate ?: item.effectiveLocationName,
                badgeLabel = ExpirationHelper.formatCompactBadge(days),
                badgeColor = itemAccent,
                badgeTextColor = Color.WHITE,
            )
        }

        return bitmap
    }

    private fun drawGradientBackground(
        canvas: Canvas,
        startColor: Int,
        endColor: Int,
        accentGlowColor: Int,
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                BANNER_WIDTH.toFloat(),
                BANNER_HEIGHT.toFloat(),
                startColor,
                endColor,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, BANNER_WIDTH.toFloat(), BANNER_HEIGHT.toFloat(), bgPaint)

        // Soft decorative accent wash in the top-right corner
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, Color.red(accentGlowColor), Color.green(accentGlowColor), Color.blue(accentGlowColor))
        }
        canvas.drawCircle(BANNER_WIDTH - 90f, 60f, 240f, glowPaint)
    }

    private fun drawCollageHeader(
        canvas: Canvas,
        badgeText: String,
        badgeBgColor: Int,
        badgeTextColor: Int,
        headline: String,
        extraCount: Int,
    ) {
        // The picture is shown about as wide as the screen, near 2.8 bitmap pixels
        // to a dp, so text sizes here are roughly 2.8 times their size in sp.
        val pillTop = 24f
        val pillEnd = drawPillBadge(
            canvas = canvas,
            text = badgeText,
            left = 28f,
            top = pillTop,
            bgColor = badgeBgColor,
            textColor = badgeTextColor,
        )
        val headerCenterY = pillTop + PILL_HEIGHT / 2f

        val headlinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val extraLabel = if (extraCount > 0) "+$extraCount more" else null
        val extraPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5DCF0")
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val extraWidth = extraLabel?.let { extraPaint.measureText(it) + 24f } ?: 0f
        val rightLimit = BANNER_WIDTH - 28f - extraWidth
        val availableWidth = (rightLimit - (pillEnd + 20f)).coerceAtLeast(100f)
        val clippedHeadline = TextUtils.ellipsize(
            headline,
            headlinePaint,
            availableWidth,
            TextUtils.TruncateAt.END,
        ).toString()
        canvas.drawText(clippedHeadline, pillEnd + 20f, centeredBaseline(headlinePaint, headerCenterY), headlinePaint)

        if (extraLabel != null) {
            canvas.drawText(extraLabel, BANNER_WIDTH - 28f, centeredBaseline(extraPaint, headerCenterY), extraPaint)
        }
    }

    private fun centeredBaseline(paint: Paint, centerY: Float): Float {
        val fm = paint.fontMetrics
        return centerY - (fm.ascent + fm.descent) / 2f
    }

    private fun drawProductCardStrip(
        canvas: Canvas,
        count: Int,
        drawCard: (index: Int, rect: RectF) -> Unit,
    ) {
        val marginX = 28f
        val gap = 18f
        val top = 96f
        val bottom = BANNER_HEIGHT - 24f
        val usableWidth = BANNER_WIDTH - marginX * 2 - gap * (count - 1)
        val cardWidth = usableWidth / count.coerceAtLeast(1)

        for (i in 0 until count) {
            val left = marginX + i * (cardWidth + gap)
            drawCard(i, RectF(left, top, left + cardWidth, bottom))
        }
    }

    private fun drawMiniProductCard(
        canvas: Canvas,
        rect: RectF,
        photo: Bitmap?,
        title: String,
        subtitle: String,
        badgeLabel: String,
        badgeColor: Int,
        badgeTextColor: Int,
    ) {
        val radius = 26f
        drawProductPhotoTile(
            canvas = canvas,
            rect = rect,
            photo = photo,
            fallbackLabel = title,
            accentColor = badgeColor,
            cornerRadius = radius,
        )

        // Bottom dark scrim for crisp text legibility
        val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        val scrimTop = rect.bottom - rect.height() * 0.62f
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                scrimTop,
                0f,
                rect.bottom,
                Color.TRANSPARENT,
                Color.argb(232, 16, 12, 22),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect.left, scrimTop, rect.right, rect.bottom, scrimPaint)

        // Corner status pill
        drawSmallBadge(
            canvas = canvas,
            text = badgeLabel,
            left = rect.left + 14f,
            top = rect.top + 14f,
            bgColor = badgeColor,
            textColor = badgeTextColor,
        )

        // Item name (up to two lines) and subtitle, anchored to the card's bottom
        val textPadding = 16f
        val maxTextWidth = (rect.width() - textPadding * 2).coerceAtLeast(40f)
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E4DCEE")
            textSize = 28f
        }
        val subBaseline = rect.bottom - 18f
        val clippedSub = TextUtils.ellipsize(subtitle, subPaint, maxTextWidth, TextUtils.TruncateAt.END).toString()
        canvas.drawText(clippedSub, rect.left + textPadding, subBaseline, subPaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleLines = wrapLines(title, titlePaint, maxTextWidth, maxLines = 2)
        val titleLineHeight = titlePaint.fontMetrics.let { it.descent - it.ascent }
        var titleBaseline = subBaseline + subPaint.fontMetrics.ascent - 6f - titlePaint.fontMetrics.descent -
            titleLineHeight * (titleLines.size - 1)
        titleLines.forEach { line ->
            canvas.drawText(line, rect.left + textPadding, titleBaseline, titlePaint)
            titleBaseline += titleLineHeight
        }
        canvas.restore()

        // Crisp card border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(72, 255, 255, 255)
        }
        canvas.drawRoundRect(rect, radius, radius, borderPaint)
    }

    private fun drawProductPhotoTile(
        canvas: Canvas,
        rect: RectF,
        photo: Bitmap?,
        fallbackLabel: String,
        accentColor: Int,
        cornerRadius: Float,
    ) {
        val clipPath = Path().apply { addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)

        if (photo != null && photo.width > 0 && photo.height > 0) {
            // Neutral surface behind transparent PNGs
            val tileBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F5F2F8") }
            canvas.drawRect(rect, tileBg)

            // Center-crop source rect to fill destination rect without distortion
            val srcAspect = photo.width.toFloat() / photo.height.toFloat()
            val dstAspect = rect.width() / rect.height()
            val srcRect = if (srcAspect > dstAspect) {
                val targetWidth = (photo.height * dstAspect).toInt().coerceAtLeast(1)
                val xOffset = ((photo.width - targetWidth) / 2).coerceAtLeast(0)
                Rect(xOffset, 0, xOffset + targetWidth, photo.height)
            } else {
                val targetHeight = (photo.width / dstAspect).toInt().coerceAtLeast(1)
                val yOffset = ((photo.height - targetHeight) / 2).coerceAtLeast(0)
                Rect(0, yOffset, photo.width, yOffset + targetHeight)
            }
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(photo, srcRect, rect, bitmapPaint)
        } else {
            val fallbackBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    rect.left,
                    rect.top,
                    rect.right,
                    rect.bottom,
                    Color.argb(95, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                    Color.parseColor("#2B2136"),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(rect, fallbackBg)

            val initials = fallbackLabel
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .take(2)
                .map { it.first().uppercaseChar() }
                .joinToString("")
                .ifEmpty { "B" }

            val monogramPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(220, 255, 255, 255)
                textSize = (rect.width() * 0.34f).coerceIn(56f, 112f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val fm = monogramPaint.fontMetrics
            val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(initials, rect.centerX(), baseline, monogramPaint)
        }

        canvas.restore()

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(75, 255, 255, 255)
        }
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)
    }

    private fun renderAvatarThumbnail(label: String, accentColor: Int): Bitmap {
        val size = 192
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawProductPhotoTile(
            canvas = canvas,
            rect = RectF(0f, 0f, size.toFloat(), size.toFloat()),
            photo = null,
            fallbackLabel = label,
            accentColor = accentColor,
            cornerRadius = 36f,
        )
        return bmp
    }

    private fun drawPillBadge(
        canvas: Canvas,
        text: String,
        left: Float,
        top: Float,
        bgColor: Int,
        textColor: Int,
    ): Float {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textWidth = paint.measureText(text)
        val padH = 22f
        val height = PILL_HEIGHT
        val rect = RectF(left, top, left + textWidth + padH * 2, top + height)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawRoundRect(rect, height / 2f, height / 2f, bgPaint)

        val fm = paint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, left + padH, baseline, paint)
        return rect.right
    }

    private fun drawSmallBadge(
        canvas: Canvas,
        text: String,
        left: Float,
        top: Float,
        bgColor: Int,
        textColor: Int,
    ) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textWidth = paint.measureText(text)
        val padH = 16f
        val height = 42f
        val rect = RectF(left, top, left + textWidth + padH * 2, top + height)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawRoundRect(rect, height / 2f, height / 2f, bgPaint)

        val fm = paint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, left + padH, baseline, paint)
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        left: Float,
        top: Float,
        maxWidth: Float,
        maxLines: Int,
        lineSpacing: Float,
    ): Float {
        val lines = wrapLines(text, paint, maxWidth, maxLines)
        if (lines.isEmpty()) return top

        val fm = paint.fontMetrics
        val lineHeight = (fm.descent - fm.ascent) + lineSpacing
        var baseline = top - fm.ascent
        lines.forEachIndexed { idx, line ->
            canvas.drawText(line, left, baseline, paint)
            if (idx < lines.lastIndex) {
                baseline += lineHeight
            }
        }
        return baseline + fm.descent
    }

    /**
     * Breaks [text] into at most [maxLines] lines that fit [maxWidth], word by word.
     * Whatever doesn't fit is ellipsized onto the last line; a single word too long
     * for a line is ellipsized on its own.
     */
    private fun wrapLines(text: String, paint: TextPaint, maxWidth: Float, maxLines: Int): List<String> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()

        val lines = mutableListOf<String>()
        var current = ""
        var index = 0
        while (index < words.size && lines.size < maxLines - 1) {
            val word = words[index]
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) {
                current = candidate
                index++
            } else {
                lines += current
                current = ""
            }
        }
        // The last line takes everything left, ellipsized.
        val rest = (listOf(current) + words.drop(index)).filter { it.isNotEmpty() }.joinToString(" ")
        if (rest.isNotEmpty()) lines += rest
        return lines.map { TextUtils.ellipsize(it, paint, maxWidth, TextUtils.TruncateAt.END).toString() }
    }

    private fun createRestockPendingIntent(requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_RESTOCK, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
