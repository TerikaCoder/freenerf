package dev.freenerf.app.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.freenerf.app.AppContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class ToolStatus { Running, Completed, Failed }

@Immutable
data class ToolCard(
    val callId: String,
    val name: String,
    val summary: String,
    val args: String,
    val policy: String,
    val status: ToolStatus = ToolStatus.Running,
    val output: String = "",
    val imagePaths: List<String> = emptyList(),
    val elapsed: Double = 0.0,
)

@Immutable
sealed interface ChatItem {
    val id: String

    data class User(
        override val id: String,
        val text: String,
        val messageIndex: Int? = null,
    ) : ChatItem

    data class Plan(
        override val id: String,
        val progress: TaskProgressUi,
        val exiting: Boolean = false,
    ) : ChatItem

    data class Assistant(
        override val id: String,
        val text: String,
        val streaming: Boolean,
        val tools: List<ToolCard> = emptyList(),
        val notice: String? = null,
        val isError: Boolean = false,
        val animateIn: Boolean = false,
    ) : ChatItem

    data class Notice(override val id: String, val text: String, val isError: Boolean = false) : ChatItem
}

@Immutable
data class Usage(val input: Long = 0, val output: Long = 0, val total: Long = 0) {
    val isEmpty: Boolean get() = input == 0L && output == 0L && total == 0L
}

@Immutable
data class TaskStepUi(val title: String, val status: String, val detail: String)

@Immutable
data class TaskActivityUi(val level: String, val message: String)

@Immutable
data class TaskProgressUi(
    val id: String,
    val title: String,
    val status: String,
    val summary: String,
    val description: String = "",
    val progress: Int,
    val doneSteps: Int,
    val totalSteps: Int,
    val steps: List<TaskStepUi>,
    val activity: List<TaskActivityUi> = emptyList(),
    val toolCalls: List<ToolCard> = emptyList(),
)

@Immutable
data class ChatUiState(
    val sessionId: String? = null,
    val title: String = "",
    val items: List<ChatItem> = emptyList(),
    val busy: Boolean = false,
    val loading: Boolean = false,
    val status: String = "idle",
    val error: String? = null,
    val usage: Usage = Usage(),
    val task: TaskProgressUi? = null,
)

class ChatViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var sessionId: String? = null
    private var selectionGeneration = 0L
    private var pendingRunSessionId: String? = null
    private var runPreparationActive = false
    private val activeSessionSnapshots = mutableMapOf<String, ChatUiState>()
    private val backgroundRunErrors = mutableMapOf<String, String>()

    // Streaming tokens are buffered and flushed at most once per interval so a
    // fast provider cannot trigger a recomposition (and a Markdown reparse) per
    // token. All buffer access happens on the main dispatcher.
    private val tokenBuffer = StringBuilder()
    private var tokenMessageId: String = ""
    private var flushJob: Job? = null

    init {
        viewModelScope.launch {
            container.busy.collect { busy ->
                _state.update { state ->
                    if (busy) {
                        state.copy(busy = true)
                    } else {
                        state.copy(busy = false, task = null)
                    }
                }
                if (!busy) animatePlanRemoval()
            }
        }
        viewModelScope.launch {
            container.events.collect { event ->
                val active = container.activeSession.value
                val eventSession = event.optString("_session_id").takeIf { it.isNotBlank() }
                val owner = eventSession ?: active?.takeIf { it.isNotBlank() }
                if (shouldHandleSessionEvent(owner, sessionId)) handle(event)
            }
        }
    }

    fun startNew() {
        saveActiveSnapshot()
        selectionGeneration++
        sessionId = null
        clearBuffer()
        _state.value = ChatUiState(
            loading = false,
            busy = container.busy.value || isRunPreparing(),
        )
    }

    fun openSession(id: String) {
        saveActiveSnapshot()
        selectionGeneration++
        sessionId = id
        clearBuffer()
        val activeRun = isRunActiveForSession(id)
        _state.value = ChatUiState(
            sessionId = id,
            loading = true,
            busy = container.busy.value || isRunPreparing(),
            status = if (activeRun) "thinking" else "idle",
        )
        viewModelScope.launch {
            val export = container.exportSession(id)
            val title = export?.optJSONObject("session")?.optString("title") ?: ""
            val task = container.tasks(limit = 1, sessionId = id).firstOrNull()
                ?.let(::taskProgress)
            val items = mutableListOf<ChatItem>()
            val messages = export?.optJSONArray("messages")
            if (messages != null) {
                for (index in 0 until messages.length()) {
                    val message = messages.optJSONObject(index) ?: continue
                    val role = message.optString("role")
                    val content = message.optString("content")
                    if (content.isBlank()) continue
                    when (role) {
                        "user" -> items += ChatItem.User("history-u-$index", content, index)
                        "assistant" -> items += ChatItem.Assistant(
                            id = "history-a-$index",
                            text = content,
                            streaming = false,
                        )
                    }
                }
            }
            if (task != null && task.totalSteps > 0 && task.status in ACTIVE_TASK_STATUSES) {
                val insertion = items.indexOfLast { it is ChatItem.User }
                items.add(
                    (insertion + 1).coerceIn(0, items.size),
                    ChatItem.Plan("plan-${task.id}", task),
                )
            }
            if (items.isEmpty()) {
                items += ChatItem.Notice(
                    "notice-empty",
                    "This session has no messages yet. Ask something to get started.",
                )
            }
            if (sessionId == id) {
                val latestState = _state.value
                val runStillActive = isRunActiveForSession(id)
                val snapshot = activeSessionSnapshots[id].takeIf { runStillActive }
                if (snapshot != null) {
                    val liveTask = latestState.task
                    val latestTask = when {
                        liveTask != null -> liveTask
                        task != null -> retainTaskTools(snapshot.task, task)
                        else -> snapshot.task
                    }
                    val restoredItems = if (latestTask != null) {
                        taskPlanItems(
                            mergeSessionItems(snapshot.items, latestState.items),
                            latestTask,
                            runActive = true,
                        )
                    } else {
                        mergeSessionItems(snapshot.items, latestState.items)
                    }
                    _state.value = snapshot.copy(
                        sessionId = id,
                        title = title.ifBlank { snapshot.title },
                        items = restoredItems,
                        task = latestTask,
                        loading = false,
                        busy = container.busy.value || isRunPreparing(),
                        status = "thinking",
                    )
                } else {
                    activeSessionSnapshots.remove(id)
                    val restoredItems = mergeSessionItems(items, latestState.items).toMutableList()
                    backgroundRunErrors.remove(id)?.let { error ->
                        restoredItems += ChatItem.Notice(
                            "notice-background-error-${UUID.randomUUID()}",
                            "The background task ended with an error: $error",
                            isError = true,
                        )
                    }
                    _state.value = ChatUiState(
                        sessionId = id,
                        title = title,
                        items = restoredItems,
                        task = (latestState.task ?: task)?.takeIf {
                            it.status in ACTIVE_TASK_STATUSES
                        },
                        loading = false,
                        busy = container.busy.value || isRunPreparing(),
                        status = if (container.busy.value) "thinking" else "idle",
                    )
                }
            }
        }
    }

    fun send(text: String) {
        val prompt = text.trim()
        if (prompt.isEmpty() || _state.value.busy || container.busy.value || isRunPreparing()) return
        val selectedSessionId = sessionId
        val generation = selectionGeneration
        clearBuffer()
        val requestItem = ChatItem.User("user-${UUID.randomUUID()}", prompt)
        _state.update {
            it.copy(
                error = null,
                status = "thinking",
                task = null,
                busy = true,
                items = withoutPlanItems(it.items) + requestItem,
            )
        }
        val requestState = _state.value
        pendingRunSessionId = selectedSessionId
        runPreparationActive = true
        viewModelScope.launch {
            val runSessionId = selectedSessionId ?: try {
                container.createSession("New session")
                    .optString("id")
                    .takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Could not create a conversation for this request.")
            } catch (failure: Exception) {
                runPreparationActive = false
                if (pendingRunSessionId == selectedSessionId) pendingRunSessionId = null
                if (selectionGeneration == generation) {
                    _state.update {
                        it.copy(
                            busy = false,
                            status = "failed",
                            error = failure.message ?: "Could not create a conversation.",
                        )
                    }
                }
                return@launch
            }
            pendingRunSessionId = runSessionId
            val messageIndex = container.sessionMessages(runSessionId).size
            val runRequest = requestItem.copy(messageIndex = messageIndex)
            activeSessionSnapshots[runSessionId] = requestState.copy(
                sessionId = runSessionId,
                items = requestState.items.map { if (it.id == requestItem.id) runRequest else it },
            )
            if (selectionGeneration == generation) {
                sessionId = runSessionId
                _state.update { state ->
                    state.copy(
                        sessionId = runSessionId,
                        title = state.title.ifBlank { "New session" },
                        items = state.items.map { if (it.id == requestItem.id) runRequest else it },
                    )
                }
            }
            runPreparationActive = false
            executePrompt(prompt, runSessionId)
        }
    }

    fun editMessage(message: ChatItem.User, text: String) = retryFromMessage(message, text)

    fun redoMessage(message: ChatItem.User) = retryFromMessage(message, message.text)

    fun deleteMessage(message: ChatItem.User) = retryFromMessage(message, null)

    private fun retryFromMessage(message: ChatItem.User, prompt: String?) {
        val id = sessionId ?: return
        val index = message.messageIndex ?: return
        if (_state.value.busy || isRunPreparing() || prompt?.isBlank() == true) return
        val generation = selectionGeneration
        val originalState = _state.value
        val originalItems = originalState.items
        val position = originalItems.indexOfFirst { it.id == message.id }
        if (position < 0) return
        clearBuffer()
        if (prompt != null) {
            pendingRunSessionId = id
            runPreparationActive = true
            _state.update {
                it.copy(error = null, status = "thinking", task = null, busy = true)
            }
        }
        viewModelScope.launch {
            if (!container.truncateSessionMessages(id, index)) {
                if (pendingRunSessionId == id) pendingRunSessionId = null
                runPreparationActive = false
                if (selectionGeneration == generation) {
                    _state.update {
                        it.copy(
                            busy = false,
                            error = "Could not update this message. Reload the session and try again.",
                        )
                    }
                }
                return@launch
            }
            val prefix = withoutPlanItems(originalItems.take(position))
            if (prompt == null) {
                if (selectionGeneration == generation) {
                    _state.update { it.copy(items = prefix, task = null, usage = Usage()) }
                }
                return@launch
            }
            val replacement = ChatItem.User(
                id = "user-${UUID.randomUUID()}",
                text = prompt.trim(),
                messageIndex = index,
            )
            val runState = originalState.copy(
                sessionId = id,
                items = prefix + replacement,
                error = null,
                status = "thinking",
                task = null,
                busy = true,
            )
            activeSessionSnapshots[id] = runState
            if (selectionGeneration == generation) _state.value = runState
            runPreparationActive = false
            executePrompt(prompt.trim(), id)
        }
    }

    private suspend fun executePrompt(prompt: String, runSessionId: String) {
        val result = container.runAgent(runSessionId, prompt)
        activeSessionSnapshots.remove(runSessionId)
        if (pendingRunSessionId == runSessionId) pendingRunSessionId = null
        runPreparationActive = false
        if (sessionId != runSessionId) {
            if (!result.ok) {
                backgroundRunErrors[runSessionId] = result.error ?: "Agent run failed."
            }
            return
        }
        if (!result.ok) {
            finishStreaming()
            _state.update {
                it.copy(
                    busy = false,
                    error = result.error,
                    status = "failed",
                    task = null,
                )
            }
            animatePlanRemoval()
        } else {
            val status = result.outcome?.optString("status").orEmpty()
            finishStreaming()
            _state.update {
                it.copy(
                    busy = false,
                    status = status.ifBlank { "completed" },
                    task = null,
                )
            }
            animatePlanRemoval()
            if (status == "awaiting_approval") {
                appendNotice(
                    "A tool needed approval that was not granted. Change the permission mode " +
                        "in Settings or retry.",
                )
            }
        }
    }

    private fun saveActiveSnapshot() {
        val currentSessionId = sessionId ?: return
        if (_state.value.busy && isRunActiveForSession(currentSessionId)) {
            activeSessionSnapshots[currentSessionId] = _state.value
        }
    }

    private fun isRunActiveForSession(id: String): Boolean =
        pendingRunSessionId == id ||
            (container.busy.value && container.activeSession.value == id)

    private fun isRunPreparing(): Boolean = runPreparationActive || pendingRunSessionId != null

    fun stop() {
        viewModelScope.launch { container.cancelAgent() }
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    fun refreshSessionMeta() {
        val id = sessionId ?: return
        viewModelScope.launch {
            val export = container.exportSession(id)
            val title = export?.optJSONObject("session")?.optString("title") ?: return@launch
            _state.update { it.copy(title = title) }
        }
    }

    fun rename(title: String) {
        val id = sessionId ?: return
        viewModelScope.launch {
            if (container.renameSession(id, title)) _state.update { it.copy(title = title) }
        }
    }

    fun clearConversation() {
        val id = sessionId ?: return
        viewModelScope.launch {
            container.clearSession(id)
            clearBuffer()
            _state.update { it.copy(items = emptyList(), usage = Usage()) }
        }
    }

    // ------------------------------------------------------------------
    // Streaming helpers
    // ------------------------------------------------------------------
    private fun clearBuffer() {
        flushJob?.cancel()
        flushJob = null
        tokenBuffer.clear()
        tokenMessageId = ""
    }

    private fun queueToken(messageId: String, token: String) {
        if (token.isEmpty()) return
        if (tokenMessageId != messageId) {
            flushTokens()
            tokenMessageId = messageId
        }
        tokenBuffer.append(token)
        if (flushJob?.isActive == true) return
        flushJob = viewModelScope.launch {
            delay(TOKEN_FLUSH_MS)
            flushTokens()
        }
    }

    private fun flushTokens() {
        if (tokenBuffer.isEmpty()) return
        val chunk = tokenBuffer.toString()
        tokenBuffer.clear()
        val messageId = tokenMessageId
        if (messageId.isEmpty()) return
        _state.update { state ->
            var found = false
            val items = state.items.map { item ->
                if (item is ChatItem.Assistant && item.id == messageId) {
                    found = true
                    item.copy(text = item.text + chunk, streaming = true)
                } else {
                    item
                }
            }
            if (found) {
                state.copy(items = items, status = "responding")
            } else {
                state.copy(
                    items = items + ChatItem.Assistant(messageId, chunk, streaming = true),
                    status = "responding",
                )
            }
        }
    }

    /** Clears every streaming indicator once the answer is final. */
    private fun finishStreaming() {
        flushJob?.cancel()
        flushJob = null
        flushTokens()
        tokenMessageId = ""
        _state.update { state ->
            state.copy(
                items = state.items.map { item ->
                    if (item is ChatItem.Assistant && item.streaming) {
                        item.copy(streaming = false)
                    } else {
                        item
                    }
                },
                status = "",
            )
        }
    }

    private fun handle(event: JSONObject) {
        when (event.optString("type")) {
            "assistant_message_started" -> {
                val messageId = event.optString("message_id")
                if (_state.value.busy) {
                    clearBuffer()
                    return
                }
                _state.update { state ->
                    if (state.items.any { it is ChatItem.Assistant && it.id == messageId }) {
                        state
                    } else {
                        state.copy(
                            items = state.items + ChatItem.Assistant(messageId, "", streaming = true),
                            status = "responding",
                        )
                    }
                }
            }

            "assistant_message_reset" -> {
                val messageId = event.optString("message_id")
                if (tokenMessageId == messageId) clearBuffer()
                _state.update { state ->
                    state.copy(
                        items = state.items.map { item ->
                            if (item is ChatItem.Assistant && item.id == messageId) {
                                item.copy(text = "", streaming = true)
                            } else {
                                item
                            }
                        },
                    )
                }
            }

            "assistant_token" -> {
                if (_state.value.busy) {
                    clearBuffer()
                    return
                }
                queueToken(event.optString("message_id"), event.optString("text"))
            }

            "assistant_message_completed" -> {
                val messageId = event.optString("message_id")
                val content = event.optString("content")
                // The final text replaces whatever was streamed, so nothing is
                // duplicated and no partial tail is left behind.
                flushJob?.cancel()
                flushJob = null
                flushTokens()
                if (tokenMessageId == messageId) tokenMessageId = ""
                val suppress = _state.value.busy && event.optBoolean("is_intermediate")
                _state.update { state ->
                    val items = completeAssistantTurn(
                        state.items,
                        messageId,
                        content,
                        suppress,
                    )
                    if (items === state.items) state else state.copy(items = items)
                }
            }

            "tool_started" -> {
                val card = ToolCard(
                    callId = event.optString("call_id"),
                    name = event.optString("name"),
                    summary = event.optString("summary"),
                    args = event.opt("args")?.toString().orEmpty(),
                    policy = event.optString("policy"),
                )
                _state.update { state ->
                    val task = state.task ?: TaskProgressUi(
                        id = "pending-tool",
                        title = card.summary.ifBlank {
                            card.name.replace('_', ' ').replaceFirstChar { it.uppercase() }
                        },
                        status = "running",
                        summary = "",
                        progress = 0,
                        doneSteps = 0,
                        totalSteps = 0,
                        steps = emptyList(),
                    )
                    val (updatedTask, updatedItems) = addTaskToolToPlan(state.items, task, card)
                    state.copy(task = updatedTask, items = updatedItems)
                }
            }

            "tool_completed" -> updateTool(event, failed = false)
            "tool_failed" -> updateTool(event, failed = true)

            "tool_progress" -> {
                val callId = event.optString("call_id")
                val message = event.optString("message")
                _state.update { state ->
                    val task = state.task
                    val taskTool = task?.toolCalls?.any { it.callId == callId } == true
                    if (task != null && taskTool) {
                        val updatedTask = task.copy(
                            toolCalls = task.toolCalls.map { card ->
                                if (card.callId == callId && card.output != message) {
                                    card.copy(output = message)
                                } else {
                                    card
                                }
                            },
                        )
                        state.copy(task = updatedTask, items = updatePlanProgress(state.items, updatedTask))
                    } else {
                        state
                    }
                }
            }

            "usage_updated" -> _state.update {
                it.copy(
                    usage = Usage(
                        input = event.optLong("input_tokens"),
                        output = event.optLong("output_tokens"),
                        total = event.optLong("total_tokens"),
                    ),
                )
            }

            "session_title_changed" -> {
                val title = event.optString("title").trim()
                if (title.isNotBlank()) _state.update { it.copy(title = title) }
            }

            "task_started", "task_updated" -> {
                event.optJSONObject("task")?.let { task ->
                    _state.update {
                        val progress = retainTaskTools(it.task, taskProgress(task))
                        val runActive = it.busy
                        it.copy(
                            task = progress.takeIf {
                                runActive && progress.status in ACTIVE_TASK_STATUSES
                            },
                            items = taskPlanItems(it.items, progress, runActive),
                        )
                    }
                }
            }

            "task_completed", "task_failed" -> {
                val summary = event.optString("summary")
                val taskId = event.optString("task_id")
                _state.update { state ->
                    state.copy(
                        task = null,
                        items = if (event.optString("type") == "task_completed") {
                            appendTaskSummary(state.items, taskId, summary)
                        } else {
                            state.items
                        },
                    )
                }
                animatePlanRemoval()
            }

            "agent_status_changed" -> {
                val busy = event.optBoolean("busy", _state.value.busy)
                if (!busy) {
                    finishStreaming()
                    _state.update {
                        it.copy(
                            status = "",
                            task = null,
                        )
                    }
                    animatePlanRemoval()
                } else {
                    _state.update { it.copy(status = event.optString("status")) }
                }
            }

            "error" -> {
                val message = event.optString("message", "Unknown error")
                _state.update { it.copy(error = message, status = "") }
                appendNotice(message, isError = true)
            }
        }
    }

    private fun updateTool(event: JSONObject, failed: Boolean) {
        val callId = event.optString("call_id")
        _state.update { state ->
            val update: (ToolCard) -> ToolCard = { card ->
                if (card.callId == callId) {
                    card.copy(
                        status = if (failed) ToolStatus.Failed else ToolStatus.Completed,
                        output = if (failed) event.optString("error") else event.optString("output"),
                        imagePaths = if (!failed &&
                            card.name in setOf("generate_image", "image_create")
                        ) {
                            generatedImagePaths(event.optString("output"), container.mirror.root)
                        } else {
                            emptyList()
                        },
                        elapsed = event.optDouble("elapsed", 0.0),
                    )
                } else {
                    card
                }
            }
            val task = state.task
            if (task?.toolCalls?.any { it.callId == callId } == true) {
                val updatedTask = task.copy(toolCalls = task.toolCalls.map(update))
                state.copy(task = updatedTask, items = updatePlanProgress(state.items, updatedTask))
            } else {
                state
            }
        }
    }

    private fun appendNotice(text: String, isError: Boolean = false) {
        _state.update {
            it.copy(items = it.items + ChatItem.Notice("notice-${UUID.randomUUID()}", text, isError))
        }
    }

    private fun animatePlanRemoval() {
        val planIds = _state.value.items
            .filterIsInstance<ChatItem.Plan>()
            .filterNot { it.exiting }
            .mapTo(mutableSetOf()) { it.id }
        if (planIds.isEmpty()) return

        _state.update { state ->
            state.copy(items = markPlanItemsExiting(state.items, planIds))
        }
        viewModelScope.launch {
            delay(PLAN_EXIT_MS)
            _state.update { state ->
                state.copy(items = state.items.filterNot { it.id in planIds })
            }
        }
    }

    private fun taskProgress(task: JSONObject): TaskProgressUi {
        val stepsJson = task.optJSONArray("steps")
        val steps = buildList {
            if (stepsJson != null) {
                for (index in 0 until stepsJson.length()) {
                    val step = stepsJson.optJSONObject(index) ?: continue
                    add(
                        TaskStepUi(
                            title = step.optString("title", "Step ${index + 1}"),
                            status = step.optString("status", "pending"),
                            detail = step.optString("result").ifBlank { step.optString("error") },
                        ),
                    )
                }
            }
        }
        val activityJson = task.optJSONArray("logs")
        val activity = buildList {
            if (activityJson != null) {
                for (index in 0 until activityJson.length()) {
                    val log = activityJson.optJSONObject(index) ?: continue
                    val message = log.optString("message").trim()
                    if (message.isNotEmpty() && !message.startsWith("Tool ")) {
                        add(TaskActivityUi(log.optString("level", "info"), message))
                    }
                }
            }
        }
        return TaskProgressUi(
            id = task.optString(
                "task_id",
                task.optString("id", "active"),
            ).ifBlank { "active" },
            title = task.optString("title", "Current task"),
            status = task.optString("status", "running"),
            summary = task.optString("summary"),
            description = task.optString("description"),
            progress = task.optInt("progress").coerceIn(0, 100),
            doneSteps = task.optInt("done_steps"),
            totalSteps = task.optInt("step_count", steps.size),
            steps = steps,
            activity = activity,
        )
    }

    private companion object {
        const val TOKEN_FLUSH_MS = 70L
        const val PLAN_EXIT_MS = 280L
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ChatViewModel(container) as T
    }
}

