package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.local.ExtractedFilePayload
import com.example.data.local.ExtractedMediaPayload
import com.example.data.model.AccessLog
import com.example.data.model.ConsentRecord
import com.example.data.model.DeviceContactCandidate
import com.example.data.model.DeviceRecord
import com.example.data.model.LiveTelemetrySnapshot
import com.example.data.model.PermissionCatalog
import com.example.data.model.PermissionState
import com.example.data.model.SecurityNotification
import com.example.data.model.SharedContact
import com.example.data.model.SharedFile
import com.example.data.model.SharedMedia
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class AccessControlRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)

    private fun newDocId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun <T> safeQueryFlow(
        uid: String,
        path: String,
        query: Query,
        mapper: (List<com.google.firebase.firestore.DocumentSnapshot>) -> List<T>
    ): Flow<List<T>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            query.snapshots()
                .map { snapshot -> mapper(snapshot.documents) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- USER STREAMS ---

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserDevices(uid: String): Flow<List<DeviceRecord>> =
        safeQueryFlow(uid, "devices", db.collection("devices").whereEqualTo("userId", uid)) { docs ->
            docs.mapNotNull { it.toObject(DeviceRecord::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.lastActiveAt ?: Timestamp(0, 0) }
        }

    fun observeUserPermissions(uid: String): Flow<List<PermissionState>> =
        safeQueryFlow(uid, "permissions", db.collection("permissions").whereEqualTo("userId", uid)) { docs ->
            docs.mapNotNull { it.toObject(PermissionState::class.java, ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeUserConsents(uid: String): Flow<List<ConsentRecord>> =
        safeQueryFlow(uid, "consents", db.collection("consents").whereEqualTo("userId", uid)) { docs ->
            docs.mapNotNull { it.toObject(ConsentRecord::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeUserMedia(uid: String): Flow<List<SharedMedia>> =
        safeQueryFlow(uid, "shared_media", db.collection("shared_media").whereEqualTo("userId", uid)) { docs ->
            docs.mapNotNull { it.toObject(SharedMedia::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeUserFiles(uid: String): Flow<List<SharedFile>> =
        safeQueryFlow(uid, "shared_files", db.collection("shared_files").whereEqualTo("userId", uid)) { docs ->
            docs.mapNotNull { it.toObject(SharedFile::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeUserContacts(uid: String): Flow<List<SharedContact>> =
        safeQueryFlow(uid, "shared_contacts", db.collection("shared_contacts").whereEqualTo("userId", uid)) { docs ->
            docs.mapNotNull { it.toObject(SharedContact::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeUserAccessLogs(uid: String): Flow<List<AccessLog>> =
        safeQueryFlow(uid, "access_logs", db.collection("access_logs").whereEqualTo("userId", uid)) { docs ->
            docs.mapNotNull { it.toObject(AccessLog::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeUserNotifications(uid: String): Flow<List<SecurityNotification>> =
        safeQueryFlow(uid, "notifications", db.collection("notifications").whereEqualTo("userId", uid)) { docs ->
            docs.mapNotNull { it.toObject(SecurityNotification::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    // --- ADMIN STREAMS (ONLY COLLECTED WHEN VERIFIED ADMIN) ---

    fun observeAllUsers(adminUid: String): Flow<List<UserProfile>> =
        safeQueryFlow(adminUid, "users", db.collection("users")) { docs ->
            docs.mapNotNull { it.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.lastLoginAt ?: Timestamp(0, 0) }
        }

    fun observeAllDevices(adminUid: String): Flow<List<DeviceRecord>> =
        safeQueryFlow(adminUid, "devices", db.collection("devices")) { docs ->
            docs.mapNotNull { it.toObject(DeviceRecord::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.lastActiveAt ?: Timestamp(0, 0) }
        }

    fun observeAllPermissions(adminUid: String): Flow<List<PermissionState>> =
        safeQueryFlow(adminUid, "permissions", db.collection("permissions")) { docs ->
            docs.mapNotNull { it.toObject(PermissionState::class.java, ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeAllConsents(adminUid: String): Flow<List<ConsentRecord>> =
        safeQueryFlow(adminUid, "consents", db.collection("consents")) { docs ->
            docs.mapNotNull { it.toObject(ConsentRecord::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeAllMedia(adminUid: String): Flow<List<SharedMedia>> =
        safeQueryFlow(adminUid, "shared_media", db.collection("shared_media")) { docs ->
            docs.mapNotNull { it.toObject(SharedMedia::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeAllFiles(adminUid: String): Flow<List<SharedFile>> =
        safeQueryFlow(adminUid, "shared_files", db.collection("shared_files")) { docs ->
            docs.mapNotNull { it.toObject(SharedFile::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeAllContacts(adminUid: String): Flow<List<SharedContact>> =
        safeQueryFlow(adminUid, "shared_contacts", db.collection("shared_contacts")) { docs ->
            docs.mapNotNull { it.toObject(SharedContact::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeAllAccessLogs(adminUid: String): Flow<List<AccessLog>> =
        safeQueryFlow(adminUid, "access_logs", db.collection("access_logs")) { docs ->
            docs.mapNotNull { it.toObject(AccessLog::class.java, ServerTimestampBehavior.ESTIMATE) }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    // --- USER MUTATIONS ---

    suspend fun bootstrapSession(
        deviceId: String,
        telemetry: LiveTelemetrySnapshot,
        context: Context
    ): Result<Unit> {
        val cleanDeviceId = sanitizeId(deviceId)
        var currentPath = "users"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("User must be signed in before bootstrapping session.")
            val uid = user.uid
            val userRef = db.collection("users").document(uid)
            currentPath = userRef.path
            val existingUser = userRef.get().await()

            val email = (user.email ?: "").take(150)
            val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore('@').ifBlank { "Operator" }).take(100)
            val isBootstrapAdmin = user.isEmailVerified && email.equals(UserProfile.ADMIN_BOOTSTRAP_EMAIL, ignoreCase = true)
            val initialRole = if (isBootstrapAdmin) "admin" else "user"

            if (!existingUser.exists()) {
                val userPayload = mapOf(
                    "userId" to uid,
                    "email" to email,
                    "displayName" to displayName,
                    "phoneNumber" to user.phoneNumber?.take(30),
                    "phoneVerified" to !user.phoneNumber.isNullOrBlank(),
                    "emailVerified" to user.isEmailVerified,
                    "role" to initialRole,
                    "accountStatus" to "active",
                    "permissionCompletionPct" to 0L,
                    "deviceCount" to 1L,
                    "lastLoginAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(userPayload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "displayName" to displayName,
                    "emailVerified" to user.isEmailVerified,
                    "lastLoginAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!user.phoneNumber.isNullOrBlank()) {
                    updatePayload["phoneNumber"] = user.phoneNumber!!.take(30)
                    updatePayload["phoneVerified"] = true
                }
                userRef.update(updatePayload).await()
            }

            // Register or update current device
            val deviceRef = db.collection("devices").document(cleanDeviceId)
            currentPath = deviceRef.path
            val existingDevice = deviceRef.get().await()
            if (!existingDevice.exists()) {
                val devicePayload = mapOf(
                    "userId" to uid,
                    "deviceName" to telemetry.deviceName.take(100),
                    "manufacturer" to telemetry.manufacturer.take(80),
                    "model" to telemetry.model.take(80),
                    "androidVersion" to telemetry.androidVersion.take(40),
                    "appVersion" to telemetry.appVersion.take(40),
                    "availableStorageBytes" to telemetry.availableStorageBytes.coerceAtLeast(0L),
                    "totalStorageBytes" to telemetry.totalStorageBytes.coerceAtLeast(0L),
                    "batteryLevel" to telemetry.batteryLevel.coerceIn(0, 100).toLong(),
                    "charging" to telemetry.charging,
                    "networkType" to telemetry.networkType.take(40),
                    "registrationStatus" to "active",
                    "locationSharingActive" to false,
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                deviceRef.set(devicePayload).await()
            } else {
                deviceRef.update(
                    mapOf(
                        "deviceName" to telemetry.deviceName.take(100),
                        "androidVersion" to telemetry.androidVersion.take(40),
                        "appVersion" to telemetry.appVersion.take(40),
                        "availableStorageBytes" to telemetry.availableStorageBytes.coerceAtLeast(0L),
                        "totalStorageBytes" to telemetry.totalStorageBytes.coerceAtLeast(0L),
                        "batteryLevel" to telemetry.batteryLevel.coerceIn(0, 100).toLong(),
                        "charging" to telemetry.charging,
                        "networkType" to telemetry.networkType.take(40),
                        "registrationStatus" to "active",
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Initialize or reconcile 9 permission records for this device
            val activeMediaCount = db.collection("shared_media").whereEqualTo("userId", uid).get().await()
                .documents.count { it.getString("status") == "active" }
            val activeFilesCount = db.collection("shared_files").whereEqualTo("userId", uid).get().await()
                .documents.count { it.getString("status") == "active" }

            var completedCount = 0
            PermissionCatalog.all.forEach { spec ->
                val permDocId = sanitizeId("${uid}_${cleanDeviceId}_${spec.key}")
                val permRef = db.collection("permissions").document(permDocId)
                currentPath = permRef.path
                val snap = permRef.get().await()
                val existingStatus = snap.getString("status")
                val resolvedStatus = PermissionCatalog.resolveSystemStatus(
                    context = context,
                    spec = spec,
                    existingStatus = existingStatus,
                    activeMediaCount = activeMediaCount,
                    activeFileCount = activeFilesCount
                )
                val sharedWithAdmin = if (resolvedStatus == "granted" || resolvedStatus == "picker_only") {
                    snap.getBoolean("sharedWithAdmin") ?: true
                } else {
                    false
                }
                if (resolvedStatus == "granted" || resolvedStatus == "picker_only") {
                    completedCount++
                }
                if (!snap.exists()) {
                    permRef.set(
                        mapOf(
                            "userId" to uid,
                            "deviceId" to cleanDeviceId,
                            "permissionKey" to spec.key,
                            "permissionName" to spec.title,
                            "purpose" to spec.purpose.take(300),
                            "status" to resolvedStatus,
                            "sharedWithAdmin" to sharedWithAdmin,
                            "lastUpdatedAt" to FieldValue.serverTimestamp(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else if (existingStatus != resolvedStatus) {
                    permRef.update(
                        mapOf(
                            "status" to resolvedStatus,
                            "sharedWithAdmin" to sharedWithAdmin,
                            "lastUpdatedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            // Update device count & permission completion percentage
            val userDevices = db.collection("devices").whereEqualTo("userId", uid).get().await()
            val completionPct = ((completedCount * 100.0) / PermissionCatalog.all.size).toLong().coerceIn(0L, 100L)
            userRef.update(
                mapOf(
                    "deviceCount" to userDevices.size().toLong().coerceIn(0L, 50L),
                    "permissionCompletionPct" to completionPct,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Log login event + login alert
            writeAccessLog(
                userId = uid,
                actorId = uid,
                actorRole = "user",
                eventType = "LOGIN_SESSION",
                summary = "Signed in on ${telemetry.deviceName}",
                details = "${telemetry.androidVersion} · ${telemetry.networkType}"
            )
            writeNotification(
                userId = uid,
                title = "Login Alert",
                message = "New verified session started on ${telemetry.deviceName} (${telemetry.networkType}).",
                category = "login_alert"
            )

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun refreshDeviceTelemetry(deviceId: String, telemetry: LiveTelemetrySnapshot): Result<Unit> {
        val cleanDeviceId = sanitizeId(deviceId)
        val path = "devices/$cleanDeviceId"
        return try {
            requireUserId()
            db.collection("devices").document(cleanDeviceId).update(
                mapOf(
                    "deviceName" to telemetry.deviceName.take(100),
                    "availableStorageBytes" to telemetry.availableStorageBytes.coerceAtLeast(0L),
                    "totalStorageBytes" to telemetry.totalStorageBytes.coerceAtLeast(0L),
                    "batteryLevel" to telemetry.batteryLevel.coerceIn(0, 100).toLong(),
                    "charging" to telemetry.charging,
                    "networkType" to telemetry.networkType.take(40),
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePermissionStatus(
        deviceId: String,
        permissionKey: String,
        newStatus: String,
        sharedWithAdmin: Boolean,
        purpose: String
    ): Result<Unit> {
        val cleanDeviceId = sanitizeId(deviceId)
        var path = "permissions"
        return try {
            val uid = requireUserId()
            val permDocId = sanitizeId("${uid}_${cleanDeviceId}_$permissionKey")
            val permRef = db.collection("permissions").document(permDocId)
            path = permRef.path
            val spec = PermissionCatalog.all.firstOrNull { it.key == permissionKey }
            val snap = permRef.get().await()
            if (!snap.exists()) {
                permRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceId" to cleanDeviceId,
                        "permissionKey" to permissionKey.take(50),
                        "permissionName" to (spec?.title ?: permissionKey).take(80),
                        "purpose" to purpose.take(300),
                        "status" to newStatus,
                        "sharedWithAdmin" to sharedWithAdmin,
                        "lastUpdatedAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                permRef.update(
                    mapOf(
                        "status" to newStatus,
                        "sharedWithAdmin" to sharedWithAdmin,
                        "lastUpdatedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            recalculateCompletion(uid)

            val action = if (newStatus == "granted" || newStatus == "picker_only") "granted" else "revoked"
            writeConsent(
                userId = uid,
                deviceId = cleanDeviceId,
                category = spec?.title ?: permissionKey,
                action = action,
                purpose = purpose,
                grantedToAdmin = sharedWithAdmin
            )
            writeAccessLog(
                userId = uid,
                actorId = uid,
                actorRole = "user",
                eventType = "PERMISSION_CHANGE",
                summary = "${spec?.title ?: permissionKey} -> $newStatus",
                details = "Shared with admin: $sharedWithAdmin"
            )
            writeNotification(
                userId = uid,
                title = "Permission Updated",
                message = "${spec?.title ?: permissionKey} status changed to $newStatus.",
                category = "permission_change"
            )

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLocationSharing(
        deviceId: String,
        active: Boolean,
        latitude: Double? = null,
        longitude: Double? = null
    ): Result<Unit> {
        val cleanDeviceId = sanitizeId(deviceId)
        val path = "devices/$cleanDeviceId"
        return try {
            val uid = requireUserId()
            val payload = mutableMapOf<String, Any>(
                "locationSharingActive" to active,
                "lastActiveAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (active && latitude != null && longitude != null) {
                payload["lastLatitude"] = latitude.coerceIn(-90.0, 90.0)
                payload["lastLongitude"] = longitude.coerceIn(-180.0, 180.0)
                payload["lastLocationAt"] = FieldValue.serverTimestamp()
            }
            db.collection("devices").document(cleanDeviceId).update(payload).await()
            writeConsent(
                userId = uid,
                deviceId = cleanDeviceId,
                category = "Location",
                action = if (active) "granted" else "revoked",
                purpose = "While-in-use location sharing with admin dashboard",
                grantedToAdmin = active
            )
            writeAccessLog(
                userId = uid,
                actorId = uid,
                actorRole = "user",
                eventType = if (active) "LOCATION_STARTED" else "LOCATION_STOPPED",
                summary = if (active) "Started location sharing" else "Stopped location sharing",
                details = if (latitude != null && longitude != null) {
                    "Coords: ${"%.4f".format(latitude)}, ${"%.4f".format(longitude)}"
                } else {
                    "Location sharing disabled"
                }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun uploadSharedMedia(deviceId: String, payload: ExtractedMediaPayload): Result<Unit> {
        val cleanDeviceId = sanitizeId(deviceId)
        val docId = newDocId("media")
        val path = "shared_media/$docId"
        return try {
            val uid = requireUserId()
            val data = mapOf(
                "userId" to uid,
                "deviceId" to cleanDeviceId,
                "mediaType" to payload.mediaType,
                "fileName" to payload.fileName.take(180),
                "mimeType" to payload.mimeType.take(100),
                "sizeBytes" to payload.sizeBytes.coerceAtLeast(0L),
                "thumbnailBase64" to payload.thumbnailBase64?.take(350000),
                "checksumSha256" to payload.checksumSha256.take(128),
                "status" to "active",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("shared_media").document(docId).set(data).await()
            writeConsent(
                userId = uid,
                deviceId = cleanDeviceId,
                category = "Selected Gallery Media",
                action = "granted",
                purpose = "Shared ${payload.fileName} via Android Photo Picker",
                grantedToAdmin = true
            )
            writeAccessLog(
                userId = uid,
                actorId = uid,
                actorRole = "user",
                eventType = "MEDIA_SHARED",
                summary = "Shared ${payload.mediaType}: ${payload.fileName}",
                details = "SHA-256: ${payload.checksumSha256.take(12)}..."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeSharedMedia(mediaId: String, deleteRecord: Boolean): Result<Unit> {
        val path = "shared_media/$mediaId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("shared_media").document(mediaId)
            if (deleteRecord) {
                ref.delete().await()
            } else {
                ref.update(mapOf("status" to "revoked", "updatedAt" to FieldValue.serverTimestamp())).await()
            }
            writeAccessLog(
                userId = uid,
                actorId = uid,
                actorRole = "user",
                eventType = "MEDIA_REVOKED",
                summary = if (deleteRecord) "Deleted shared media copy" else "Revoked media sharing",
                details = "Media ID: $mediaId"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun uploadSharedFile(deviceId: String, payload: ExtractedFilePayload): Result<Unit> {
        val cleanDeviceId = sanitizeId(deviceId)
        val docId = newDocId("file")
        val path = "shared_files/$docId"
        return try {
            val uid = requireUserId()
            val data = mapOf(
                "userId" to uid,
                "deviceId" to cleanDeviceId,
                "fileName" to payload.fileName.take(180),
                "mimeType" to payload.mimeType.take(120),
                "sizeBytes" to payload.sizeBytes.coerceAtLeast(0L),
                "previewText" to payload.previewText?.take(4000),
                "thumbnailBase64" to payload.thumbnailBase64?.take(350000),
                "checksumSha256" to payload.checksumSha256.take(128),
                "folder" to payload.folder,
                "status" to "active",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("shared_files").document(docId).set(data).await()
            writeConsent(
                userId = uid,
                deviceId = cleanDeviceId,
                category = "Files and Documents",
                action = "granted",
                purpose = "Shared ${payload.fileName} via Storage Access Framework",
                grantedToAdmin = true
            )
            writeAccessLog(
                userId = uid,
                actorId = uid,
                actorRole = "user",
                eventType = "FILE_SHARED",
                summary = "Shared ${if (payload.folder) "folder" else "file"}: ${payload.fileName}",
                details = "MIME: ${payload.mimeType}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeSharedFile(fileId: String, deleteRecord: Boolean): Result<Unit> {
        val path = "shared_files/$fileId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("shared_files").document(fileId)
            if (deleteRecord) {
                ref.delete().await()
            } else {
                ref.update(mapOf("status" to "revoked", "updatedAt" to FieldValue.serverTimestamp())).await()
            }
            writeAccessLog(
                userId = uid,
                actorId = uid,
                actorRole = "user",
                eventType = "FILE_REVOKED",
                summary = if (deleteRecord) "Deleted uploaded file copy" else "Revoked file access",
                details = "File ID: $fileId"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun uploadSharedContacts(deviceId: String, contacts: List<DeviceContactCandidate>): Result<Unit> {
        val cleanDeviceId = sanitizeId(deviceId)
        var path = "shared_contacts"
        return try {
            val uid = requireUserId()
            contacts.forEach { c ->
                val docId = sanitizeId("${uid}_${c.id}")
                val ref = db.collection("shared_contacts").document(docId)
                path = ref.path
                val payload = mapOf(
                    "userId" to uid,
                    "deviceId" to cleanDeviceId,
                    "contactName" to c.name.take(120),
                    "phoneNumber" to c.phoneNumber.take(40),
                    "email" to c.email?.take(150),
                    "status" to "active",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            }
            writeConsent(
                userId = uid,
                deviceId = cleanDeviceId,
                category = "Contacts",
                action = "granted",
                purpose = "Explicitly approved ${contacts.size} contact(s) for sharing",
                grantedToAdmin = true
            )
            writeAccessLog(
                userId = uid,
                actorId = uid,
                actorRole = "user",
                eventType = "CONTACTS_SHARED",
                summary = "Shared ${contacts.size} selected contact(s)",
                details = "User-approved selective contact sharing"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeSharedContact(contactId: String, deleteRecord: Boolean): Result<Unit> {
        val path = "shared_contacts/$contactId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("shared_contacts").document(contactId)
            if (deleteRecord) ref.delete().await()
            else ref.update(mapOf("status" to "revoked", "updatedAt" to FieldValue.serverTimestamp())).await()
            writeAccessLog(
                userId = uid,
                actorId = uid,
                actorRole = "user",
                eventType = "CONTACT_REVOKED",
                summary = "Revoked shared contact",
                details = "Contact ID: $contactId"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setDeviceConnectionStatus(deviceId: String, connected: Boolean): Result<Unit> {
        val cleanDeviceId = sanitizeId(deviceId)
        val path = "devices/$cleanDeviceId"
        return try {
            val uid = requireUserId()
            db.collection("devices").document(cleanDeviceId).update(
                mapOf(
                    "registrationStatus" to if (connected) "active" else "disconnected",
                    "locationSharingActive" to if (connected) false else false,
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAccessLog(
                userId = uid,
                actorId = uid,
                actorRole = "user",
                eventType = if (connected) "DEVICE_CONNECTED" else "DEVICE_DISCONNECTED",
                summary = if (connected) "Reconnected device $cleanDeviceId" else "Disconnected device $cleanDeviceId",
                details = "Status: ${if (connected) "active" else "disconnected"}"
            )
            writeNotification(
                userId = uid,
                title = if (connected) "Device Connected" else "Device Disconnected",
                message = if (connected) "Device session resumed." else "Device was disconnected and location sharing stopped.",
                category = "security"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeAllSharing(deviceId: String): Result<Unit> {
        val cleanDeviceId = sanitizeId(deviceId)
        var path = "permissions"
        return try {
            val uid = requireUserId()

            // Revoke all permissions sharing
            val perms = db.collection("permissions").whereEqualTo("userId", uid).get().await()
            perms.documents.forEach { doc ->
                path = doc.reference.path
                doc.reference.update(
                    mapOf(
                        "status" to "revoked",
                        "sharedWithAdmin" to false,
                        "lastUpdatedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Revoke all media, files, contacts
            db.collection("shared_media").whereEqualTo("userId", uid).get().await().documents.forEach { doc ->
                path = doc.reference.path
                doc.reference.update(mapOf("status" to "revoked", "updatedAt" to FieldValue.serverTimestamp())).await()
            }
            db.collection("shared_files").whereEqualTo("userId", uid).get().await().documents.forEach { doc ->
                path = doc.reference.path
                doc.reference.update(mapOf("status" to "revoked", "updatedAt" to FieldValue.serverTimestamp())).await()
            }
            db.collection("shared_contacts").whereEqualTo("userId", uid).get().await().documents.forEach { doc ->
                path = doc.reference.path
                doc.reference.update(mapOf("status" to "revoked", "updatedAt" to FieldValue.serverTimestamp())).await()
            }

            // Stop location sharing on all user devices
            db.collection("devices").whereEqualTo("userId", uid).get().await().documents.forEach { doc ->
                path = doc.reference.path
                doc.reference.update(
                    mapOf(
                        "locationSharingActive" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            db.collection("users").document(uid).update(
                mapOf(
                    "permissionCompletionPct" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            writeConsent(
                userId = uid,
                deviceId = cleanDeviceId,
                category = "All Shared Data",
                action = "withdrawn",
                purpose = "User withdrew all sharing consents across device, media, files, contacts, and location",
                grantedToAdmin = false
            )
            writeAccessLog(
                userId = uid,
                actorId = uid,
                actorRole = "user",
                eventType = "REVOKE_ALL_SHARING",
                summary = "Revoked all shared permissions and items",
                details = "All data sharing withdrawn by user"
            )
            writeNotification(
                userId = uid,
                title = "All Sharing Revoked",
                message = "All shared media, files, contacts, and location streams have been revoked.",
                category = "security"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markPhoneVerified(phoneNumber: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "phoneNumber" to phoneNumber.take(30),
                    "phoneVerified" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAccessLog(
                userId = uid,
                actorId = uid,
                actorRole = "user",
                eventType = "PHONE_OTP_VERIFIED",
                summary = "Phone number verified via SMS OTP",
                details = "Verified ending in ${phoneNumber.takeLast(4)}"
            )
            writeNotification(
                userId = uid,
                title = "Phone Verified",
                message = "Two-factor phone verification completed.",
                category = "security"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val path = "notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("notifications").document(notificationId).update(
                mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAccountAndData(): Result<Unit> {
        var path = "users"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Not authenticated")
            val uid = user.uid
            val collections = listOf(
                "devices", "permissions", "consents", "shared_media",
                "shared_files", "shared_contacts", "access_logs", "notifications"
            )
            for (col in collections) {
                val docs = db.collection(col).whereEqualTo("userId", uid).get().await()
                docs.documents.forEach { doc ->
                    path = doc.reference.path
                    doc.reference.delete().await()
                }
            }
            path = "users/$uid"
            db.collection("users").document(uid).delete().await()
            user.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun buildExportJson(
        profile: UserProfile?,
        devices: List<DeviceRecord>,
        permissions: List<PermissionState>,
        consents: List<ConsentRecord>,
        media: List<SharedMedia>,
        files: List<SharedFile>,
        contacts: List<SharedContact>,
        logs: List<AccessLog>
    ): String {
        val root = JSONObject()
        root.put("exportedAt", System.currentTimeMillis())
        root.put("user", JSONObject().apply {
            put("userId", profile?.userId ?: "")
            put("email", profile?.email ?: "")
            put("displayName", profile?.displayName ?: "")
            put("phoneNumber", profile?.phoneNumber ?: "")
            put("accountStatus", profile?.accountStatus ?: "")
            put("permissionCompletionPct", profile?.permissionCompletionPct ?: 0)
        })
        root.put("devices", JSONArray(devices.map { d ->
            JSONObject().apply {
                put("deviceId", d.id)
                put("deviceName", d.deviceName)
                put("manufacturer", d.manufacturer)
                put("model", d.model)
                put("androidVersion", d.androidVersion)
                put("status", d.registrationStatus)
            }
        }))
        root.put("permissions", JSONArray(permissions.map { p ->
            JSONObject().apply {
                put("name", p.permissionName)
                put("status", p.status)
                put("sharedWithAdmin", p.sharedWithAdmin)
            }
        }))
        root.put("sharedMediaCount", media.size)
        root.put("sharedFilesCount", files.size)
        root.put("sharedContactsCount", contacts.size)
        root.put("consentEventsCount", consents.size)
        root.put("accessLogsCount", logs.size)
        return root.toString(2)
    }

    // --- ADMIN ACTIONS ---

    suspend fun adminSetAccountSuspended(targetUserId: String, suspend: Boolean): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            val adminUid = requireUserId()
            val status = if (suspend) "suspended" else "active"
            db.collection("users").document(targetUserId).update(
                mapOf(
                    "accountStatus" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAccessLog(
                userId = targetUserId,
                actorId = adminUid,
                actorRole = "admin",
                eventType = if (suspend) "ADMIN_SUSPENDED_ACCOUNT" else "ADMIN_REACTIVATED_ACCOUNT",
                summary = if (suspend) "Administrator suspended account" else "Administrator reactivated account",
                details = "Target User: $targetUserId"
            )
            writeNotification(
                userId = targetUserId,
                title = if (suspend) "Account Suspended" else "Account Reactivated",
                message = if (suspend) "An administrator suspended your Access Control Pro account." else "Your account was reactivated by an administrator.",
                category = "admin_action"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminDisconnectDevice(targetUserId: String, deviceId: String): Result<Unit> {
        val path = "devices/$deviceId"
        return try {
            val adminUid = requireUserId()
            db.collection("devices").document(deviceId).update(
                mapOf(
                    "registrationStatus" to "disconnected",
                    "locationSharingActive" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAccessLog(
                userId = targetUserId,
                actorId = adminUid,
                actorRole = "admin",
                eventType = "ADMIN_DISCONNECTED_DEVICE",
                summary = "Admin disconnected device $deviceId",
                details = "Device session terminated by administrator"
            )
            writeNotification(
                userId = targetUserId,
                title = "Device Disconnected by Admin",
                message = "Your device ($deviceId) was disconnected by an administrator.",
                category = "admin_action"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminRevokePermission(permission: PermissionState): Result<Unit> {
        val path = "permissions/${permission.id}"
        return try {
            val adminUid = requireUserId()
            db.collection("permissions").document(permission.id).update(
                mapOf(
                    "status" to "revoked",
                    "sharedWithAdmin" to false,
                    "lastUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeConsent(
                userId = permission.userId,
                deviceId = permission.deviceId,
                category = permission.permissionName,
                action = "admin_revoked",
                purpose = "Administrator revoked ${permission.permissionName} sharing",
                grantedToAdmin = false
            )
            writeAccessLog(
                userId = permission.userId,
                actorId = adminUid,
                actorRole = "admin",
                eventType = "ADMIN_REVOKED_PERMISSION",
                summary = "Admin revoked ${permission.permissionName}",
                details = "Device: ${permission.deviceId}"
            )
            writeNotification(
                userId = permission.userId,
                title = "Access Revoked by Admin",
                message = "Administrator revoked sharing for ${permission.permissionName}.",
                category = "admin_action"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminRemoveSharedMedia(media: SharedMedia): Result<Unit> {
        val path = "shared_media/${media.id}"
        return try {
            val adminUid = requireUserId()
            db.collection("shared_media").document(media.id).update(
                mapOf("status" to "removed_by_admin", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            writeAccessLog(
                userId = media.userId,
                actorId = adminUid,
                actorRole = "admin",
                eventType = "ADMIN_REMOVED_MEDIA",
                summary = "Admin removed media ${media.fileName}",
                details = "Media ID: ${media.id}"
            )
            writeNotification(
                userId = media.userId,
                title = "Shared Media Removed",
                message = "Administrator removed uploaded copy of ${media.fileName}.",
                category = "admin_action"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminRemoveSharedFile(file: SharedFile): Result<Unit> {
        val path = "shared_files/${file.id}"
        return try {
            val adminUid = requireUserId()
            db.collection("shared_files").document(file.id).update(
                mapOf("status" to "removed_by_admin", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            writeAccessLog(
                userId = file.userId,
                actorId = adminUid,
                actorRole = "admin",
                eventType = "ADMIN_REMOVED_FILE",
                summary = "Admin removed file ${file.fileName}",
                details = "File ID: ${file.id}"
            )
            writeNotification(
                userId = file.userId,
                title = "Shared File Removed",
                message = "Administrator removed uploaded copy of ${file.fileName}.",
                category = "admin_action"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminRemoveSharedContact(contact: SharedContact): Result<Unit> {
        val path = "shared_contacts/${contact.id}"
        return try {
            val adminUid = requireUserId()
            db.collection("shared_contacts").document(contact.id).update(
                mapOf("status" to "removed_by_admin", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            writeAccessLog(
                userId = contact.userId,
                actorId = adminUid,
                actorRole = "admin",
                eventType = "ADMIN_REMOVED_CONTACT",
                summary = "Admin removed shared contact ${contact.contactName}",
                details = "Contact ID: ${contact.id}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- INTERNAL LEDGER HELPERS ---

    private suspend fun recalculateCompletion(uid: String) {
        val perms = db.collection("permissions").whereEqualTo("userId", uid).get().await()
        val granted = perms.documents.count {
            val s = it.getString("status")
            s == "granted" || s == "picker_only"
        }
        val pct = ((granted * 100.0) / PermissionCatalog.all.size).toLong().coerceIn(0L, 100L)
        db.collection("users").document(uid).update(
            mapOf("permissionCompletionPct" to pct, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    private suspend fun writeConsent(
        userId: String,
        deviceId: String,
        category: String,
        action: String,
        purpose: String,
        grantedToAdmin: Boolean
    ) {
        val id = newDocId("consent")
        db.collection("consents").document(id).set(
            mapOf(
                "userId" to userId,
                "deviceId" to sanitizeId(deviceId),
                "category" to category.take(80),
                "action" to action,
                "purpose" to purpose.take(300),
                "grantedToAdmin" to grantedToAdmin,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    private suspend fun writeAccessLog(
        userId: String,
        actorId: String,
        actorRole: String,
        eventType: String,
        summary: String,
        details: String
    ) {
        val id = newDocId("log")
        db.collection("access_logs").document(id).set(
            mapOf(
                "userId" to userId,
                "actorId" to actorId,
                "actorRole" to actorRole,
                "eventType" to eventType.take(60),
                "summary" to summary.take(200),
                "details" to details.take(500),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    private suspend fun writeNotification(
        userId: String,
        title: String,
        message: String,
        category: String
    ) {
        val id = newDocId("notif")
        db.collection("notifications").document(id).set(
            mapOf(
                "userId" to userId,
                "title" to title.take(120),
                "message" to message.take(400),
                "category" to category,
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }
}
