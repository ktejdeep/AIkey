package com.aikey.keyboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.aikey.keyboard.ui.keyboard.KeyboardMode

data class EditorConfiguration(
    val initialMode: KeyboardMode,
    val enterLabel: String,
    val imeAction: Int,
    val isMultiLine: Boolean,
    val shouldPerformImeAction: Boolean,
    val isSensitiveField: Boolean,
    val autoCapSentences: Boolean,
    val allowWordSuggestions: Boolean
)

object EditorInfoHelper {

    fun inspect(info: EditorInfo?): EditorConfiguration {
        if (info == null) {
            return EditorConfiguration(
                initialMode = KeyboardMode.QWERTY,
                enterLabel = "↵",
                imeAction = EditorInfo.IME_ACTION_UNSPECIFIED,
                isMultiLine = false,
                shouldPerformImeAction = false,
                isSensitiveField = true,
                autoCapSentences = false,
                allowWordSuggestions = false
            )
        }

        val inputType = info.inputType
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION

        val initialMode = when (inputClass) {
            InputType.TYPE_CLASS_NUMBER -> KeyboardMode.NUMBER_PAD
            InputType.TYPE_CLASS_PHONE -> KeyboardMode.PHONE_PAD
            InputType.TYPE_CLASS_TEXT -> when (variation) {
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> KeyboardMode.QWERTY_EMAIL
                InputType.TYPE_TEXT_VARIATION_URI -> KeyboardMode.QWERTY_URI
                else -> KeyboardMode.QWERTY
            }
            else -> KeyboardMode.QWERTY
        }

        val isSensitivePassword = when (inputClass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }

        val noPersonalizedLearning =
            (info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0

        val isMultiLine = inputClass == InputType.TYPE_CLASS_TEXT &&
            ((inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0 ||
                (inputType and InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE) != 0)

        val rawAction = info.imeOptions and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val hasExplicitAction = rawAction != EditorInfo.IME_ACTION_NONE &&
            rawAction != EditorInfo.IME_ACTION_UNSPECIFIED

        val shouldPerformImeAction = hasExplicitAction && !(isMultiLine && noEnterAction)

        val enterLabel = if (!shouldPerformImeAction) {
            "↵"
        } else {
            when (rawAction) {
                EditorInfo.IME_ACTION_GO -> "Go"
                EditorInfo.IME_ACTION_SEARCH -> "Search"
                EditorInfo.IME_ACTION_SEND -> "Send"
                EditorInfo.IME_ACTION_NEXT -> "Next"
                EditorInfo.IME_ACTION_DONE -> "Done"
                else -> "↵"
            }
        }

        val sensitive = isSensitivePassword || noPersonalizedLearning
        val autoCapSentences = !sensitive &&
            inputClass == InputType.TYPE_CLASS_TEXT &&
            variation != InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS &&
            variation != InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS &&
            variation != InputType.TYPE_TEXT_VARIATION_URI

        return EditorConfiguration(
            initialMode = initialMode,
            enterLabel = enterLabel,
            imeAction = rawAction,
            isMultiLine = isMultiLine,
            shouldPerformImeAction = shouldPerformImeAction,
            isSensitiveField = sensitive,
            autoCapSentences = autoCapSentences,
            allowWordSuggestions = autoCapSentences &&
                inputType and (InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE) == 0 &&
                variation != InputType.TYPE_TEXT_VARIATION_FILTER &&
                variation != InputType.TYPE_TEXT_VARIATION_PHONETIC
        )
    }
}
