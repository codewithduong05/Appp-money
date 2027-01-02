package com.example.ui.viewmodel

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.backup.LocalArchive
import com.example.data.backup.SnapshotValidator
import com.example.data.model.RecurringRuleEntity
import com.example.data.model.SavingsGoalEntity
import com.example.data.model.TxTemplateEntity
import com.example.data.repository.SnapshotCounts
import com.example.domain.ValidationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

enum class ExportFormat(val label: String, val mime: String, val extension: String) {
    JSON("JSON (khôi phục được)", "application/json", "json"),
    CSV("CSV (mở bằng Excel)", "text/csv", "csv")
}

/** A file or local copy that was read and checked, waiting for the user's confirmation. */
data class ImportPreview(val source: String, val result: SnapshotValidator.Result, val localCounts: SnapshotCounts)

/** Recurring transactions, savings goals, templates, files and local safety copies. */
class ToolsViewModel(private val container: AppContainer) : ViewModel() {
    private val finance = container.finance

    val rules: StateFlow<List<RecurringRuleEntity>> = finance.recurringRules.asState()
    val goals: StateFlow<List<SavingsGoalEntity>> = finance.goals.asState()
    val templates: StateFlow<List<TxTemplateEntity>> = finance.templates.asState()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _importPreview = MutableStateFlow<ImportPreview?>(null)
    val importPreview: StateFlow<ImportPreview?> = _importPreview.asStateFlow()

    private val _safetyCopies = MutableStateFlow<List<File>>(emptyList())
    val safetyCopies: StateFlow<List<File>> = _safetyCopies.asStateFlow()

    private fun <T> Flow<List<T>>.asState() =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun attempt(success: String?, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                success?.let { _messages.emit(it) }
            } catch (e: ValidationException) {
                _messages.emit(e.message)
            } catch (e: IOException) {
                _messages.emit("Không đọc hoặc ghi được tệp. Vui lòng thử lại.")
            } catch (e: SecurityException) {
                _messages.emit("Ứng dụng không có quyền truy cập tệp này.")
            }
        }
    }

    private fun change(success: String?, block: suspend () -> Unit) = attempt(success) {
        block()
        container.scheduler.requestSync()
    }

    fun saveRule(rule: RecurringRuleEntity) = change("Đã lưu giao dịch định kỳ") {
        finance.saveRecurringRule(rule)
        finance.generateDueRecurring()
    }
    fun deleteRule(id: Long) = change("Đã xóa giao dịch định kỳ") { finance.deleteRecurringRule(id) }
    fun saveGoal(goal: SavingsGoalEntity) = change("Đã lưu mục tiêu ${goal.name.trim()}") { finance.saveGoal(goal) }
    fun deleteGoal(id: Long) = change("Đã xóa mục tiêu") { finance.deleteGoal(id) }
    fun deleteTemplate(id: Long) = change("Đã xóa mẫu") { finance.deleteTemplate(id) }

    fun export(format: ExportFormat, resolver: ContentResolver, target: Uri) = attempt("Đã xuất tệp ${format.extension.uppercase()}") {
        val snapshot = finance.readSnapshot()
        withContext(Dispatchers.IO) {
            val text = if (format == ExportFormat.JSON) LocalArchive.toJson(snapshot) else LocalArchive.toCsv(snapshot)
            // "wt" truncates: overwriting a longer file must not leave its tail behind.
            val stream = resolver.openOutputStream(target, "wt") ?: throw IOException("No stream")
            stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
    }

    fun readImport(resolver: ContentResolver, source: Uri) = attempt(null) {
        val text = withContext(Dispatchers.IO) {
            val stream = resolver.openInputStream(source) ?: throw IOException("No stream")
            stream.use { input ->
                val bytes = input.readBytesAtMost(MAX_IMPORT_BYTES) ?: throw ValidationException("Tệp quá lớn (tối đa 50 MB).")
                String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
            }
        }
        preview("tệp đã chọn", text)
    }

    fun readSafetyCopy(file: File) = attempt(null) {
        preview("bản dự phòng trên máy", withContext(Dispatchers.IO) { file.readText() })
    }

    private suspend fun preview(source: String, json: String) {
        val result = withContext(Dispatchers.Default) { LocalArchive.fromJson(json) }
        _importPreview.value = ImportPreview(source, result, finance.readSnapshot().counts)
    }

    fun cancelImport() { _importPreview.value = null }

    fun confirmImport(onReplaced: () -> Unit) {
        val preview = _importPreview.value ?: return
        _importPreview.value = null
        replace("Đã khôi phục ${preview.result.snapshot.counts.describe()}", onReplaced) {
            finance.replaceWithSnapshot(preview.result.snapshot)
        }
    }

    fun loadSampleData(onReplaced: () -> Unit) = replace("Đã nạp dữ liệu mẫu", onReplaced) { finance.loadSampleData() }
    fun startFresh(onReplaced: () -> Unit) = replace("Đã xóa dữ liệu, bắt đầu sổ mới", onReplaced) { finance.startFresh() }

    /** Every wholesale replacement keeps a copy of what it replaces; if that fails, nothing is replaced. */
    private fun replace(success: String, onReplaced: () -> Unit, block: suspend () -> Unit) = attempt(success) {
        val current = finance.readSnapshot()
        withContext(Dispatchers.IO) { container.safetyCopies.save(current) }
        block()
        refreshSafetyCopies()
        onReplaced()
    }

    fun refreshSafetyCopies() {
        viewModelScope.launch { _safetyCopies.value = withContext(Dispatchers.IO) { container.safetyCopies.list() } }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ToolsViewModel(container) as T
    }

    private companion object { const val MAX_IMPORT_BYTES = 50 * 1024 * 1024 }
}

private fun java.io.InputStream.readBytesAtMost(limit: Int): ByteArray? {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val n = read(buffer)
        if (n < 0) return out.toByteArray()
        if (out.size() + n > limit) return null
        out.write(buffer, 0, n)
    }
}
