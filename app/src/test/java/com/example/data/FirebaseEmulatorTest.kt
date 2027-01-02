package com.example.data

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.TestDevice
import com.example.data.auth.AuthRepository
import com.example.data.auth.AuthState
import com.example.data.backup.BackupOutcome
import com.example.data.backup.CloudBackupRepository
import com.example.data.cloud.CloudException
import com.example.data.cloud.FirestoreGateway
import com.example.data.sync.FirestoreSyncRemote
import com.example.data.sync.LinkMode
import com.example.data.sync.SyncEngine
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.util.UUID

/**
 * The production auth, backup and sync code against real Firebase emulators with the real rules file.
 * Skipped unless started through `npm run test:e2e`. It does not cover Google's account picker.
 */
@RunWith(AndroidJUnit4::class)
class FirebaseEmulatorTest {
    private val apps = mutableListOf<FirebaseApp>()
    private val firestoreHost: String? = System.getenv("FIRESTORE_EMULATOR_HOST")
    private val authHost: String? = System.getenv("FIREBASE_AUTH_EMULATOR_HOST")

    @Before
    fun requireEmulators() = assumeTrue("Firebase emulators are not running", firestoreHost != null && authHost != null)

    @After
    fun shutDown() = apps.forEach { FirebaseFirestore.getInstance(it, DATABASE).terminate() }