private val ACTIVE_TASK_STATUSES = setOf("running", "awaiting_approval")

internal fun shouldHandleSessionEvent(eventSessionId: String?, selectedSessionId: String?): Boolean =
    eventSessionId.isNullOrBlank() || eventSessionId == selectedSessionId

internal fun mergeSessionItems(history: List<ChatItem>, live: List<ChatItem>): List<ChatItem> {
    val merged = history.toMutableList()
    live.forEach { incoming ->
        val index = when (incoming) {
            is ChatItem.User -> merged.indexOfFirst { existing ->
                existing is ChatItem.User &&
                    (incoming.messageIndex != null && existing.messageIndex == incoming.messageIndex ||
                        incoming.messageIndex == null && existing.text == incoming.text)
            }
            is ChatItem.Assistant -> merged.indexOfLast { existing ->
                existing is ChatItem.Assistant &&
                    (existing.id == incoming.id ||
                        existing.text == incoming.text && merged.lastOrNull() === existing)
            }
            is ChatItem.Plan -> merged.indexOfFirst { existing ->
                existing is ChatItem.Plan && existing.progress.id == incoming.progress.id
            }
            is ChatItem.Notice -> merged.indexOfFirst { it.id == incoming.id }
        }
        if (index >= 0) {
            merged[index] = incoming
        } else {
            merged += incoming
        }
    }
    return merged
}

