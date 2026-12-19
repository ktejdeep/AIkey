package com.aikey.keyboard.ime

import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.text.TextUtils
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import com.aikey.keyboard.ai.AiCommandRequest
import com.aikey.keyboard.ai.AiCommandResponse
import com.aikey.keyboard.ai.AiRequestExecutor
import com.aikey.keyboard.ai.RemoteAiRequestExecutor
import com.aikey.keyboard.auth.AikeyAuthManager
import com.aikey.keyboard.calc.CalcResult
import com.aikey.keyboard.calc.LocalCalculator
import com.aikey.keyboard.command.CommandParseResult
import com.aikey.keyboard.command.CommandParser
import com.aikey.keyboard.command.CommandSuggestion
import com.aikey.keyboard.command.CommandType
import com.aikey.keyboard.data.AikeyPreferences
import com.aikey.keyboard.data.AikeySettings
import com.aikey.keyboard.network.AikeyApiClient
import com.aikey.keyboard.rewrite.RewritePreset
import com.aikey.keyboard.rewrite.SelectionContextCapture
import com.aikey.keyboard.rewrite.SelectionSnapshot
import com.aikey.keyboard.settings.MainActivity
import com.aikey.keyboard.ui.keyboard.AikeyKeyboardView
import com.aikey.keyboard.ui.keyboard.CommandToolbarState
import com.aikey.keyboard.ui.keyboard.ShiftState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AikeyInputMethodService : InputMethodService(), AikeyKeyboardView.Listener {

    private data class UndoRecord(
        val insertedText: String,
        val originalCommand: String
    )

    private data class PendingPreview(
        val text: String,
        val subtitle: String?,
        val rewriteSnapshot: SelectionSnapshot? = null
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var preferences: AikeyPreferences
    private lateinit var aiExecutor: AiRequestExecutor

    private var keyboardView: AikeyKeyboardView? = null
    private var currentSettings: AikeySettings = AikeySettings()
    private var currentEditorConfig: EditorConfiguration = EditorInfoHelper.inspect(null)

    private var editorSessionId: Long = 0L
    private var currentSelStart: Int = -1
    private var currentSelEnd: Int = -1

    private var lastUndo: UndoRecord? = null
    private var activeNotice: String? = null
    private var activePreview: PendingPreview? = null
    private var activeLoadingLabel: String? = null
    private var activeAiJob: Job? = null

    private var customRewriteSnapshot: SelectionSnapshot? = null
    private var customRewriteBuffer: String = ""

    override fun onCreate() {
        super.onCreate()
        preferences = AikeyPreferences(applicationContext)
        aiExecutor = RemoteAiRequestExecutor(
            authTokenProvider = AikeyAuthManager(applicationContext),
            apiClient = AikeyApiClient(),
            backendUrlProvider = { currentSettings.backendUrl }
        )
        serviceScope.launch {
            preferences.settingsFlow.collectLatest { settings ->
                currentSettings = settings
                keyboardView?.updateState(
                    themeMode = settings.themeMode,
                    keyboardHeight = settings.keyboardHeight,
                    hapticEnabled = settings.hapticFeedback
                )
            }
        }
    }

    override fun onCreateInputView(): View {
        return AikeyKeyboardView(this, this).also { view ->
            keyboardView = view
            view.updateState(
                mode = currentEditorConfig.initialMode,
                shiftState = resolveInitialShiftState(),
                enterLabel = currentEditorConfig.enterLabel,
                themeMode = currentSettings.themeMode,
                keyboardHeight = currentSettings.keyboardHeight,
                hapticEnabled = currentSettings.hapticFeedback,
                toolbarState = computeToolbarState()
            )
        }
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        currentEditorConfig = EditorInfoHelper.inspect(attribute)
        if (!restarting) {
            editorSessionId++
            currentSelStart = attribute?.initialSelStart ?: -1
            currentSelEnd = attribute?.initialSelEnd ?: -1
            cancelActiveAiJob()
            lastUndo = null
            activeNotice = null
            activePreview = null
            clearCustomRewrite()
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        currentEditorConfig = EditorInfoHelper.inspect(info)
        keyboardView?.updateState(
            mode = currentEditorConfig.initialMode,
            shiftState = resolveInitialShiftState(),
            enterLabel = currentEditorConfig.enterLabel,
            themeMode = currentSettings.themeMode,
            keyboardHeight = currentSettings.keyboardHeight,
            hapticEnabled = currentSettings.hapticFeedback,
            toolbarState = computeToolbarState()
        )
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(
            oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd
        )
        currentSelStart = newSelStart
        currentSelEnd = newSelEnd

        val capsShift = if (currentEditorConfig.autoCapSentences && newSelStart == newSelEnd) {
            val capsMode = currentInputConnection?.getCursorCapsMode(
                currentInputEditorInfo?.inputType ?: 0
            ) ?: 0
            if (capsMode != 0) ShiftState.ON else null
        } else null

        keyboardView?.updateState(
            shiftState = capsShift ?: ShiftState.OFF,
            toolbarState = computeToolbarState()
        )
    }

    override fun onWindowHidden() {
        keyboardView?.cancelAllPendingTouches()
        cancelActiveAiJob()
        super.onWindowHidden()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        keyboardView?.updateState(forceRebuild = true)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        keyboardView?.cancelAllPendingTouches()
        cancelActiveAiJob()
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        keyboardView?.cancelAllPendingTouches()
        cancelActiveAiJob()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onCharacterKey(text: String) {
        if (customRewriteSnapshot != null) {
            if (customRewriteBuffer.length < 300) {
                customRewriteBuffer += text
                keyboardView?.updateState(toolbarState = computeToolbarState())
            }
            return
        }

        val ic = currentInputConnection ?: return
        activeNotice = null

        if (text == " " && !currentEditorConfig.isSensitiveField) {
            val before = ic.getTextBeforeCursor(CommandParser.MAX_LOOKBACK_CHARS, 0)
            val parsed = CommandParser.parse(before)
            if (parsed is CommandParseResult.ActiveCommand && parsed.type == CommandType.CALC) {
                val result = LocalCalculator.evaluate(parsed.argument)
                if (result is CalcResult.Success) {
                    val replacement = "${result.formatted} "
                    ic.beginBatchEdit()
                    ic.deleteSurroundingText(parsed.replaceLength, 0)
                    ic.commitText(replacement, 1)
                    ic.endBatchEdit()

                    lastUndo = UndoRecord(
                        insertedText = replacement,
                        originalCommand = parsed.rawText
                    )
                    keyboardView?.updateState(toolbarState = computeToolbarState())
                    return
                }
            }
        }

        lastUndo = null
        ic.commitText(text, 1)
        keyboardView?.updateState(toolbarState = computeToolbarState())
    }

    override fun onBackspace() {
        if (customRewriteSnapshot != null) {
            if (customRewriteBuffer.isNotEmpty()) {
                customRewriteBuffer = customRewriteBuffer.dropLast(1)
                keyboardView?.updateState(toolbarState = computeToolbarState())
            }
            return
        }

        val ic = currentInputConnection ?: return
        activeNotice = null
        lastUndo = null

        val selected = ic.getSelectedText(0)
        if (!TextUtils.isEmpty(selected)) {
            ic.commitText("", 1)
        } else {
            val deleted = ic.deleteSurroundingText(1, 0)
            if (!deleted) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }
        }
        keyboardView?.updateState(toolbarState = computeToolbarState())
    }

    override fun onEnter() {
        if (customRewriteSnapshot != null) {
            onRunCustomRewriteClicked()
            return
        }

        val ic = currentInputConnection ?: return
        if (currentEditorConfig.shouldPerformImeAction &&
            ic.performEditorAction(currentEditorConfig.imeAction)
        ) {
            return
        }
        if (currentEditorConfig.isMultiLine) {
            ic.commitText("\n", 1)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    override fun onSwitchIme() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }

    override fun onOpenSettings() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    override fun onCommandSuggestionClicked(suggestion: CommandSuggestion) {
        if (currentEditorConfig.isSensitiveField) return
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(CommandParser.MAX_LOOKBACK_CHARS, 0)
        val parsed = CommandParser.parse(before)
        if (parsed is CommandParseResult.Autocomplete) {
            ic.beginBatchEdit()
            ic.deleteSurroundingText(parsed.replaceLength, 0)
            ic.commitText("${suggestion.trigger} ", 1)
            ic.endBatchEdit()
            keyboardView?.updateState(toolbarState = computeToolbarState())
        }
    }

    override fun onRewritePresetClicked(preset: RewritePreset) {
        if (currentEditorConfig.isSensitiveField) return
        val ic = currentInputConnection ?: return
        val snapshot = SelectionContextCapture.capture(
            ic = ic,
            editorSessionId = editorSessionId,
            selStart = currentSelStart,
            selEnd = currentSelEnd
        )
        if (snapshot == null) {
            activeNotice = "Select text to rewrite"
            keyboardView?.updateState(toolbarState = computeToolbarState())
            return
        }

        if (preset.isCustom) {
            customRewriteSnapshot = snapshot
            customRewriteBuffer = ""
            keyboardView?.updateState(toolbarState = computeToolbarState())
        } else {
            launchRewriteRequest(snapshot, preset.instruction)
        }
    }

    override fun onRunCustomRewriteClicked() {
        val snapshot = customRewriteSnapshot ?: return
        val instruction = customRewriteBuffer.trim()
        if (instruction.isEmpty()) return
        clearCustomRewrite()
        launchRewriteRequest(snapshot, instruction)
    }

    override fun onRunCommandClicked() {
        if (currentEditorConfig.isSensitiveField) return
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(CommandParser.MAX_LOOKBACK_CHARS, 0)
        val parsed = CommandParser.parse(before) as? CommandParseResult.ActiveCommand ?: return

        when (parsed.type) {
            CommandType.CALC -> {
                when (val result = LocalCalculator.evaluate(parsed.argument)) {
                    is CalcResult.Success -> {
                        ic.beginBatchEdit()
                        ic.deleteSurroundingText(parsed.replaceLength, 0)
                        ic.commitText(result.formatted, 1)
                        ic.endBatchEdit()
                        lastUndo = UndoRecord(
                            insertedText = result.formatted,
                            originalCommand = parsed.rawText
                        )
                        keyboardView?.updateState(toolbarState = computeToolbarState())
                    }
                    is CalcResult.Invalid -> {
                        activeNotice = result.reason
                        keyboardView?.updateState(toolbarState = computeToolbarState())
                    }
                }
            }
            CommandType.AI -> {
                val prompt = parsed.argument.trim()
                if (prompt.isEmpty()) {
                    activeNotice = "Enter a prompt after /ai"
                    keyboardView?.updateState(toolbarState = computeToolbarState())
                    return
                }
                launchAiRequest(
                    loadingLabel = "Generating…",
                    request = AiCommandRequest.Generate(prompt),
                    replaceCommand = parsed
                )
            }
            CommandType.COMMENT -> {
                val question = parsed.argument.trim()
                if (question.isEmpty()) {
                    activeNotice = "Enter a question after ${parsed.triggerUsed}"
                    keyboardView?.updateState(toolbarState = computeToolbarState())
                    return
                }
                launchAiRequest(
                    loadingLabel = "Answering…",
                    request = AiCommandRequest.Answer(question),
                    replaceCommand = null
                )
            }
        }
    }

    override fun onUndoCalcClicked() {
        val undo = lastUndo ?: return
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(undo.insertedText.length, 0)?.toString()
        if (SelectionContextCapture.verifyUndoBuffer(before, undo.insertedText)) {
            ic.beginBatchEdit()
            ic.deleteSurroundingText(undo.insertedText.length, 0)
            ic.commitText(undo.originalCommand, 1)
            ic.endBatchEdit()
        }
        lastUndo = null
        keyboardView?.updateState(toolbarState = computeToolbarState())
    }

    override fun onCancelAiClicked() {
        cancelActiveAiJob()
        activeNotice = "Cancelled"
        keyboardView?.updateState(toolbarState = computeToolbarState())
    }

    override fun onInsertPreviewClicked() {
        val preview = activePreview ?: return
        val ic = currentInputConnection ?: return

        val snapshot = preview.rewriteSnapshot
        if (snapshot != null) {
            val currentSelected = ic.getSelectedText(0)?.toString()
            val verified = SelectionContextCapture.verifySelectionForApply(
                snapshot = snapshot,
                currentSessionId = editorSessionId,
                currentSelectedText = currentSelected,
                currentSelStart = currentSelStart,
                currentSelEnd = currentSelEnd
            )
            if (verified) {
                ic.beginBatchEdit()
                val applied = ic.commitText(preview.text, 1)
                ic.endBatchEdit()
                if (applied) {
                    lastUndo = UndoRecord(
                        insertedText = preview.text,
                        originalCommand = snapshot.selectedText
                    )
                    activePreview = null
                } else {
                    activePreview = PendingPreview(
                        text = preview.text,
                        subtitle = "Manual Insert",
                        rewriteSnapshot = null
                    )
                    activeNotice = null
                }
            } else {
                // Selection shifted or lost: retain response for manual insertion
                activePreview = PendingPreview(
                    text = preview.text,
                    subtitle = "Manual Insert",
                    rewriteSnapshot = null
                )
            }
        } else {
            ic.commitText(preview.text, 1)
            activePreview = null
        }

        keyboardView?.updateState(toolbarState = computeToolbarState())
    }

    override fun onDismissNoticeClicked() {
        activeNotice = null
        activePreview = null
        clearCustomRewrite()
        keyboardView?.updateState(toolbarState = computeToolbarState())
    }

    private fun launchRewriteRequest(snapshot: SelectionSnapshot, instruction: String) {
        cancelActiveAiJob()
        activeNotice = null
        activePreview = null
        activeLoadingLabel = "Rewriting…"
        keyboardView?.updateState(toolbarState = computeToolbarState())

        val request = AiCommandRequest.Rewrite(
            selectedText = snapshot.selectedText,
            precedingContext = snapshot.precedingContext,
            followingContext = snapshot.followingContext,
            instruction = instruction
        )

        activeAiJob = serviceScope.launch {
            val response = aiExecutor.execute(request)
            activeLoadingLabel = null

            when (response) {
                is AiCommandResponse.Success -> {
                    activePreview = PendingPreview(
                        text = response.text,
                        subtitle = "Rewrite",
                        rewriteSnapshot = snapshot
                    )
                }
                is AiCommandResponse.NotConfigured -> activeNotice = response.reason
                is AiCommandResponse.Error -> activeNotice = response.message
            }
            keyboardView?.updateState(toolbarState = computeToolbarState())
        }
    }

    private fun launchAiRequest(
        loadingLabel: String,
        request: AiCommandRequest,
        replaceCommand: CommandParseResult.ActiveCommand?
    ) {
        cancelActiveAiJob()
        activeNotice = null
        activePreview = null
        activeLoadingLabel = loadingLabel
        keyboardView?.updateState(toolbarState = computeToolbarState())

        activeAiJob = serviceScope.launch {
            val response = aiExecutor.execute(request)
            activeLoadingLabel = null

            when (response) {
                is AiCommandResponse.Success -> {
                    if (replaceCommand != null && trySafeReplace(replaceCommand, response.text)) {
                        lastUndo = UndoRecord(
                            insertedText = response.text,
                            originalCommand = replaceCommand.rawText
                        )
                    } else {
                        val subtitle = if (request is AiCommandRequest.Answer) {
                            if (response.isVerifiedCurrent) "Live search" else "General"
                        } else {
                            "Preview"
                        }
                        activePreview = PendingPreview(text = response.text, subtitle = subtitle)
                    }
                }
                is AiCommandResponse.NotConfigured -> activeNotice = response.reason
                is AiCommandResponse.Error -> activeNotice = response.message
            }
            keyboardView?.updateState(toolbarState = computeToolbarState())
        }
    }

    private fun trySafeReplace(
        command: CommandParseResult.ActiveCommand,
        replacement: String
    ): Boolean {
        val ic = currentInputConnection ?: return false
        val before = ic.getTextBeforeCursor(command.replaceLength, 0)?.toString() ?: return false
        if (before != command.rawText) return false

        ic.beginBatchEdit()
        val deleted = ic.deleteSurroundingText(command.replaceLength, 0)
        val committed = if (deleted) ic.commitText(replacement, 1) else false
        ic.endBatchEdit()
        return deleted && committed
    }

    private fun cancelActiveAiJob() {
        activeAiJob?.cancel()
        activeAiJob = null
        activeLoadingLabel = null
    }

    private fun clearCustomRewrite() {
        customRewriteSnapshot = null
        customRewriteBuffer = ""
    }

    private fun computeToolbarState(): CommandToolbarState {
        if (currentEditorConfig.isSensitiveField) {
            return CommandToolbarState.Idle
        }
        activeLoadingLabel?.let { return CommandToolbarState.Loading(it) }
        if (customRewriteSnapshot != null) {
            return CommandToolbarState.CustomRewriteInput(customRewriteBuffer)
        }
        activePreview?.let { preview ->
            val actionLabel = if (preview.rewriteSnapshot != null) "Apply" else "Insert"
            return CommandToolbarState.Preview(preview.text, preview.subtitle, actionLabel)
        }
        activeNotice?.let { return CommandToolbarState.Notice(it) }
        lastUndo?.let { return CommandToolbarState.UndoAvailable("Done") }

        val hasSelection = currentSelStart >= 0 && currentSelEnd >= 0 && currentSelStart != currentSelEnd
        if (hasSelection) {
            return CommandToolbarState.RewriteActions(RewritePreset.entries)
        }

        val before = currentInputConnection?.getTextBeforeCursor(CommandParser.MAX_LOOKBACK_CHARS, 0)
        return when (val parsed = CommandParser.parse(before)) {
            is CommandParseResult.None -> CommandToolbarState.Idle
            is CommandParseResult.Autocomplete -> CommandToolbarState.Suggestions(parsed.suggestions)
            is CommandParseResult.ActiveCommand -> {
                val hint = if (parsed.type == CommandType.CALC && parsed.argument.isNotBlank()) {
                    (LocalCalculator.evaluate(parsed.argument) as? CalcResult.Success)?.let { "= ${it.formatted}" }
                } else {
                    null
                }
                CommandToolbarState.ActiveCommand(
                    command = parsed,
                    previewHint = hint,
                    canRun = parsed.argument.isNotBlank()
                )
            }
        }
    }

    private fun resolveInitialShiftState(): ShiftState {
        if (!currentEditorConfig.autoCapSentences) return ShiftState.OFF
        val capsMode = currentInputConnection?.getCursorCapsMode(
            currentInputEditorInfo?.inputType ?: 0
        ) ?: 0
        return if (capsMode != 0) ShiftState.ON else ShiftState.OFF
    }
}
