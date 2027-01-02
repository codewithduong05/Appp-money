package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.MainActivity
import com.example.SoThuChiApplication
import com.example.data.db.AppDatabase
import com.example.data.preferences.AppThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Drives the real MainActivity. With UI_SCREENSHOTS=<directory> every step is also saved as a picture. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.Config(qualifiers = "w360dp-h740dp-xhdpi")
class AppFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<SoThuChiApplication>()
    private val finance get() = app.container.finance
    private var scenario: ActivityScenario<MainActivity>? = null

    /** Each test gets its own database file, but the class holding the singleton survives between tests. */
    @Before
    fun resetDatabase() {
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
    }

    /** On a phone androidx.startup does this; Robolectric does not run that provider. Jobs never start here. */
    @Before
    fun initializeWorkManager() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(app, Configuration.Builder().setExecutor { }.setTaskExecutor { }.build())
    }

    @After
    fun close() { scenario?.close() }

    private fun launch(sample: Boolean = true, theme: AppThemeMode = AppThemeMode.LIGHT) {
        app.container.preferences.setThemeMode(theme)
        if (sample) runBlocking { finance.loadSampleData() }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        await("home_month_facts")
    }

    private fun exists(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    private fun await(tag: String) = compose.waitUntil(tag, 10_000) { exists(hasTestTag(tag)) }
    private fun snackbarGone() = compose.waitUntil("snackbar gone", 10_000) { !exists(hasText("thành công", substring = true)) }
    private fun awaitSelected(tag: String) = compose.waitUntil("$tag selected", 10_000) { exists(hasTestTag(tag) and isSelected()) }
    private fun awaitText(text: String) = compose.waitUntil(text, 10_000) { exists(hasText(text, substring = true)) }
    private fun tap(tag: String) { await(tag); compose.onAllNodesWithTag(tag).onFirst().performClick(); compose.waitForIdle() }
    private fun tapText(text: String) { awaitText(text); compose.onAllNodesWithText(text).onLast().performClick(); compose.waitForIdle() }
    private fun scrollTo(tag: String) = compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasTestTag(tag))
    private fun db(block: suspend () -> Boolean) = compose.waitUntil("database", 10_000) { runBlocking { block() } }

    private fun shot(name: String) {
        val directory = System.getenv("UI_SCREENSHOTS")?.let(::File) ?: return
        compose.waitForIdle()
        directory.mkdirs()
        // The topmost window: a sheet or dialog if one is open.
        val view = (compose.onAllNodes(isRoot()).onLast().fetchSemanticsNode().root as ViewRootForTest).view.rootView
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(image)) }
        File(directory, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `record, edit, duplicate, delete and undo`() {
        launch(sample = false)
        shot("empty-home")
        tap("fab_add_transaction")
        await("tx_save_button")
        compose.onNodeWithTag("tx_save_button").assertIsNotEnabled()
        compose.onNodeWithTag("tx_amount_input").performTextInput("45000")
        shot("editor")
        compose.onNodeWithTag("tx_save_button").performScrollTo()
        tap("tx_save_button")
        db { finance.readSnapshot().transactions.singleOrNull()?.amount == 45_000L }
        assertEquals(-45_000L, runBlocking { finance.readSnapshot().wallets.single().balance })

        tap("nav_transactions")
        snackbarGone()
        tap("tx_row_1")
        await("tx_duplicate")
        shot("detail")
        tap("tx_duplicate")
        await("tx_save_button")
        compose.onNodeWithTag("tx_save_button").performScrollTo()
        tap("tx_save_button")
        db { finance.countTransactions() == 2 }

        snackbarGone()
        tap("tx_row_2")
        tap("delete_transaction_button")
        shot("delete-confirm")
        tapText("Xóa")
        db { finance.countTransactions() == 1 }
        tapText("Hoàn tác")
        db { finance.countTransactions() == 2 }
        assertEquals(-90_000L, runBlocking { finance.readSnapshot().wallets.single().balance })
    }

    @Test
    fun `every screen opens with sample data`() {
        launch()
        shot("home")
        scrollTo("home_insights"); shot("home-2")
        scrollTo("home_view_all_transactions"); shot("home-3")
        tap("nav_transactions"); await("tx_search_input"); shot("transactions")
        scrollTo("tx_filter_transfer"); tap("tx_filter_transfer"); shot("transactions-transfer")
        tap("nav_budgets"); shot("budgets")
        tap("nav_reports"); await("reports_type_expense"); shot("reports")
        scrollTo("reports_trend_12"); shot("reports-2")
        tap("reports_trend_12"); awaitSelected("reports_trend_12"); shot("reports-3")
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasTestTag("reports_period_year"))
        tap("reports_period_year"); awaitSelected("reports_period_year"); awaitText("Năm 2"); shot("reports-year")
    }

    @Test
    fun `settings and their pages open`() {
        launch()
        tap("home_settings_sync_button"); await("settings_account"); shot("settings")
        tap("settings_account"); await("google_sign_in_button"); shot("account")
        scenario!!.recreate()
        listOf("recurring", "goals", "templates", "dashboard", "safety_copies", "wallets", "categories").forEach { page ->
            compose.waitForIdle()
            tap("home_settings_sync_button")
            await("settings_$page")
            compose.onNodeWithTag("settings_$page").performScrollTo()
            tap("settings_$page")
            shot("page-$page")
            val add = mapOf("recurring" to "Thêm giao dịch định kỳ", "goals" to "Thêm mục tiêu", "wallets" to "Thêm ví mới")[page]
            if (add != null) { tapText(add); shot("page-$page-add") }
            scenario!!.recreate()
        }
        assertTrue(exists(hasTestTag("home_month_facts")))
    }

    @Test
    fun `dark theme`() {
        launch(theme = AppThemeMode.DARK)
        shot("dark-home")
        tap("nav_reports"); await("reports_type_expense"); scrollTo("reports_trend_12"); shot("dark-reports")
        tap("home_settings_sync_button".takeIf { exists(hasTestTag(it)) } ?: "nav_home")
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `small screen with large text`() {
        RuntimeEnvironment.setFontScale(1.5f)
        launch()
        shot("small-home")
        tap("nav_transactions"); await("tx_search_input"); shot("small-transactions")
        tap("nav_budgets"); shot("small-budgets")
        tap("nav_reports"); await("reports_type_expense"); shot("small-reports")
        scrollTo("reports_trend_12"); shot("small-reports-2")
        tap("nav_home"); tap("home_settings_sync_button"); await("settings_account"); shot("small-settings")
        tap("settings_account"); await("google_sign_in_button"); shot("small-account")
    }
}