internal fun upsertPlanItem(items: List<ChatItem>, progress: TaskProgressUi): List<ChatItem> {
    val plan = ChatItem.Plan("plan-${progress.id}", progress)
    val withoutPlans = withoutPlanItems(items).toMutableList()
    val insertion = withoutPlans.indexOfLast { it is ChatItem.User } + 1
    return withoutPlans.also { it.add(insertion.coerceIn(0, it.size), plan) }
}

internal fun withoutPlanItems(items: List<ChatItem>): List<ChatItem> =
    items.filterNot { it is ChatItem.Plan }

internal fun markPlanItemsExiting(items: List<ChatItem>, ids: Set<String>): List<ChatItem> =
    items.map { item ->
        if (item is ChatItem.Plan && item.id in ids) item.copy(exiting = true) else item
    }

internal fun completeAssistantTurn(
    items: List<ChatItem>,
    messageId: String,
    content: String,
    suppress: Boolean,
): List<ChatItem> {
    if (suppress) {
        return items.filterNot { it is ChatItem.Assistant && it.id == messageId }
    }

    var found = false
    val updated = items.map { item ->
        if (item is ChatItem.Assistant && item.id == messageId) {
            found = true
            item.copy(text = content, streaming = false, animateIn = item.text.isBlank())
        } else {
            item
        }
    }
    val cleaned = if (content.isBlank()) {
        updated.filterNot {
            it is ChatItem.Assistant && it.id == messageId && it.tools.isEmpty()
        }
    } else {
        updated
    }
    return when {
        content.isNotBlank() && found -> cleaned
        content.isNotBlank() -> cleaned + ChatItem.Assistant(
            messageId,
            content,
            streaming = false,
            animateIn = true,
        )
        else -> cleaned
    }
}