    private inner class Phone(name: String, firestore: String = firestoreHost!!) {
        val device = TestDevice("$name-${UUID.randomUUID()}")
        private val app = FirebaseApp.initializeApp(
            ApplicationProvider.getApplicationContext(),
            FirebaseOptions.Builder().setProjectId("demo-sothuchi").setApiKey("fake").setApplicationId("1:1:android:1").build(),
            name + UUID.randomUUID()
        ).also { apps += it }
        val firebaseAuth = FirebaseAuth.getInstance(app).apply {
            useEmulator(authHost!!.substringBefore(':'), authHost.substringAfter(':').toInt())
        }
        val auth = AuthRepository(firebaseAuth, "client")
        val db = FirebaseFirestore.getInstance(app, DATABASE).apply {
            firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setHost(firestore).setSslEnabled(false)
                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build()
        }
        private val gateway = FirestoreGateway(db)
        val backup = CloudBackupRepository(gateway, device.finance, device.preferences, device.safetyCopies, name)
        val engine = SyncEngine(device.database, device.finance, FirestoreSyncRemote(gateway), device.preferences, device.safetyCopies) { device.time }

        suspend fun signIn(account: String): String {
            auth.signInWithIdToken(firebaseAuth, """{"sub":"$account","email":"$account@example.com","email_verified":true}""")
            return (auth.state.value as AuthState.Authenticated).uid
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    /** Firebase Auth answers on the main looper, which Robolectric only runs when asked. */
    private fun test(block: suspend () -> Unit) {
        val job = CoroutineScope(Dispatchers.Default).async { runCatching { block() } }
        val deadline = System.currentTimeMillis() + 90_000L
        while (!job.isCompleted && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        assertTrue("timed out", job.isCompleted)
        job.getCompleted().getOrThrow()
    }

    private fun account() = "user" + UUID.randomUUID().toString().filter { it.isDigit() }

    private suspend fun documents(phone: Phone, uid: String, name: String) =
        phone.db.collection("users/$uid/$name").get(Source.SERVER).await().size()

    private suspend fun expectFailure(block: suspend () -> Unit): CloudException {
        try { block() } catch (e: CloudException) { return e }
        throw AssertionError("expected a CloudException")
    }

    @Test
    fun `sign in, session and sign out`() = test {
        val phone = Phone("a")
        assertEquals(AuthState.Unauthenticated, phone.auth.state.value)
        val name = account()
        val uid = phone.signIn(name)
        assertEquals(uid, phone.auth.currentUid)
        assertEquals("the same Google account always maps to the same uid", uid, Phone("b").signIn(name))
        phone.auth.verifySession()
        assertTrue(phone.auth.state.value is AuthState.Authenticated)
        phone.auth.signOut(phone.device.context)
        assertEquals(AuthState.Unauthenticated, phone.auth.state.value)
    }

    @Test
    fun `backup and restore on a second phone reproduce everything`() = test {
        val name = account()
        val old = Phone("old")
        val uid = old.signIn(name)
        old.device.finance.loadSampleData()
        // More than one write chunk and more than one read page.
        val wallet = old.device.dao.getAllWalletsList().first()
        old.device.dao.insertTransactions((1L..1_050L).map { old.device.tx(wallet, it, com.example.data.model.TransactionType.EXPENSE).copy(yearMonth = "2026-06") })
        old.device.dao.recomputeBalances()
        assertTrue(old.backup.backup(uid, replaceForeign = false) is BackupOutcome.Done)

        val fresh = Phone("new")
        assertEquals(uid, fresh.signIn(name))
        fresh.device.finance.ensureSeeded()
        // The incident that destroyed backups: a new phone must not replace what it has not seen.
        assertTrue(fresh.backup.backup(uid, replaceForeign = false) is BackupOutcome.WouldReplace)

        val before = fresh.device.describe()
        val candidate = fresh.backup.prepareRestore(uid)
        assertEquals("a preview changes nothing", before, fresh.device.describe())
        fresh.backup.applyRestore(uid, candidate)
        assertEquals(old.device.describe(), fresh.device.describe())
        assertEquals(1, fresh.device.safetyCopies.list().size)

        // The second backup replaces the first one and cleans up after it.
        val total = fresh.device.transactions().size
        fresh.device.finance.deleteTransaction(fresh.device.transactions().first())
        assertTrue(fresh.backup.backup(uid, replaceForeign = false) is BackupOutcome.Done)
        assertEquals(total - 1, documents(fresh, uid, "transactions"))
        assertEquals(total - 1, fresh.backup.fetchMeta(uid)!!.counts.transactions)
    }

    @Test
    fun `nobody else can read or write the data`() = test {
        val owner = Phone("owner")
        val uid = owner.signIn(account())
        owner.device.finance.loadSampleData()
        owner.backup.backup(uid, replaceForeign = false)
        val stranger = Phone("stranger")
        stranger.signIn(account())
        stranger.device.finance.ensureSeeded()
        assertFalse(expectFailure { stranger.backup.fetchMeta(uid) }.retryable)
        expectFailure { stranger.backup.prepareRestore(uid) }
        expectFailure { stranger.backup.backup(uid, replaceForeign = true) }
        expectFailure { stranger.engine.link(uid, LinkMode.MERGE) }
        expectFailure { Phone("signed-out").backup.fetchMeta(uid) }
    }

    @Test
    fun `two phones synchronize through Firestore`() = test {
        val name = account()
        val a = Phone("a"); val b = Phone("b")
        val uid = a.signIn(name); b.signIn(name)
        a.device.finance.loadSampleData()
        a.engine.link(uid, LinkMode.MERGE)
        b.engine.link(uid, LinkMode.USE_CLOUD)
        assertEquals(a.device.describe(), b.device.describe())

        a.device.time += 1_000L; b.device.time += 2_000L
        val shared = a.device.transactions().first { it.note.isNotBlank() }
        val onB = b.device.transactions().single { it.timestamp == shared.timestamp && it.note == shared.note && it.amount == shared.amount }
        a.device.finance.saveTransaction(shared.copy(amount = 111L))
        b.device.finance.saveTransaction(onB.copy(amount = 222L))
        b.device.finance.deleteTransaction(b.device.transactions().first { it.id != onB.id })
        repeat(2) { a.engine.sync(uid); b.engine.sync(uid) }
        assertEquals(a.device.describe(), b.device.describe())
        assertTrue(a.device.transactions().any { it.amount == 222L })
        assertEquals(emptyList<Any>(), a.device.syncDao.getUnsynced() + b.device.syncDao.getUnsynced())
    }

    @Test
    fun `an unreachable server is reported and changes nothing`() = test {
        val phone = Phone("offline", firestore = "127.0.0.1:1")
        val uid = phone.signIn(account())
        phone.device.finance.loadSampleData()
        val before = phone.device.describe()
        val started = System.currentTimeMillis()
        assertTrue(expectFailure { phone.backup.backup(uid, replaceForeign = false) }.retryable)
        assertTrue("must not hang", System.currentTimeMillis() - started < 60_000L)
        assertEquals(before, phone.device.describe())
    }

    private companion object { const val DATABASE = "ai-studio-android-cashflow-3e0dd145-461d-411c-895f-8a210d9bc77f" }
}
