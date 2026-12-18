package com.example.data.local

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.DeviceContactCandidate
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

data class ExtractedMediaPayload(
    val fileName: String,
    val mimeType: String,
    val mediaType: String,
    val sizeBytes: Long,
    val thumbnailBase64: String?,
    val checksumSha256: String
)

data class ExtractedFilePayload(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val previewText: String?,
    val thumbnailBase64: String?,
    val checksumSha256: String,
    val folder: Boolean
)

object MediaFileHelper {

    private const val CHANNEL_ID = "access_control_security_alerts"

    suspend fun extractMediaPayload(context: Context, uri: Uri, fallbackMediaType: String): ExtractedMediaPayload =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: if (fallbackMediaType == "video") "video/mp4" else "image/jpeg"
            val mediaType = if (mimeType.startsWith("video")) "video" else "photo"
            val (fileName, sizeBytes) = queryUriMetadata(context, uri)
            val checksum = computeSha256(context, uri)
            val thumbnailBase64 = if (mediaType == "video") {
                extractVideoThumbnailBase64(context, uri)
            } else {
                extractImageThumbnailBase64(context, uri)
            }
            ExtractedMediaPayload(
                fileName = fileName.take(180),
                mimeType = mimeType.take(100),
                mediaType = mediaType,
                sizeBytes = sizeBytes.coerceAtLeast(0L),
                thumbnailBase64 = thumbnailBase64,
                checksumSha256 = checksum
            )
        }

    suspend fun extractFilePayload(context: Context, uri: Uri, isFolder: Boolean): ExtractedFilePayload =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Persistable permission may not be offered by every provider
            }
            if (isFolder) {
                val folderName = uri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
                    ?.ifBlank { "Selected Folder" } ?: "Selected Folder"
                val hash = sha256String(uri.toString())
                return@withContext ExtractedFilePayload(
                    fileName = folderName.take(180),
                    mimeType = "vnd.android.document/directory",
                    sizeBytes = 0L,
                    previewText = "Authorized directory path: $folderName",
                    thumbnailBase64 = null,
                    checksumSha256 = hash,
                    folder = true
                )
            }
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            val (fileName, sizeBytes) = queryUriMetadata(context, uri)
            val checksum = computeSha256(context, uri)
            val thumbnailBase64 = if (mimeType.startsWith("image")) {
                extractImageThumbnailBase64(context, uri)
            } else null
            val previewText = extractTextPreview(context, uri, mimeType, fileName, sizeBytes)
            ExtractedFilePayload(
                fileName = fileName.take(180),
                mimeType = mimeType.take(120),
                sizeBytes = sizeBytes.coerceAtLeast(0L),
                previewText = previewText,
                thumbnailBase64 = thumbnailBase64,
                checksumSha256 = checksum,
                folder = false
            )
        }

    private fun queryUriMetadata(context: Context, uri: Uri): Pair<String, Long> {
        var name = "item_${System.currentTimeMillis()}"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0) {
                    name = cursor.getString(nameIndex) ?: name
                }
                if (sizeIndex >= 0) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }
        return name to size
    }

    private fun extractImageThumbnailBase64(context: Context, uri: Uri): String? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            val maxDim = 512
            var sampleSize = 1
            while (boundsOpts.outWidth / sampleSize > maxDim || boundsOpts.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null
            val compressed = compressBitmapWithinLimit(bitmap, 220_000)
            bitmap.recycle()
            compressed
        } catch (_: Exception) {
            null
        }
    }

    private fun extractVideoThumbnailBase64(context: Context, uri: Uri): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val frame = retriever.getFrameAtTime(0L) ?: return null
            val scaled = Bitmap.createScaledBitmap(frame, 400.coerceAtMost(frame.width), (400f / frame.width * frame.height).toInt().coerceAtLeast(1), true)
            if (scaled != frame) frame.recycle()
            val encoded = compressBitmapWithinLimit(scaled, 220_000)
            scaled.recycle()
            encoded
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun compressBitmapWithinLimit(bitmap: Bitmap, maxBase64Chars: Int): String? {
        var quality = 78
        while (quality >= 25) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            if (encoded.length <= maxBase64Chars) return encoded
            quality -= 15
        }
        return null
    }

    private fun extractTextPreview(
        context: Context,
        uri: Uri,
        mimeType: String,
        fileName: String,
        sizeBytes: Long
    ): String {
        val isPlainText = mimeType.startsWith("text") ||
            mimeType == "application/json" ||
            fileName.endsWith(".txt", ignoreCase = true) ||
            fileName.endsWith(".csv", ignoreCase = true) ||
            fileName.endsWith(".md", ignoreCase = true) ||
            fileName.endsWith(".json", ignoreCase = true)
        if (isPlainText) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buffer = ByteArray(3500)
                    val read = stream.read(buffer)
                    if (read > 0) {
                        return String(buffer, 0, read, Charsets.UTF_8)
                            .replace("\u0000", "")
                            .take(3500)
                    }
                }
            } catch (_: Exception) {
            }
        }
        return "$fileName ($mimeType, ${DeviceTelemetryHelper.formatBytes(sizeBytes)})"
    }

    private fun computeSha256(context: Context, uri: Uri): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(8192)
                var bytesRead = input.read(buf)
                var totalRead = 0L
                while (bytesRead != -1 && totalRead < 10_000_000L) {
                    digest.update(buf, 0, bytesRead)
                    totalRead += bytesRead
                    bytesRead = input.read(buf)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            sha256String(uri.toString())
        }
    }

    private fun sha256String(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    suspend fun loadDeviceContacts(context: Context): List<DeviceContactCandidate> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return@withContext emptyList()
        }
        val results = LinkedHashMap<String, DeviceContactCandidate>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext() && results.size < 200) {
                val id = if (idIdx >= 0) cursor.getString(idIdx) ?: "" else ""
                val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim() ?: "" else ""
                val phone = if (numIdx >= 0) cursor.getString(numIdx)?.trim() ?: "" else ""
                if (id.isNotBlank() && name.isNotBlank() && !results.containsKey(id)) {
                    results[id] = DeviceContactCandidate(
                        id = id,
                        name = name.take(120),
                        phoneNumber = phone.take(40),
                        email = null
                    )
                }
            }
        }
        results.values.toList()
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): Pair<Double, Double>? {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        val priority = if (hasFine) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY
        return try {
            val tokenSource = CancellationTokenSource()
            val location = client.getCurrentLocation(priority, tokenSource.token).await()
                ?: client.lastLocation.await()
            location?.let { it.latitude to it.longitude }
        } catch (_: Exception) {
            null
        }
    }

    fun showSecurityNotification(context: Context, title: String, message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Security & Access Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Login alerts, permission updates, and administrator revocations."
            }
            manager.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % 100000).toInt(), notification)
    }

    fun shareExportJson(context: Context, jsonContent: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "Access Control Pro - Data Export")
            putExtra(Intent.EXTRA_TEXT, jsonContent)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Export Account Data").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