internal fun appendTaskSummary(
    items: List<ChatItem>,
    taskId: String,
    summary: String,
): List<ChatItem> {
    val text = summary.trim()
    if (text.isEmpty()) return items

    val lastUserIndex = items.indexOfLast { it is ChatItem.User }
    val alreadyAnswered = items
        .drop(lastUserIndex + 1)
        .any { it is ChatItem.Assistant && it.text.isNotBlank() }
    if (alreadyAnswered) return items

    val id = taskId.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
    return items + ChatItem.Assistant(
        id = "task-summary-$id",
        text = text,
        streaming = false,
        animateIn = true,
    )
}

internal fun taskPlanItems(
    items: List<ChatItem>,
    progress: TaskProgressUi,
    runActive: Boolean,
): List<ChatItem> =
    if (
        runActive &&
        progress.status in ACTIVE_TASK_STATUSES &&
        (progress.totalSteps > 0 || progress.steps.isNotEmpty() || progress.toolCalls.isNotEmpty())
    ) {
        upsertPlanItem(items, progress)
    } else {
        withoutPlanItems(items)
    }

internal fun upsertTaskTool(tools: List<ToolCard>, tool: ToolCard): List<ToolCard> {
    val index = tools.indexOfFirst { it.callId == tool.callId }
    return if (index < 0) {
        tools + tool
    } else {
        tools.toMutableList().also { it[index] = tool }
    }
}

