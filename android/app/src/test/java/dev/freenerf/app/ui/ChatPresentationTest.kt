package dev.freenerf.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatPresentationTest {
    @Test
    fun backgroundRunEventsStayWithTheirSessionAfterNavigation() {
        assertTrue(shouldHandleSessionEvent("session-a", "session-a"))
        assertTrue(shouldHandleSessionEvent(null, "session-a"))
        assertFalse(shouldHandleSessionEvent("session-a", null))
        assertFalse(shouldHandleSessionEvent("session-a", "session-b"))
    }

    @Test
    fun sessionReloadMergesLatestLiveTaskAndMessagesWithoutDuplicatePrompt() {
        val requestFromHistory = ChatItem.User("history-u-0", "Search the project", messageIndex = 0)
        val requestFromLiveRun = ChatItem.User("user-live", "Search the project", messageIndex = 0)
        val liveAnswer = ChatItem.Assistant("assistant-live", "Found the cause", streaming = true)
        val history = listOf(requestFromHistory)

        val merged = mergeSessionItems(history, listOf(requestFromLiveRun, liveAnswer))

        assertEquals(2, merged.size)
        assertEquals(requestFromLiveRun, merged[0])
        assertEquals(liveAnswer, merged[1])
    }

    @Test
    fun planUpdatesInPlaceImmediatelyAfterItsUserRequest() {
        val request = ChatItem.User("user-1", "Fix the issue")
        val answer = ChatItem.Assistant("assistant-1", "Working", streaming = true)
        val original = listOf(request, answer)
        val first = TaskProgressUi(
            id = "task-1",
            title = "Fix issue",
            status = "running",
            summary = "",
            progress = 0,
            doneSteps = 0,
            totalSteps = 1,
            steps = emptyList(),
        )
        val updated = first.copy(progress = 100, status = "completed")

        val withPlan = upsertPlanItem(original, first)
        val updatedPlan = upsertPlanItem(withPlan, updated)
        val activePlan = taskPlanItems(original, first, runActive = true)

        assertEquals(3, updatedPlan.size)
        assertSame(request, updatedPlan[0])
        assertEquals(ChatItem.Plan("plan-task-1", updated), updatedPlan[1])
        assertSame(answer, updatedPlan[2])
        assertEquals(1, activePlan.count { it is ChatItem.Plan })
        assertEquals(listOf(request, answer), withoutPlanItems(updatedPlan))
        val replacement = upsertPlanItem(
            updatedPlan,
            updated.copy(id = "task-2", title = "Second task", status = "running"),
        )
        assertEquals(1, replacement.count { it is ChatItem.Plan })
        assertEquals(listOf(request, answer), withoutPlanItems(replacement))
        assertEquals(
            listOf(request, answer),
            taskPlanItems(
                replacement,
                updated.copy(id = "task-2", status = "running"),
                runActive = false,
            ),
        )
    }

    @Test
    fun showsPlanOnlyWhenTaskWorkStartsAndRemovesItAtCompletion() {
        val request = ChatItem.User("user-1", "Inspect this project")
        val plan = TaskProgressUi(
            id = "task-1",
            title = "Inspect project",
            status = "running",
            summary = "",
            description = "Inspect the repository and explain the issue",
            progress = 0,
            doneSteps = 0,
            totalSteps = 0,
            steps = emptyList(),
            activity = listOf(
                TaskActivityUi("tool", "Tool read_file completed"),
                TaskActivityUi("error", "A command failed"),
            ),
        )

        val beforeWork = taskPlanItems(listOf(request), plan, runActive = true)
        val started = addTaskToolToPlan(
            beforeWork,
            plan,
            ToolCard(
                callId = "call-1",
                name = "ssh_exec",
                summary = "Run a command on the SSH host",
                args = """{"command":"pwd"}""",
                policy = "exec",
            ),
        )
        val updatedTask = started.first.copy(summary = "Reading files")
        val updated = taskPlanItems(started.second, updatedTask, runActive = true)
        val completed = taskPlanItems(updated, updatedTask.copy(status = "completed"), runActive = true)

        assertTrue(beforeWork.none { it is ChatItem.Plan })
        assertEquals(1, updated.count { it is ChatItem.Plan })
        assertEquals("Reading files", (updated.single { it is ChatItem.Plan } as ChatItem.Plan).progress.summary)
        assertEquals(
            "Inspect the repository and explain the issue",
            (updated.single { it is ChatItem.Plan } as ChatItem.Plan).progress.description,
        )
        assertEquals(
            listOf(
                TaskActivityUi("tool", "Tool read_file completed"),
                TaskActivityUi("error", "A command failed"),
            ),
            (updated.single { it is ChatItem.Plan } as ChatItem.Plan).progress.activity,
        )
        assertEquals(
            listOf("ssh_exec"),
            (updated.single { it is ChatItem.Plan } as ChatItem.Plan).progress.toolCalls.map { it.name },
        )
        assertEquals(listOf(request), completed)
    }

    @Test
    fun keepsToolLabelsAndOutputInsideTheTaskCard() {
        val request = ChatItem.User("user-1", "Inspect over SSH")
        val assistant = ChatItem.Assistant("assistant-1", "", streaming = true)
        val task = TaskProgressUi(
            id = "task-1",
            title = "Inspect over SSH",
            status = "running",
            summary = "",
            progress = 0,
            doneSteps = 0,
            totalSteps = 0,
            steps = emptyList(),
        )
        val plan = ChatItem.Plan("plan-task-1", task)
        val startedTool = ToolCard(
            callId = "call-1",
            name = "ssh_exec",
            summary = "Run a command on the SSH host",
            args = """{"command":"pwd"}""",
            policy = "exec",
        )

        val (updatedTask, updatedItems) =
            addTaskToolToPlan(listOf(request, plan, assistant), task, startedTool)

        assertEquals(listOf(startedTool), updatedTask.toolCalls)
        val updatedPlan = updatedItems.single { it is ChatItem.Plan } as ChatItem.Plan
        assertEquals(listOf(startedTool), updatedPlan.progress.toolCalls)
        assertTrue((updatedItems.last() as ChatItem.Assistant).tools.isEmpty())

        val completedTool = startedTool.copy(
            status = ToolStatus.Completed,
            output = "Exit code: 0\n/home/project",
        )
        val (completedTask, _) = addTaskToolToPlan(updatedItems, updatedTask, completedTool)
        assertEquals(1, completedTask.toolCalls.size)
        assertEquals("Exit code: 0\n/home/project", completedTask.toolCalls.single().output)

        val refreshedFromNative = retainTaskTools(
            completedTask,
            task.copy(title = "Updated plan"),
        )
        assertEquals("Updated plan", refreshedFromNative.title)
        assertEquals(listOf(completedTool), refreshedFromNative.toolCalls)
    }

    @Test
    fun preservesImmediatelyStartedToolWhenTaskMetadataArrivesLater() {
        val tool = ToolCard(
            callId = "call-1",
            name = "ssh_exec",
            summary = "Run a command on the SSH host",
            args = """{"command":"pwd"}""",
            policy = "exec",
        )
        val provisional = TaskProgressUi(
            id = "pending-tool",
            title = tool.summary,
            status = "running",
            summary = "",
            progress = 0,
            doneSteps = 0,
            totalSteps = 0,
            steps = emptyList(),
            toolCalls = listOf(tool),
        )
        val actual = retainTaskTools(
            provisional,
            provisional.copy(id = "task-1", title = "Inspect host", toolCalls = emptyList()),
        )

        assertEquals("task-1", actual.id)
        assertEquals(listOf(tool), actual.toolCalls)
    }

    @Test
    fun intermediateAssistantTurnsStayOutOfChatAndFinalReplyRemains() {
        val request = ChatItem.User("user-1", "Inspect and fix the issue")
        val firstPlaceholder = ChatItem.Assistant("assistant-1", "", streaming = true)
        val secondPlaceholder = ChatItem.Assistant("assistant-2", "", streaming = true)

        val afterFirst = completeAssistantTurn(
            listOf(request, firstPlaceholder),
            messageId = "assistant-1",
            content = "I will inspect the project.",
            suppress = true,
        )
        val afterSecond = completeAssistantTurn(
            afterFirst + secondPlaceholder,
            messageId = "assistant-2",
            content = "Now I will run a tool.",
            suppress = true,
        )
        val withFinalReply = completeAssistantTurn(
            afterSecond,
            messageId = "assistant-final",
            content = "The issue is fixed and verified.",
            suppress = false,
        )

        assertEquals(listOf(request), afterSecond)
        val finalAnswer = ChatItem.Assistant(
            "assistant-final",
            "The issue is fixed and verified.",
            streaming = false,
            animateIn = true,
        )
        assertEquals(
            listOf(request, finalAnswer),
            withFinalReply,
        )
    }

    @Test
    fun taskCompletionSummaryBecomesFinalChatReplyWhenFinishToolHasNoMessageEvent() {
        val request = ChatItem.User("user-1", "Fix the issue")
        val items = listOf(request)

        val completed = appendTaskSummary(
            items,
            taskId = "task-1",
            summary = "Fixed the issue and verified it.",
        )

        assertEquals(
            listOf(
                request,
                ChatItem.Assistant(
                    id = "task-summary-task-1",
                    text = "Fixed the issue and verified it.",
                    streaming = false,
                    animateIn = true,
                ),
            ),
            completed,
        )
    }

    @Test
    fun taskCompletionDoesNotDuplicateAnExistingFinalReplyOrAddBlankSummary() {
        val request = ChatItem.User("user-1", "Fix the issue")
        val answer = ChatItem.Assistant("assistant-1", "Already answered", streaming = false)
        val items = listOf(request, answer)
        val unanswered = listOf(request)

        assertSame(items, appendTaskSummary(items, "task-1", "Task summary"))
        assertSame(unanswered, appendTaskSummary(unanswered, "task-1", "  "))
    }

    @Test
    fun keepsPlanUntilItCanAnimateOut() {
        val plan = ChatItem.Plan(
            "plan-task-1",
            TaskProgressUi(
                id = "task-1",
                title = "Fix issue",
                status = "running",
                summary = "",
                progress = 50,
                doneSteps = 1,
                totalSteps = 2,
                steps = emptyList(),
            ),
        )
        val request = ChatItem.User("user-1", "Fix issue")
        val exiting = markPlanItemsExiting(listOf(request, plan), setOf(plan.id))

        assertEquals(2, exiting.size)
        assertTrue((exiting.last() as ChatItem.Plan).exiting)
    }

    @Test
    fun generatedPreviewsAreLimitedToExistingImagesInTheWorkspace() {
        val workspace = java.nio.file.Files.createTempDirectory("freenerf-preview-test").toFile()
        try {
            val images = File(workspace, ".freenerf/images").apply { mkdirs() }
            val valid = File(images, "result.png").apply { writeBytes(byteArrayOf(1)) }
            val outside = File(workspace, "outside.png").apply { writeBytes(byteArrayOf(1)) }
            val text = File(images, "notes.txt").apply { writeText("not an image") }
            val output = listOf(
                "Generated image saved to ${valid.absolutePath}",
                "Generated image saved to ${outside.absolutePath}",
                "Generated image saved to ${text.absolutePath}",
                "Generated image saved to ${File(images, "missing.png").absolutePath}",
            ).joinToString("\n")

            assertEquals(listOf(valid.canonicalPath), generatedImagePaths(output, workspace))
        } finally {
            workspace.deleteRecursively()
        }
    }

    @Test
    fun imagePathValidationRejectsSymlinksEscapingTheImageDirectory() {
        val workspace = java.nio.file.Files.createTempDirectory("freenerf-preview-link-test").toFile()
        try {
            val images = File(workspace, ".freenerf/images").apply { mkdirs() }
            val outside = File(workspace, "outside.png").apply { writeBytes(byteArrayOf(1)) }
            val link = File(images, "linked.png")
            try {
                java.nio.file.Files.createSymbolicLink(link.toPath(), outside.toPath())
            } catch (_: UnsupportedOperationException) {
                return
            } catch (_: java.io.IOException) {
                return
            }

            assertTrue(
                generatedImagePaths("Generated image saved to ${link.absolutePath}", workspace)
                    .isEmpty(),
            )
        } finally {
            workspace.deleteRecursively()
        }
    }

    @Test
    fun imageDirectorySymlinkCannotExposeFilesOutsideWorkspace() {
        val workspace = java.nio.file.Files.createTempDirectory("freenerf-preview-root-test").toFile()
        val outsideRoot = java.nio.file.Files.createTempDirectory("freenerf-preview-external-test").toFile()
        try {
            val dataDirectory = File(workspace, ".freenerf").apply { mkdirs() }
            val outsideImages = File(outsideRoot, "images").apply { mkdirs() }
            val outsideImage = File(outsideImages, "outside.png").apply { writeBytes(byteArrayOf(1)) }
            try {
                java.nio.file.Files.createSymbolicLink(
                    File(dataDirectory, "images").toPath(),
                    outsideImages.toPath(),
                )
            } catch (_: UnsupportedOperationException) {
                return
            } catch (_: java.io.IOException) {
                return
            }

            assertTrue(
                generatedImagePaths(
                    "Generated image saved to ${outsideImage.absolutePath}",
                    workspace,
                ).isEmpty(),
            )
        } finally {
            workspace.deleteRecursively()
            outsideRoot.deleteRecursively()
        }
    }
}
