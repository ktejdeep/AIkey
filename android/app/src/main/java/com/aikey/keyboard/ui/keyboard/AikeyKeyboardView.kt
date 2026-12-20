package com.aikey.keyboard.ui.keyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isEmpty
import com.aikey.keyboard.command.CommandParseResult
import com.aikey.keyboard.command.CommandSuggestion
import com.aikey.keyboard.data.KeyboardHeight
import com.aikey.keyboard.data.ThemeMode
import com.aikey.keyboard.rewrite.RewritePreset
import com.aikey.keyboard.typing.WordSuggestion

sealed interface CommandToolbarState {
    data object Idle : CommandToolbarState
    data class Words(val items: List<WordSuggestion>) : CommandToolbarState
    data class Suggestions(val items: List<CommandSuggestion>) : CommandToolbarState
    data class ActiveCommand(
        val command: CommandParseResult.ActiveCommand,
        val previewHint: String? = null,
        val canRun: Boolean = true
    ) : CommandToolbarState
    data class RewriteActions(val presets: List<RewritePreset>) : CommandToolbarState
    data class CustomRewriteInput(val instructionText: String) : CommandToolbarState
    data class UndoAvailable(val label: String) : CommandToolbarState
    data class Loading(val label: String) : CommandToolbarState
    data class Preview(
        val text: String,
        val subtitle: String? = null,
        val primaryActionLabel: String = "Insert"
    ) : CommandToolbarState
    data class Notice(val message: String) : CommandToolbarState
}