internal fun retainTaskTools(
    previous: TaskProgressUi?,
    updated: TaskProgressUi,
): TaskProgressUi {
    if (
        previous == null ||
        previous.toolCalls.isEmpty() ||
        (previous.id != updated.id && previous.id != "pending-tool")
    ) return updated
    return updated.copy(
        toolCalls = previous.toolCalls.fold(updated.toolCalls, ::upsertTaskTool),
    )
}

internal fun addTaskToolToPlan(
    items: List<ChatItem>,
    task: TaskProgressUi,
    tool: ToolCard,
): Pair<TaskProgressUi, List<ChatItem>> {
    val updatedTask = task.copy(toolCalls = upsertTaskTool(task.toolCalls, tool))
    return updatedTask to taskPlanItems(items, updatedTask, runActive = true)
}

internal fun updatePlanProgress(
    items: List<ChatItem>,
    progress: TaskProgressUi,
): List<ChatItem> = items.map { item ->
    if (item is ChatItem.Plan && item.progress.id == progress.id) {
        item.copy(progress = progress)
    } else {
        item
    }
}

internal fun generatedImagePaths(output: String, workspaceRoot: File): List<String> {
    val canonicalRoot = workspaceRoot.canonicalFile
    val imageDirectory = File(canonicalRoot, ".freenerf/images").canonicalFile
    if (!imageDirectory.toPath().startsWith(canonicalRoot.toPath())) return emptyList()
    return output.lineSequence()
        .mapNotNull { line ->
            val prefix = "Generated image saved to "
            if (!line.startsWith(prefix)) return@mapNotNull null
            val rawPath = File(line.removePrefix(prefix))
            val candidate = runCatching {
                (if (rawPath.isAbsolute) rawPath else File(canonicalRoot, rawPath.path)).canonicalFile
            }.getOrNull() ?: return@mapNotNull null
            val insideImages = candidate.toPath().startsWith(imageDirectory.toPath())
            if (!insideImages || !candidate.isFile ||
                candidate.extension.lowercase() !in setOf("png", "jpg", "jpeg", "webp", "gif")
            ) {
                null
            } else {
                candidate.absolutePath
            }
        }
        .distinct()
        .toList()
}
