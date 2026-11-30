package com.example.data

import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun addAndObserveMemory_authenticatedOwner_succeeds() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repository = JarvisRepository(firestore, auth)

        val memId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.addMemory(
                title = "Voice Preference",
                content = "Use Marathi for morning news briefing.",
                category = "preference",
                language = "mr",
                pinned = true
            ).getOrThrow()
        }
        assertTrue(memId.isNotEmpty())

        val memories = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeMemories(uid).first { list -> list.any { it.id == memId } }
        }
        assertTrue(memories.any { it.id == memId && it.title == "Voice Preference" })
    }

    @Test
    fun addAndObserveConversation_authenticatedOwner_succeeds() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repository = JarvisRepository(firestore, auth)

        val msgId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.addConversationMessage(
                role = "jarvis",
                text = "आज मौसम की जानकारी प्राप्त करता हूँ।",
                language = "hi",
                sourceTag = "realtime_tool",
                toolSummary = "Live Weather"
            ).getOrThrow()
        }
        assertTrue(msgId.isNotEmpty())

        val messages = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeConversations(uid).first { list -> list.any { it.id == msgId } }
        }
        assertTrue(messages.any { it.id == msgId && it.language == "hi" })
    }

    @Test
    fun observeMemories_crossUserAccess_failsWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = JarvisRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.addMemory(
                title = "Alice Private",
                content = "Confidential project detail",
                category = "project",
                language = "en",
                pinned = false
            ).getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        val bobRepo = JarvisRepository(firestore, auth)

        var caught: Exception? = null
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                bobRepo.observeMemories(aliceUid).first()
            }
        } catch (e: Exception) {
            caught = e
        }
        val firestoreException = checkNotNull(caught?.unwrapFirestoreException()) {
            "Expected nested FirebaseFirestoreException, got $caught"
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreException.code)
    }

    @Test
    fun observeConversations_unauthenticatedUser_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val repository = JarvisRepository(firestore, auth)

        var caught: Exception? = null
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repository.observeConversations("some_uid").first()
            }
        } catch (e: Exception) {
            caught = e
        }
        val firestoreException = checkNotNull(caught?.unwrapFirestoreException()) {
            "Expected nested FirebaseFirestoreException, got $caught"
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreException.code)
    }

    private companion object {
        const val ALICE_EMAIL = "alice_jarvis@test.com"
        const val BOB_EMAIL = "bob_jarvis@test.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 4000L
    }
}
