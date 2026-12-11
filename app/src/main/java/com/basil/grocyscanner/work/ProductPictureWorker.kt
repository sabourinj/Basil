package com.basil.grocyscanner.work

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.basil.grocyscanner.data.SecurePrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Gives a product its picture in Grocy, off the scan: either a photo taken on this phone
 * (a JPEG in Basil's files, deleted once it's up) or the picture a barcode source had
 * (downloaded here). The picture is shrunk to at most [MAX_EDGE_PX] on its long side,
 * put in Grocy's productpictures files, and named on the product.
 */
class ProductPictureWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val productId = inputData.getInt(KEY_PRODUCT_ID, -1)
        val filePath = inputData.getString(KEY_FILE_PATH)
        val imageUrl = inputData.getString(KEY_IMAGE_URL)
        if (productId < 0 || (filePath == null && imageUrl == null)) return Result.failure()

        val prefs = SecurePrefs.get(applicationContext)
        val baseUrl = prefs.getString("API_URL", null)
        val token = prefs.getString("API_TOKEN", null)
        if (baseUrl.isNullOrBlank() || token.isNullOrBlank()) return done(filePath, Result.failure())

        return try {
            val original = withContext(Dispatchers.IO) {
                if (filePath != null) File(filePath).takeIf { it.exists() }?.readBytes() else download(imageUrl!!)
            } ?: return done(filePath, Result.failure())
            val jpeg = withContext(Dispatchers.Default) { shrink(original) } ?: return done(filePath, Result.failure())
            withContext(Dispatchers.IO) { upload(apiBase(baseUrl), token, productId, jpeg) }
            done(filePath, Result.success())
        } catch (e: IOException) {
            Log.w(TAG, "Picture for product $productId didn't go up: ${e.message}")
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else done(filePath, Result.failure())
        }
    }

    // A photo taken here is only worth keeping while there's still a chance to send it
    private fun done(filePath: String?, result: Result): Result {
        if (filePath != null) File(filePath).delete()
        return result
    }

    private fun download(url: String): ByteArray? {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} fetching the picture")
            val body = response.body ?: return null
            if (body.contentLength() > MAX_DOWNLOAD_BYTES) return null
            return body.bytes().takeIf { it.size <= MAX_DOWNLOAD_BYTES }
        }
    }

    private fun upload(apiBase: String, token: String, productId: Int, jpeg: ByteArray) {
        val encoder = Base64.getEncoder()
        fun b64(text: String) = encoder.encodeToString(text.toByteArray(Charsets.UTF_8))
        // Grocy names files by their base64; one with "/" or "+" in it would break the URL
        var fileName: String
        do {
            fileName = "basil-" + UUID.randomUUID().toString().replace("-", "").take(12) + ".jpg"
        } while (b64(fileName).any { it == '/' || it == '+' })

        val put = Request.Builder()
            .url("${apiBase}files/productpictures/${b64(fileName)}")
            .header("GROCY-API-KEY", token)
            .put(jpeg.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        client.newCall(put).execute().use { if (!it.isSuccessful) throw IOException("HTTP ${it.code} uploading the picture: ${it.body?.string()?.take(500)}") }

        val name = JSONObject().put("picture_file_name", fileName).toString()
        val update = Request.Builder()
            .url("${apiBase}objects/products/$productId")
            .header("GROCY-API-KEY", token)
            // As bytes: a String body gets "; charset=utf-8" added, and Grocy rejects
            // any Content-Type but exactly application/json
            .put(name.toByteArray(Charsets.UTF_8).toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(update).execute().use { if (!it.isSuccessful) throw IOException("HTTP ${it.code} naming the picture: ${it.body?.string()?.take(500)}") }
    }

    companion object {
        const val KEY_PRODUCT_ID = "product_id"
        const val KEY_FILE_PATH = "file_path"
        const val KEY_IMAGE_URL = "image_url"
        private const val TAG = "ProductPicture"
        private const val MAX_ATTEMPTS = 5
        private const val MAX_EDGE_PX = 1024
        private const val MAX_DOWNLOAD_BYTES = 10L * 1024 * 1024

        /** Where photos wait to go up; FileProvider shares this folder with the camera app. */
        fun photoDir(context: Context): File = File(context.filesDir, "product_photos").apply { mkdirs() }

        private val client by lazy {
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build()
        }

        private fun apiBase(url: String): String {
            var base = if (url.endsWith("/")) url else "$url/"
            if (!base.endsWith("api/")) base += "api/"
            return base
        }

        /** Re-encodes as a JPEG no bigger than [MAX_EDGE_PX] on its long side; null if it isn't a picture. */
        internal fun shrink(bytes: ByteArray): ByteArray? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_EDGE_PX) sample *= 2
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            val scale = MAX_EDGE_PX.toFloat() / maxOf(decoded.width, decoded.height)
            val sized = if (scale < 1f) {
                Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true)
            } else decoded
            val rotated = rotateForExif(bytes, sized)
            return ByteArrayOutputStream().use { out ->
                rotated.compress(Bitmap.CompressFormat.JPEG, 85, out)
                out.toByteArray()
            }
        }

        // Phone cameras often save the picture sideways with an EXIF note to turn it
        private fun rotateForExif(bytes: ByteArray, bitmap: Bitmap): Bitmap {
            val orientation = runCatching {
                android.media.ExifInterface(bytes.inputStream())
                    .getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)
            }.getOrDefault(1)
            val degrees = when (orientation) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> return bitmap
            }
            val matrix = android.graphics.Matrix().apply { postRotate(degrees) }
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }
    }
}
