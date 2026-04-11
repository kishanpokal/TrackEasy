package com.kishan.trackeasy.viewmodel

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kishan.trackeasy.data.RecurringRepository
import com.kishan.trackeasy.models.RecurringTransaction
import com.kishan.trackeasy.utils.RecurrenceEngine
import com.kishan.trackeasy.workers.RecurringWorkerScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * ViewModel for all recurring transaction screens.
 * Provides: real-time list (active/paused), form state, CRUD operations, live preview.
 */
class RecurringViewModel(
    private val repo: RecurringRepository,
    private val uid: String
) : ViewModel() {

    companion object {
        private const val TAG = "RecurringVM"
    }

    // ── Real-time recurring list ──

    val recurrings: StateFlow<List<RecurringTransaction>> = repo.getRecurringsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        // Migrate any onboarding salary recurrences into the standard format
        viewModelScope.launch {
            repo.migrateOnboardingRecurrences()
        }
    }

    val active: StateFlow<List<RecurringTransaction>> = recurrings
        .map { list -> list.filter { it.status == "active" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val paused: StateFlow<List<RecurringTransaction>> = recurrings
        .map { list -> list.filter { it.status == "paused" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ── UI State ──

    private val _uiState = MutableStateFlow(RecurringUiState())
    val uiState: StateFlow<RecurringUiState> = _uiState.asStateFlow()

    // ── Form State ──

    var formState: RecurringFormState by mutableStateOf(RecurringFormState())
        private set

    // ──────────────────────────────────────────────
    //  Form Operations
    // ──────────────────────────────────────────────

    /** Functional update pattern — never expose mutable state directly. */
    fun updateForm(update: RecurringFormState.() -> RecurringFormState) {
        formState = formState.update()
    }

    /** Resets form to defaults for creating a new recurring. */
    fun resetForm() {
        formState = RecurringFormState()
    }

    /** Populates formState from an existing template for editing. */
    fun loadForEdit(id: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val template = recurrings.value.find { it.id == id } 
                    ?: repo.getRecurring(id).getOrNull()

                if (template != null) {
                    formState = RecurringFormState(
                        id = template.id,
                        type = template.type,
                        title = template.title,
                        amount = if (template.amount > 0) template.amount.toString() else "",
                        category = template.category,
                        note = template.note,
                        startDate = template.recurringStartDate.ifBlank { LocalDate.now().toString() },
                        time = template.recurringTime.ifBlank { "08:00" },
                        frequency = template.recurringFrequency,
                        interval = template.recurringInterval.coerceAtLeast(1).toString(),
                        selectedWeekdays = template.recurringWeekdays,
                        monthDay = (template.recurringMonthDays.firstOrNull()
                            ?: try { LocalDate.parse(template.recurringStartDate).dayOfMonth } catch (_: Exception) { 1 }).toString(),
                        endType = template.recurringEndType,
                        endAfterCount = (template.recurringEndCount ?: 12).toString(),
                        endOnDate = template.recurringEndDate,
                        isEditMode = true
                    )
                }
            } catch (_: Exception) {
                showError("Failed to load recurring for edit")
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    // ──────────────────────────────────────────────
    //  CRUD Operations
    // ──────────────────────────────────────────────

    /** Create or update a recurring template based on formState. */
    fun saveRecurring(context: android.content.Context, currency: String, onSuccess: () -> Unit = {}) {
        val form = formState
        val cleanAmount = form.amount.replace(",", "").toDoubleOrNull()
        // Enforce minimum interval of 1 — never allow 0 or empty
        val parsedInterval = (form.interval.toIntOrNull() ?: 1).coerceAtLeast(1)
        val parsedMonthDay = if (form.frequency == "MONTHLY") form.monthDay.toIntOrNull() ?: 0 else 1
        val parsedEndCount = form.endAfterCount.toIntOrNull() ?: 1

        if (form.title.isBlank() || cleanAmount == null || cleanAmount <= 0) {
            showError("Please fill in title and a valid amount")
            return
        }

        if (form.frequency == "MONTHLY" && (parsedMonthDay < 1 || parsedMonthDay > 31)) {
            showError("Please enter a valid day of the month (1-31)")
            return
        }

        if (form.endType == "after" && parsedEndCount <= 0) {
            showError("Please enter a valid occurrences count")
            return
        }

        // ── Past start date warning ──
        // If the start date is in the past and this is a new template, warn the user
        // that missed occurrences will be generated immediately.
        val startDate = form.startDate.ifBlank { LocalDate.now().toString() }
        val parsedStartDate = try { LocalDate.parse(startDate) } catch (_: Exception) { LocalDate.now() }

        Log.d(TAG, "┌─── saveRecurring() ───")
        Log.d(TAG, "│ Title: '${form.title}' | Type: ${form.type}")
        Log.d(TAG, "│ Amount: $cleanAmount | Currency: $currency")
        Log.d(TAG, "│ Start: $startDate | Time: ${form.time}")
        Log.d(TAG, "│ Frequency: ${form.frequency} every $parsedInterval")
        Log.d(TAG, "│ Edit mode: ${form.isEditMode}")
        if (parsedStartDate.isBefore(LocalDate.now()) && !form.isEditMode) {
            Log.w(TAG, "│ ⚠ Start date is in the past — catch-up will generate missed transactions")
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                val monthDays = if (form.frequency == "MONTHLY") {
                    listOf(parsedMonthDay)
                } else emptyList()

                val template = RecurringTransaction(
                    id = form.id,
                    ownerId = uid,
                    userId = uid,
                    type = form.type,
                    title = form.title.trim(),
                    amount = cleanAmount,
                    currency = currency,
                    category = form.category,
                    note = form.note.trim(),
                    isRecurring = true,
                    recurringType = form.type,
                    recurringStartDate = startDate,
                    recurringTime = form.time,
                    recurringFrequency = form.frequency,
                    recurringInterval = parsedInterval,
                    recurringWeekdays = if (form.frequency == "WEEKLY") form.selectedWeekdays.sorted() else emptyList(),
                    recurringMonthDays = monthDays,
                    recurringEndType = form.endType,
                    recurringEndCount = if (form.endType == "after") parsedEndCount else null,
                    recurringEndDate = if (form.endType == "onDate") form.endOnDate else null,
                    timezone = java.util.TimeZone.getDefault().id,
                    status = "active"
                )

                // Pre-compute nextRunDate
                val nextRun = RecurrenceEngine.computeNextRunDate(
                    template,
                    LocalDate.now().minusDays(1) // include today
                )

                val templateWithNext = template.copy(nextRunDate = nextRun?.toString())
                Log.d(TAG, "│ Pre-computed nextRunDate: $nextRun")

                val result = if (form.isEditMode) {
                    repo.updateRecurring(templateWithNext)
                        .map { form.id }
                } else {
                    repo.addRecurring(templateWithNext)
                }

                result.onSuccess { savedId ->
                    Log.d(TAG, "│ ✓ Saved to Firestore with id: $savedId")

                    val now = LocalDateTime.now()

                    // Check if today is an occurrence and the chosen time has already passed.
                    // If so, schedule an immediate catch-up so the transaction fires right away.
                    val todayDate = LocalDate.now()
                    val chosenTime = try { LocalTime.parse(form.time) } catch (_: Exception) { LocalTime.of(8, 0) }
                    val todayExact = LocalDateTime.of(todayDate, chosenTime)
                    val isOccurrenceToday = RecurrenceEngine.isOccurrenceDate(templateWithNext, todayDate)
                    val alreadyProcessedToday = templateWithNext.lastProcessedDate == todayDate.toString()

                    Log.d(TAG, "│ Today check: isOccurrence=$isOccurrenceToday, timePassed=${todayExact.isBefore(now)}, alreadyProcessed=$alreadyProcessedToday")

                    val immediateList = if (isOccurrenceToday && todayExact.isBefore(now) && !alreadyProcessedToday) {
                        // Schedule this one to fire immediately (it's overdue from today)
                        Log.d(TAG, "│ ⏰ Scheduling immediate catch-up for today's overdue occurrence")
                        listOf(now.plusSeconds(5))
                    } else {
                        emptyList()
                    }

                    val futureList = RecurrenceEngine.nextExactOccurrences(templateWithNext, now, 3)
                    Log.d(TAG, "│ Future occurrences to schedule: ${futureList.size}")
                    futureList.forEachIndexed { i, dt ->
                        Log.d(TAG, "│   [$i] $dt")
                    }

                    val allScheduled = immediateList + futureList
                    RecurringWorkerScheduler.scheduleExact(context, savedId, allScheduled, uid)

                    Log.d(TAG, "│ ✓ Scheduled ${allScheduled.size} workers (${immediateList.size} immediate + ${futureList.size} future)")
                    Log.d(TAG, "└─── saveRecurring() complete ───")

                    showSuccess(if (form.isEditMode) "Recurring updated ✓" else "Recurring saved ✓")
                    onSuccess()
                }.onFailure { e ->
                    Log.e(TAG, "│ ✗ Save failed: ${e.message}", e)
                    Log.d(TAG, "└─── saveRecurring() FAILED ───")
                    showError("Failed: ${e.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "│ ✗ Save exception: ${e.message}", e)
                Log.d(TAG, "└─── saveRecurring() FAILED ───")
                showError("Save failed: ${e.message}")
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    /** Soft delete a recurring template. */
    fun deleteRecurring(context: android.content.Context, id: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                repo.deleteRecurring(id).onSuccess {
                    RecurringWorkerScheduler.cancelExact(context, id)
                    Log.d(TAG, "✓ Recurring deleted & workers cancelled: $id")
                    showSuccess("Recurring deleted")
                    onSuccess()
                }.onFailure { e ->
                    Log.e(TAG, "✗ Delete failed: ${e.message}")
                    showError("Delete failed: ${e.message}")
                }
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    /** Toggle pause/resume for a recurring template. */
    fun togglePause(context: android.content.Context, template: RecurringTransaction) {
        viewModelScope.launch {
            try {
                repo.togglePause(template.id, template.status).onSuccess {
                    if (template.status == "active") {
                        // Pausing — cancel all scheduled workers
                        RecurringWorkerScheduler.cancelExact(context, template.id)
                        Log.d(TAG, "⏸ Paused '${template.title}' — workers cancelled")
                    } else {
                        // Resuming — re-schedule future occurrences
                        val nextExactList = RecurrenceEngine.nextExactOccurrences(
                            template, LocalDateTime.now(), 3
                        )
                        RecurringWorkerScheduler.scheduleExact(
                            context, template.id, nextExactList, uid
                        )
                        Log.d(TAG, "▶ Resumed '${template.title}' — scheduled ${nextExactList.size} workers")
                    }

                    val action = if (template.status == "active") "paused" else "resumed"
                    showSuccess("Recurring $action")
                }.onFailure { e ->
                    Log.e(TAG, "✗ Toggle failed: ${e.message}")
                    showError("Toggle failed: ${e.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "✗ Toggle exception: ${e.message}", e)
                showError("Toggle failed: ${e.message}")
            }
        }
    }

    // ──────────────────────────────────────────────
    //  Preview
    // ──────────────────────────────────────────────

    /**
     * Computes next 6 occurrence dates from formState using RecurrenceEngine.
     * Live preview — call whenever form changes.
     */
    fun previewOccurrences(): List<LocalDate> {
        val form = formState
        val startDate = form.startDate.ifBlank { LocalDate.now().toString() }
        val monthDays = if (form.frequency == "MONTHLY") {
            val d = form.monthDay.toIntOrNull() ?: 1
            listOf(d)
        } else emptyList()

        val template = RecurringTransaction(
            recurringStartDate = startDate,
            recurringFrequency = form.frequency,
            recurringInterval = (form.interval.toIntOrNull() ?: 1).coerceAtLeast(1),
            recurringWeekdays = if (form.frequency == "WEEKLY") form.selectedWeekdays.sorted() else emptyList(),
            recurringMonthDays = monthDays,
            recurringEndType = form.endType,
            recurringEndCount = if (form.endType == "after") form.endAfterCount.toIntOrNull() ?: 1 else null,
            recurringEndDate = if (form.endType == "onDate") form.endOnDate else null
        )

        return try {
            val from = try {
                LocalDate.parse(startDate).minusDays(1)
            } catch (_: Exception) {
                LocalDate.now().minusDays(1)
            }
            RecurrenceEngine.nextOccurrences(template, from, count = 6)
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ──────────────────────────────────────────────
    //  Message Helpers
    // ──────────────────────────────────────────────

    private fun showSuccess(msg: String) {
        _uiState.update { it.copy(successMessage = msg, errorMessage = null) }
        autoClearMessages()
    }

    private fun showError(msg: String) {
        _uiState.update { it.copy(errorMessage = msg, successMessage = null) }
        autoClearMessages()
    }

    private fun autoClearMessages() {
        viewModelScope.launch {
            delay(3000)
            _uiState.update { it.copy(successMessage = null, errorMessage = null) }
        }
    }
}

// ──────────────────────────────────────────────
//  State Classes
// ──────────────────────────────────────────────

data class RecurringUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null
)

data class RecurringFormState(
    val id: String = "",
    val type: String = "expense",
    val title: String = "",
    val amount: String = "",
    val category: String = "",
    val note: String = "",
    val startDate: String = LocalDate.now().toString(),
    val time: String = "08:00",
    val frequency: String = "MONTHLY",
    val interval: String = "1",
    val selectedWeekdays: List<Int> = emptyList(),
    val monthDay: String = LocalDate.now().dayOfMonth.toString(),
    val endType: String = "never",
    val endAfterCount: String = "12",
    val endOnDate: String? = null,
    val isEditMode: Boolean = false
)