class AikeyKeyboardView(
    context: Context,
    private val listener: Listener
) : LinearLayout(context) {

    interface Listener {
        fun onCharacterKey(text: String)
        fun onWordSuggestionClicked(choice: WordSuggestion, shift: ShiftState): Boolean
        fun onEmojiClicked(emoji: String)
        fun onBackspace()
        fun onEnter()
        fun onSwitchIme()
        fun onOpenSettings()
        fun onCommandSuggestionClicked(suggestion: CommandSuggestion)
        fun onRewritePresetClicked(preset: RewritePreset)
        fun onRunCustomRewriteClicked()
        fun onRunCommandClicked()
        fun onUndoCalcClicked()
        fun onCancelAiClicked()
        fun onInsertPreviewClicked()
        fun onDismissNoticeClicked()
    }

    private var mode: KeyboardMode = KeyboardMode.QWERTY
    private var shiftState: ShiftState = ShiftState.ON
    private val shiftStateMachine = ShiftStateMachine()
    private var manualShift = false
    private var alphaMode = KeyboardMode.QWERTY
    private var themeMode: ThemeMode = ThemeMode.DARK
    private var keyboardHeight: KeyboardHeight = KeyboardHeight.NORMAL
    private var hapticEnabled: Boolean = true
    private var enterLabel: String = "↵"
    private var toolbarState: CommandToolbarState = CommandToolbarState.Idle

    private val stripBar = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), 0, dp(4), 0)
    }

    private val toolbarContentScroll = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
    }

    private val toolbarContentRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private val settingsButton = GlassButton(context).apply {
        setOnClickListener { listener.onOpenSettings() }
    }

    private val switchImeStripButton = GlassButton(context).apply {
        setOnClickListener { listener.onSwitchIme() }
    }

    private val grid = KeyGrid(context, ::handleKeyTrigger, listener::onSwitchIme)
    private var emojiPanel: EmojiPanel? = null
    private val words = LinearLayout(context).apply {
        orientation = HORIZONTAL
        visibility = GONE
        showDividers = SHOW_DIVIDER_MIDDLE
        repeat(3) { index ->
            val button = GlassButton(context).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                includeFontPadding = false
                setPadding(dp(3), 0, dp(3), 0)
                setAutoSizeTextTypeUniformWithConfiguration(9, 16, 1, TypedValue.COMPLEX_UNIT_SP)
                setOnClickListener { acceptWord(index) }
            }
            addView(button, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
    }

    init {
        orientation = VERTICAL
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        toolbarContentScroll.addView(
            toolbarContentRow,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        stripBar.addView(toolbarContentScroll)
        stripBar.addView(words, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        stripBar.addView(switchImeStripButton, LayoutParams(dp(42), LayoutParams.MATCH_PARENT))
        stripBar.addView(settingsButton, LayoutParams(dp(42), LayoutParams.MATCH_PARENT))
        addView(stripBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(46)))
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(2), dp(3), dp(2), dp(8))
        })
        // Decor may already have fitted the nav bar. Use only the remaining
        // insets delivered here, never the IME's own height or root insets.
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
            )
            setPadding(safe.left, 0, safe.right, safe.bottom)
            insets
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && w != oldw) background = currentPalette().backdrop(w)
    }

    private fun styleToolbar(colors: KeyboardPalette) {
        stripBar.background = colors.toolbar()
        switchImeStripButton.style(colors, null, KeyIcon.GLOBE)
        settingsButton.style(colors, null, KeyIcon.SETTINGS)
        val line = if (colors.dark) 0x30CFE6FF else 0x35102848
        words.dividerDrawable = object : ColorDrawable(line) {
            override fun getIntrinsicWidth() = dp(1).coerceAtLeast(1)
        }
        words.dividerPadding = dp(14)
        for (i in 0 until words.childCount) {
            val button = words.getChildAt(i) as GlassButton
            button.style(colors, null)
            if (i == 0) {
                button.setTextColor(colors.emphasis)
                button.typeface = Typeface.create("sans-serif-medium", 0)
            }
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val config = resources.configuration
        val screenHeight = dp(config.screenHeightDp)
        val parentHeight = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            screenHeight
        } else {
            MeasureSpec.getSize(heightMeasureSpec)
        }
        val params = grid.layoutParams as LayoutParams
        val chromeHeight = stripBar.layoutParams.height + params.topMargin + params.bottomMargin
        // A wrap-content IME can be measured again with its own height as
        // the parent limit. Apply the screen fraction only once.
        params.height = KeyGeometry.gridHeight(
            usableHeight = screenHeight - paddingBottom,
            chromeHeight = chromeHeight,
            rowCount = KeyboardLayouts.rowsFor(mode).size,
            preferredKeyDp = keyboardHeight.keyHeightDp,
            density = resources.displayMetrics.density,
            landscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
        ).coerceAtMost((parentHeight - paddingBottom - chromeHeight).coerceAtLeast(0))
        emojiPanel?.layoutParams?.height = params.height + chromeHeight
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun resetForEditor() {
        closeEmojiPanel()
        alphaMode = KeyboardMode.QWERTY
        resetManualShift()
    }

    fun acceptsAutoShift() = !manualShift && shiftState != ShiftState.CAPS_LOCK

    fun updateFromEditor(autoShift: ShiftState?, toolbar: CommandToolbarState) {
        updateState(
            shiftState = if (autoShift != null && acceptsAutoShift()) autoShift else shiftState,
            toolbarState = toolbar
        )
    }

    fun updateState(
        mode: KeyboardMode = this.mode,
        shiftState: ShiftState = this.shiftState,
        enterLabel: String = this.enterLabel,
        themeMode: ThemeMode = this.themeMode,
        keyboardHeight: KeyboardHeight = this.keyboardHeight,
        hapticEnabled: Boolean = this.hapticEnabled,
        toolbarState: CommandToolbarState = this.toolbarState,
        refreshConfiguration: Boolean = false
    ) {
        val layoutChanged = grid.isEmpty() || this.mode != mode
        val paletteChanged = grid.isEmpty() || refreshConfiguration || this.themeMode != themeMode
        val shiftChanged = this.shiftState != shiftState
        val enterChanged = this.enterLabel != enterLabel
        val toolbarChanged = !sameToolbar(this.toolbarState, toolbarState) ||
            (layoutChanged && toolbarState == CommandToolbarState.Idle)
        if (this.keyboardHeight != keyboardHeight || refreshConfiguration) requestLayout()
        if (mode.isAlphabetic) alphaMode = mode
        this.mode = mode
        this.shiftState = shiftState
        this.enterLabel = enterLabel
        this.themeMode = themeMode
        this.keyboardHeight = keyboardHeight
        this.hapticEnabled = hapticEnabled
        this.toolbarState = toolbarState

        grid.hapticEnabled = hapticEnabled
        if (layoutChanged) grid.setMode(mode)
        if (layoutChanged || paletteChanged || shiftChanged || enterChanged) {
            val palette = currentPalette()
            if (paletteChanged) {
                if (width > 0) background = palette.backdrop(width)
                styleToolbar(palette)
            }
            for (i in 0 until grid.childCount) {
                val spec = grid.cell(i).spec
                val button = grid.button(i)
                if (layoutChanged || paletteChanged || (enterChanged && spec is KeySpec.Enter) ||
                    (shiftChanged && spec is KeySpec.Shift)
                ) {
                    button.bind(
                        spec, resolveButtonText(spec), palette,
                        shiftActive = spec is KeySpec.Shift && shiftState != ShiftState.OFF
                    )
                } else if (shiftChanged && spec is KeySpec.Character && spec.primary != spec.shifted) {
                    button.text = spec.resolveLabel(shiftState)
                }
            }
        }
        if (paletteChanged) emojiPanel?.applyPalette(currentPalette())
        if (paletteChanged || toolbarChanged || (shiftChanged && toolbarState is CommandToolbarState.Words)) {
            renderToolbar()
        }
    }

    // Run reads the current editor contents. Changes to an invisible argument
    // don't require replacing the Run button underneath a finger.
    private fun sameToolbar(old: CommandToolbarState, new: CommandToolbarState): Boolean =
        if (old is CommandToolbarState.ActiveCommand && new is CommandToolbarState.ActiveCommand) {
            old.command.triggerUsed == new.command.triggerUsed &&
                old.previewHint == new.previewHint && old.canRun == new.canRun
        } else old == new

    fun cancelAllPendingTouches() = grid.cancelTouches()

    private fun acceptWord(index: Int) {
        val state = toolbarState as? CommandToolbarState.Words ?: return
        val choice = state.items.getOrNull(index) ?: return
        if (listener.onWordSuggestionClicked(choice, shiftState)) {
            manualShift = false
            updateState(shiftState = shiftStateMachine.onCharacterCommitted(shiftState))
        }
    }

    private fun openEmojiPanel() {
        cancelAllPendingTouches()
        val panel = emojiPanel ?: EmojiPanel(
            context, listener::onEmojiClicked, listener::onBackspace, ::closeEmojiPanel
        ).also {
            emojiPanel = it
            addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        panel.open(mode, currentPalette())
        stripBar.visibility = GONE
        grid.visibility = GONE
        panel.visibility = VISIBLE
    }

    fun closeEmojiPanel() {
        val panel = emojiPanel ?: return
        panel.close()
        panel.visibility = GONE
        grid.visibility = VISIBLE
        stripBar.visibility = VISIBLE
    }

    private fun currentPalette(): KeyboardPalette {
        val isDark = when (themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> {
                val uiMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                uiMode == Configuration.UI_MODE_NIGHT_YES
            }
        }
        return if (isDark) KeyboardPalette.Dark else KeyboardPalette.Light
    }

    private fun modeBadge(): String = when (mode) {
        KeyboardMode.QWERTY -> "AIKEY"
        KeyboardMode.QWERTY_EMAIL -> "AIKEY • EMAIL"
        KeyboardMode.QWERTY_URI -> "AIKEY • URL"
        KeyboardMode.SYMBOLS -> "AIKEY • SYM"
        KeyboardMode.SYMBOLS_MORE -> "AIKEY • SYM+"
        KeyboardMode.NUMBER_PAD -> "AIKEY • 123"
        KeyboardMode.PHONE_PAD -> "AIKEY • PHONE"
    }

    private fun renderToolbar() {
        val palette = currentPalette()
        val showWords = toolbarState is CommandToolbarState.Words
        toolbarContentScroll.visibility = if (showWords) GONE else VISIBLE
        words.visibility = if (showWords) VISIBLE else GONE
        if (!toolbarContentRow.isEmpty()) toolbarContentRow.removeAllViews()
        when (val state = toolbarState) {
            is CommandToolbarState.Words -> {
                for (i in 0 until words.childCount) {
                    val button = words.getChildAt(i) as TextView
                    val label = state.items.getOrNull(i)?.label(shiftState)
                    button.visibility = if (label == null) GONE else VISIBLE
                    if (button.text != label) button.text = label
                }
            }

            is CommandToolbarState.Idle -> {
                toolbarContentRow.addView(createToolbarLabel(modeBadge(), palette.toolbarText, bold = true))
            }

            is CommandToolbarState.Suggestions -> {
                state.items.forEach { suggestion ->
                    toolbarContentRow.addView(
                        createToolbarChip(
                            label = suggestion.trigger,
                            tone = palette.chip
                        ) {
                            listener.onCommandSuggestionClicked(suggestion)
                        }
                    )
                }
            }

            is CommandToolbarState.ActiveCommand -> {
                val hint = state.previewHint?.let { " • $it" } ?: ""
                toolbarContentRow.addView(
                    createToolbarLabel("${state.command.triggerUsed}$hint", palette.toolbarText, bold = true)
                )
                if (state.canRun) {
                    toolbarContentRow.addView(
                        createToolbarChip(
                            label = "Run",
                            tone = palette.accent
                        ) {
                            listener.onRunCommandClicked()
                        }
                    )
                }
            }

            is CommandToolbarState.RewriteActions -> {
                state.presets.forEach { preset ->
                    toolbarContentRow.addView(
                        createToolbarChip(
                            label = preset.chipLabel,
                            tone = palette.chip
                        ) {
                            listener.onRewritePresetClicked(preset)
                        }
                    )
                }
            }

            is CommandToolbarState.CustomRewriteInput -> {
                val display = state.instructionText.ifEmpty { "Type instruction…" }
                toolbarContentRow.addView(createToolbarLabel("Rewrite: $display", palette.toolbarText, bold = false))
                if (state.instructionText.isNotBlank()) {
                    toolbarContentRow.addView(
                        createToolbarChip(
                            label = "Run",
                            tone = palette.accent
                        ) {
                            listener.onRunCustomRewriteClicked()
                        }
                    )
                }
                toolbarContentRow.addView(
                    createToolbarChip(
                        label = "✕",
                        tone = palette.chip
                    ) {
                        listener.onDismissNoticeClicked()
                    }
                )
            }

            is CommandToolbarState.UndoAvailable -> {
                toolbarContentRow.addView(createToolbarLabel(state.label, palette.toolbarText, bold = true))
                toolbarContentRow.addView(
                    createToolbarChip(
                        label = "Undo",
                        tone = palette.chip
                    ) {
                        listener.onUndoCalcClicked()
                    }
                )
            }

            is CommandToolbarState.Loading -> {
                toolbarContentRow.addView(createToolbarLabel(state.label, palette.toolbarText, bold = true))
                toolbarContentRow.addView(
                    createToolbarChip(
                        label = "Cancel",
                        tone = palette.chip
                    ) {
                        listener.onCancelAiClicked()
                    }
                )
            }

            is CommandToolbarState.Preview -> {
                val prefix = state.subtitle?.let { "[$it] " } ?: ""
                val display = "$prefix${state.text.replace('\n', ' ')}"
                toolbarContentRow.addView(createToolbarLabel(display, palette.toolbarText, bold = false))
                toolbarContentRow.addView(
                    createToolbarChip(
                        label = state.primaryActionLabel,
                        tone = palette.accent
                    ) {
                        listener.onInsertPreviewClicked()
                    }
                )
                toolbarContentRow.addView(
                    createToolbarChip(
                        label = "✕",
                        tone = palette.chip
                    ) {
                        listener.onDismissNoticeClicked()
                    }
                )
            }

            is CommandToolbarState.Notice -> {
                toolbarContentRow.addView(createToolbarLabel(state.message, palette.toolbarText, bold = false))
                toolbarContentRow.addView(
                    createToolbarChip(
                        label = "✕",
                        tone = palette.chip
                    ) {
                        listener.onDismissNoticeClicked()
                    }
                )
            }
        }
    }

    private fun createToolbarLabel(text: String, color: Int, bold: Boolean): TextView =
        TextView(context).apply {
            this.text = text
            setTextColor(color)
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(4), dp(2), dp(8), dp(2))
            maxLines = 1
        }

    private fun createToolbarChip(
        label: String,
        tone: GlassTone,
        onClick: () -> Unit
    ): TextView = GlassButton(context).apply {
        text = label
        typeface = Typeface.create("sans-serif-medium", 0)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        gravity = Gravity.CENTER
        minWidth = dp(44)
        setPadding(dp(13), 0, dp(13), 0)
        style(currentPalette(), tone, if (label == "✕") KeyIcon.CLOSE else null)
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        setOnClickListener { onClick() }
    }

    private fun resolveButtonText(spec: KeySpec): String = when (spec) {
        is KeySpec.Character -> spec.resolveLabel(shiftState)
        is KeySpec.Shift -> when (shiftState) {
            ShiftState.OFF -> "⇧"
            ShiftState.ON -> "⬆"
            ShiftState.CAPS_LOCK -> "⇪"
        }
        is KeySpec.Backspace -> "⌫"
        is KeySpec.ModeSwitch -> spec.label
        is KeySpec.SwitchIme -> "🌐"
        KeySpec.Emoji -> "😊"
        is KeySpec.Space -> "AIKEY"
        is KeySpec.Enter -> enterLabel
    }

    private fun handleKeyTrigger(spec: KeySpec) {
        when (spec) {
            is KeySpec.Character -> {
                manualShift = false
                val out = spec.resolveLabel(shiftState)
                listener.onCharacterKey(out)
                if (mode.isAlphabetic) {
                    val nextShift = shiftStateMachine.onCharacterCommitted(shiftState)
                    if (nextShift != shiftState) {
                        updateState(shiftState = nextShift)
                    }
                }
            }
            is KeySpec.Shift -> {
                manualShift = true
                updateState(shiftState = shiftStateMachine.onShiftTapped(shiftState, SystemClock.uptimeMillis()))
            }
            is KeySpec.Backspace -> listener.onBackspace()
            is KeySpec.ModeSwitch -> {
                shiftStateMachine.resetTapHistory()
                val target = if (spec.targetMode == KeyboardMode.QWERTY) alphaMode else spec.targetMode
                updateState(mode = target)
            }
            is KeySpec.SwitchIme -> listener.onSwitchIme()
            KeySpec.Emoji -> openEmojiPanel()
            is KeySpec.Space -> {
                resetManualShift()
                listener.onCharacterKey(" ")
            }
            is KeySpec.Enter -> {
                resetManualShift()
                listener.onEnter()
            }
        }
    }

    private fun resetManualShift() {
        manualShift = false
        shiftStateMachine.resetTapHistory()
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
