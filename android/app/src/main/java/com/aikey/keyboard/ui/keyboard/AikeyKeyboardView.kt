package com.aikey.keyboard.ui.keyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.aikey.keyboard.command.CommandParseResult
import com.aikey.keyboard.command.CommandSuggestion
import com.aikey.keyboard.data.KeyboardHeight
import com.aikey.keyboard.data.ThemeMode
import com.aikey.keyboard.rewrite.RewritePreset

sealed interface CommandToolbarState {
    data object Idle : CommandToolbarState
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
    private var themeMode: ThemeMode = ThemeMode.SYSTEM
    private var keyboardHeight: KeyboardHeight = KeyboardHeight.NORMAL
    private var hapticEnabled: Boolean = true
    private var enterLabel: String = "↵"
    private var toolbarState: CommandToolbarState = CommandToolbarState.Idle

    private val stripBar = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), dp(4), dp(8), dp(4))
    }

    private val toolbarContentScroll = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
    }

    private val toolbarContentRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private val settingsButton = TextView(context).apply {
        text = "⚙"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        setPadding(dp(8), dp(4), dp(8), dp(4))
        setOnClickListener { listener.onOpenSettings() }
    }

    private val switchImeStripButton = TextView(context).apply {
        text = "🌐"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(dp(8), dp(4), dp(6), dp(4))
        setOnClickListener { listener.onSwitchIme() }
    }

    private val rowsContainer = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(dp(4), dp(4), dp(4), dp(8))
    }

    private val activeButtons = mutableListOf<KeyButton>()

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
        stripBar.addView(switchImeStripButton)
        stripBar.addView(settingsButton)
        addView(stripBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(40)))
        addView(rowsContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        rebuildKeys()
    }

    fun updateState(
        mode: KeyboardMode = this.mode,
        shiftState: ShiftState = this.shiftState,
        enterLabel: String = this.enterLabel,
        themeMode: ThemeMode = this.themeMode,
        keyboardHeight: KeyboardHeight = this.keyboardHeight,
        hapticEnabled: Boolean = this.hapticEnabled,
        toolbarState: CommandToolbarState = this.toolbarState,
        forceRebuild: Boolean = false
    ) {
        val layoutChanged = forceRebuild || this.mode != mode || this.keyboardHeight != keyboardHeight
        this.mode = mode
        this.shiftState = shiftState
        this.enterLabel = enterLabel
        this.themeMode = themeMode
        this.keyboardHeight = keyboardHeight
        this.hapticEnabled = hapticEnabled
        this.toolbarState = toolbarState

        if (layoutChanged) {
            rebuildKeys()
        } else {
            refreshLabelsAndTheme()
        }
        renderToolbar()
    }

    fun cancelAllPendingTouches() {
        activeButtons.forEach { it.cancelPendingCallbacks() }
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

    private fun computeKeyHeightPx(rowCount: Int): Int {
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val baseDp = keyboardHeight.keyHeightDp
        val rowScale = if (rowCount >= 5) 0.88f else 1f
        val orientationScale = if (isLandscape) 0.78f else 1f
        return dp((baseDp * rowScale * orientationScale).toInt().coerceAtLeast(32))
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
        toolbarContentRow.removeAllViews()
        stripBar.setBackgroundColor(palette.toolbarBackground)
        settingsButton.setTextColor(palette.toolbarText)
        switchImeStripButton.setTextColor(palette.toolbarText)

        when (val state = toolbarState) {
            is CommandToolbarState.Idle -> {
                toolbarContentRow.addView(createToolbarLabel(modeBadge(), palette.toolbarText, bold = true))
            }

            is CommandToolbarState.Suggestions -> {
                state.items.forEach { suggestion ->
                    toolbarContentRow.addView(
                        createToolbarChip(
                            label = suggestion.trigger,
                            bgColor = palette.keyNormal,
                            textColor = palette.keyText,
                            borderColor = palette.keyBorder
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
                            bgColor = palette.keyAccent,
                            textColor = palette.keyAccentText,
                            borderColor = palette.keyAccent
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
                            bgColor = palette.keyNormal,
                            textColor = palette.keyText,
                            borderColor = palette.keyBorder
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
                            bgColor = palette.keyAccent,
                            textColor = palette.keyAccentText,
                            borderColor = palette.keyAccent
                        ) {
                            listener.onRunCustomRewriteClicked()
                        }
                    )
                }
                toolbarContentRow.addView(
                    createToolbarChip(
                        label = "✕",
                        bgColor = palette.keyFunctional,
                        textColor = palette.keyText,
                        borderColor = palette.keyBorder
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
                        bgColor = palette.keyFunctional,
                        textColor = palette.keyText,
                        borderColor = palette.keyBorder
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
                        bgColor = palette.keyFunctional,
                        textColor = palette.keyText,
                        borderColor = palette.keyBorder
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
                        bgColor = palette.keyAccent,
                        textColor = palette.keyAccentText,
                        borderColor = palette.keyAccent
                    ) {
                        listener.onInsertPreviewClicked()
                    }
                )
                toolbarContentRow.addView(
                    createToolbarChip(
                        label = "✕",
                        bgColor = palette.keyFunctional,
                        textColor = palette.keyText,
                        borderColor = palette.keyBorder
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
                        bgColor = palette.keyFunctional,
                        textColor = palette.keyText,
                        borderColor = palette.keyBorder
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
        bgColor: Int,
        textColor: Int,
        borderColor: Int,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label
        setTextColor(textColor)
        typeface = Typeface.DEFAULT_BOLD
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(10), dp(4), dp(10), dp(4))
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(bgColor)
            setStroke(1, borderColor)
        }
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(6)
        }
        setOnClickListener { onClick() }
    }

    private fun rebuildKeys() {
        cancelAllPendingTouches()
        activeButtons.clear()
        rowsContainer.removeAllViews()

        val palette = currentPalette()
        setBackgroundColor(palette.background)

        val rows = KeyboardLayouts.rowsFor(mode)
        val keyHeight = computeKeyHeightPx(rows.size)
        val keyMarginH = dp(3)
        val rowMarginV = dp(3)

        rows.forEach { rowSpecs ->
            val rowLayout = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
            }
            val isMiddleAlphaRow = mode.isAlphabetic && rowSpecs.size == 9
            if (isMiddleAlphaRow) {
                rowLayout.setPadding(dp(16), 0, dp(16), 0)
            }

            rowSpecs.forEach { spec ->
                val isAccent = spec is KeySpec.Enter
                val button = KeyButton(context, spec, isAccent = isAccent).apply {
                    hapticEnabled = this@AikeyKeyboardView.hapticEnabled
                    tag = spec
                    text = resolveButtonText(spec)
                    applyPalette(palette, isShiftActive = spec is KeySpec.Shift && shiftState != ShiftState.OFF)
                    setListeners(
                        onTrigger = { handleKeyTrigger(it) },
                        onLongPress = if (spec is KeySpec.Space) {
                            {
                                listener.onSwitchIme()
                                true
                            }
                        } else null
                    )
                }
                activeButtons.add(button)

                val lp = LayoutParams(0, keyHeight, spec.weight).apply {
                    setMargins(keyMarginH, rowMarginV, keyMarginH, rowMarginV)
                }
                rowLayout.addView(button, lp)
            }

            rowsContainer.addView(
                rowLayout,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            )
        }
        renderToolbar()
    }

    private fun refreshLabelsAndTheme() {
        val palette = currentPalette()
        setBackgroundColor(palette.background)

        activeButtons.forEach { button ->
            val spec = button.tag as? KeySpec ?: return@forEach
            button.hapticEnabled = hapticEnabled
            button.text = resolveButtonText(spec)
            button.applyPalette(
                palette = palette,
                isShiftActive = spec is KeySpec.Shift && shiftState != ShiftState.OFF
            )
        }
        renderToolbar()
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
        is KeySpec.Space -> "AIKEY"
        is KeySpec.Enter -> enterLabel
    }

    private fun handleKeyTrigger(spec: KeySpec) {
        when (spec) {
            is KeySpec.Character -> {
                val out = spec.resolveLabel(shiftState)
                listener.onCharacterKey(out)
                if (mode.isAlphabetic) {
                    val nextShift = shiftStateMachine.onCharacterCommitted(shiftState)
                    if (nextShift != shiftState) {
                        shiftState = nextShift
                        refreshLabelsAndTheme()
                    }
                }
            }
            is KeySpec.Shift -> {
                shiftState = shiftStateMachine.onShiftTapped(shiftState, SystemClock.uptimeMillis())
                refreshLabelsAndTheme()
            }
            is KeySpec.Backspace -> listener.onBackspace()
            is KeySpec.ModeSwitch -> {
                mode = spec.targetMode
                shiftStateMachine.resetTapHistory()
                rebuildKeys()
            }
            is KeySpec.SwitchIme -> listener.onSwitchIme()
            is KeySpec.Space -> listener.onCharacterKey(" ")
            is KeySpec.Enter -> listener.onEnter()
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
