package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled

import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag

import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.at
import com.example.data.auth.AuthState
import com.example.data.backup.BackupMeta
import com.example.data.backup.CloudProgress
import com.example.data.model.SyncConflictEntity
import com.example.data.repository.SnapshotCounts
import com.example.data.sync.LinkMode
import com.example.ui.sheets.AccountActions
import com.example.ui.sheets.AccountContent
import com.example.ui.theme.SoThuChiTheme
import com.example.ui.viewmodel.AccountNotice
import com.example.ui.viewmodel.AccountUiState
import com.example.ui.viewmodel.CloudTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h900dp-xhdpi")
class AccountContentTest {
    @get:Rule val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions = object : AccountActions {
        override fun signIn() { calls += "signIn" }
        override fun signOut() { calls += "signOut" }
        override fun dismissAuthError() = Unit
        override fun backupNow(replaceForeign: Boolean) { calls += "backup $replaceForeign" }
        override fun cancelReplace() = Unit
        override fun prepareRestore() { calls += "prepareRestore" }
        override fun confirmRestore() { calls += "confirmRestore" }
        override fun cancelRestore() = Unit
        override fun setAutoBackup(enabled: Boolean) = Unit
        override fun enableSync() { calls += "enableSync" }
        override fun linkWith(mode: LinkMode) = Unit
        override fun cancelLink() = Unit
        override fun disableSync() = Unit
        override fun syncNow() { calls += "syncNow" }
        override fun retry(task: CloudTask) { calls += "retry $task" }
        override fun restoreConflict(id: Long) = Unit
        override fun acceptConflict(id: Long) = Unit
        override fun refreshBackupInfo() = Unit
    }

    private val signedIn = AccountUiState(auth = AuthState.Authenticated("uid", "lan@example.com", "Lan"), backupKnown = true)
    private val backup = BackupMeta("s1", "Pixel 8", "d1", SnapshotCounts(3, 37, 1_204, 6), 3, at(2026, 6, 15, 9))
    private var state by mutableStateOf(signedIn)

    private fun show(name: String, next: AccountUiState) {
        state = next
        compose.waitForIdle()
        val directory = System.getenv("UI_SCREENSHOTS")?.let(::File)?.apply { mkdirs() } ?: return
        val view = (compose.onNode(isRoot()).fetchSemanticsNode().root as ViewRootForTest).view.rootView
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(image)) }
        File(directory, "account-$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun count(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().size
    private fun tap(tag: String) { compose.onNodeWithTag(tag).performScrollTo().performClick() }

    @Test
    fun `every cloud state is shown truthfully`() {
        compose.setContent {
            SoThuChiTheme(darkTheme = false) {
                Column(
                    Modifier.background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) { AccountContent(state, actions) }
            }
        }

        show("error", AccountUiState(auth = AuthState.Error("Không có kết nối mạng. Vui lòng thử lại.")))
        compose.onNodeWithTag("auth_error").assertIsDisplayed()
        assertFalse(state.isProtected)

        show("no-backup", signedIn)
        assertFalse("being signed in is not a backup", state.isProtected)
        tap("cloud_backup_now_button")
        assertEquals("backup false", calls.last())

        show("foreign", signedIn.copy(backup = backup, backupIsForeign = true))
        compose.onNodeWithTag("restore_required").assertExists()
        assertFalse(state.isProtected)
        tap("cloud_restore_button")
        assertEquals("prepareRestore", calls.last())

        show("running", signedIn.copy(backup = backup, task = CloudTask.BACKUP, progress = CloudProgress("Đang tải dữ liệu lên", 400, 1_250)))
        compose.onNodeWithTag("cloud_progress").assertExists()
        compose.onNodeWithTag("cloud_backup_now_button").assertIsNotEnabled()

        show("failed", signedIn.copy(backup = backup, notice = AccountNotice("Không có kết nối mạng. Bản sao lưu cũ vẫn còn nguyên.", true, CloudTask.BACKUP)))
        tap("cloud_retry")
        assertEquals("retry BACKUP", calls.last())

        show("done", signedIn.copy(backup = backup, notice = AccountNotice("Đã sao lưu và máy chủ xác nhận đủ 1.250 bản ghi.", false)))
        assertTrue(state.isProtected)
        assertEquals(0, count("cloud_retry"))

        show("offline", signedIn.copy(backup = backup, isOnline = false))

        show("sync", signedIn.copy(
            backup = backup, syncEnabled = true, lastSyncAt = at(2026, 6, 15, 10), pendingChanges = 2,
            conflicts = listOf(SyncConflictEntity(1, "TRANSACTION", "x", "Giao dịch · Cơm trưa · 45000 ₫", "Giữ bản từ thiết bị khác (sửa sau)", "{}", at(2026, 6, 15)))
        ))
        compose.onNodeWithTag("conflict_list").assertExists()
        assertFalse("pending changes are not protected yet", state.isProtected)
        tap("sync_now_button")
        assertEquals("syncNow", calls.last())
    }
}
