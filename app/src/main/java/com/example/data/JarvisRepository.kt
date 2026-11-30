package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class JarvisRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        FirebaseAuth.getInstance()
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun conversationsCol(uid: String) = userDoc(uid).collection("conversations")
    private fun memoriesCol(uid: String) = userDoc(uid).collection("memories")

    suspend fun ensureUserProfile(
        displayName: String,
        preferredLanguage: String = "auto",
        voiceId: String = UserProfile.DEFAULT_VOICE_ID,
        memoryEnabled: Boolean = true
    ): Result<Unit> {
        val uid = requireUserId()
        val docRef = userDoc(uid)
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.take(100),
                    "preferredLanguage" to preferredLanguage,
                    "voiceId" to voiceId.take(128).ifBlank { UserProfile.DEFAULT_VOICE_ID },
                    "memoryEnabled" to memoryEnabled,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfilePreferences(
        preferredLanguage: String,
        voiceId: String,
        memoryEnabled: Boolean
    ): Result<Unit> {
        val uid = requireUserId()
        val docRef = userDoc(uid)
        return try {
            val payload = mapOf(
                "preferredLanguage" to preferredLanguage,
                "voiceId" to voiceId.take(128).ifBlank { UserProfile.DEFAULT_VOICE_ID },
                "memoryEnabled" to memoryEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeConversations(userId: String): Flow<List<ConversationMessage>> {
        val path = "users/$userId/conversations"
        return conversationsCol(userId)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(100)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ConversationMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun addConversationMessage(
        role: String,
        text: String,
        language: String,
        sourceTag: String = "conversation",
        toolSummary: String? = null
    ): Result<String> {
        val uid = requireUserId()
        val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val docRef = conversationsCol(uid).document(msgId)
        val trimmedText = text.trim().take(16000)
        if (trimmedText.isEmpty()) return Result.failure(IllegalArgumentException("Message text cannot be empty"))

        val payload = buildMap<String, Any> {
            put("userId", uid)
            put("role", role)
            put("text", trimmedText)
            put("language", language)
            put("sourceTag", sourceTag)
            if (!toolSummary.isNullOrBlank()) {
                put("toolSummary", toolSummary.trim().take(500))
            }
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }

        return try {
            docRef.set(payload).await()
            Result.success(msgId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun clearConversations(): Result<Unit> {
        val uid = requireUserId()
        val colRef = conversationsCol(uid)
        return try {
            val snap = colRef.get().await()
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, colRef.path)
            Result.failure(e)
        }
    }

    fun observeMemories(userId: String): Flow<List<MemoryItem>> {
        val path = "users/$userId/memories"
        return memoriesCol(userId)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    MemoryItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun addMemory(
        title: String,
        content: String,
        category: String = "note",
        language: String = "en",
        pinned: Boolean = false
    ): Result<String> {
        val uid = requireUserId()
        val memId = "mem_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val docRef = memoriesCol(uid).document(memId)
        val cleanTitle = title.trim().take(120)
        val cleanContent = content.trim().take(4000)
        require(cleanTitle.isNotEmpty()) { "Memory title cannot be empty" }
        require(cleanContent.isNotEmpty()) { "Memory content cannot be empty" }

        val validCategory = if (category in setOf("preference", "project", "note", "fact")) category else "note"
        val validLang = if (language in setOf("en", "hi", "mr")) language else "en"

        val payload = mapOf(
            "userId" to uid,
            "title" to cleanTitle,
            "content" to cleanContent,
            "category" to validCategory,
            "language" to validLang,
            "pinned" to pinned,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            docRef.set(payload).await()
            Result.success(memId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateMemory(memory: MemoryItem): Result<Unit> {
        val uid = requireUserId()
        require(memory.id.isNotBlank()) { "Memory ID must not be blank for update" }
        val docRef = memoriesCol(uid).document(memory.id)
        val validCategory = if (memory.category in setOf("preference", "project", "note", "fact")) memory.category else "note"
        val validLang = if (memory.language in setOf("en", "hi", "mr")) memory.language else "en"

        val payload = mapOf(
            "title" to memory.title.trim().take(120),
            "content" to memory.content.trim().take(4000),
            "category" to validCategory,
            "language" to validLang,
            "pinned" to memory.pinned,
            "updatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        val uid = requireUserId()
        require(memoryId.isNotBlank()) { "Memory ID must not be blank for delete" }
        val docRef = memoriesCol(uid).document(memoryId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }
}
