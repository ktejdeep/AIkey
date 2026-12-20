package com.aikey.keyboard.ui.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isEmpty
import androidx.core.view.isVisible
import kotlin.math.roundToInt

/** The search pad never takes input focus or sends its keys to the app. */
@SuppressLint("ViewConstructor")
internal class EmojiPanel(
    context: Context,
    private val insert: (String) -> Unit,
    private val backspace: () -> Unit,
    private val dismiss: () -> Unit
) : LinearLayout(context) {
    private var palette = KeyboardPalette.Dark
    private val picker = EmojiPicker()
    private val header = LinearLayout(context)
    private val back = label("← ABC", 14f) { dismiss() }
    private val title = label("", 14f)
    private val search = label("Search", 14f) {
        picker.toggleSearch()
        refresh()
    }
    private val delete = label("⌫", 20f) {
        if (picker.searching) {
            picker.erase()
            refresh()
        } else backspace()
    }
    private val tabs = LinearLayout(context)
    private val letters = LinearLayout(context).apply { orientation = VERTICAL }
    private val empty = label("No matching emoji", 14f)
    private val results = object : BaseAdapter() {
        override fun getCount() = picker.items.size
        override fun getItem(position: Int) = picker.items[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, recycled: View?, parent: ViewGroup): View {
            val item = getItem(position)
            val cell = recycled as? GlassButton ?: label("", 26f).apply {
                layoutParams = AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, dp(46))
                setAutoSizeTextTypeUniformWithConfiguration(16, 26, 1, TypedValue.COMPLEX_UNIT_SP)
            }
            cell.style(palette, palette.chip)
            cell.text = item.glyph
            cell.tag = item
            cell.contentDescription = item.keywords
            return cell
        }
    }
    private val emojis = GridView(context).apply {
        numColumns = GridView.AUTO_FIT
        selector = ColorDrawable(0)
        columnWidth = dp(44)
        stretchMode = GridView.STRETCH_COLUMN_WIDTH
        gravity = Gravity.CENTER
        isFocusable = false
        adapter = results
        emptyView = empty
        setOnItemClickListener { _, cell, position, _ ->
            if (this@EmojiPanel.isVisible && cell != null) {
                val emoji = cell.tag as? Emoji
                if (emoji != null && emoji == picker.items.getOrNull(position)) insert(emoji.glyph)
            }
        }
    }

    init {
        orientation = VERTICAL
        back.typeface = Typeface.DEFAULT_BOLD
        header.addView(back, LayoutParams(dp(68), LayoutParams.MATCH_PARENT))
        header.addView(title, weighted())
        header.addView(search, LayoutParams(dp(68), LayoutParams.MATCH_PARENT))
        header.addView(delete, LayoutParams(dp(48), LayoutParams.MATCH_PARENT))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, dp(46)))
        val content = FrameLayout(context)
        content.addView(emojis)
        content.addView(empty)
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        EmojiCatalog.categories.forEachIndexed { index, category ->
            val button = label(category.entries.first().glyph, 20f) {
                picker.select(index)
                refresh()
            }
            button.contentDescription = category.name
            tabs.addView(button, weighted())
        }
        addView(tabs, LayoutParams(LayoutParams.MATCH_PARENT, dp(44)))
        addView(letters, LayoutParams(LayoutParams.MATCH_PARENT, dp(108)))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Keep at least one full row of results visible on short landscape screens.
        letters.layoutParams.height = (MeasureSpec.getSize(heightMeasureSpec) - dp(92)).coerceIn(0, dp(126))
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun open(mode: KeyboardMode, colors: KeyboardPalette) {
        picker.close()
        back.text = if (mode.isAlphabetic) "← ABC" else "← ?123"
        back.contentDescription = if (mode.isAlphabetic) "Back to letters" else "Back to symbols"
        applyPalette(colors)
        refresh()
    }

    fun close() {
        picker.close()
        title.text = ""
    }

    fun applyPalette(colors: KeyboardPalette) {
        palette = colors
        header.background = colors.toolbar()
        tabs.background = colors.toolbar()
        title.setTextColor(colors.toolbarText)
        empty.setTextColor(colors.toolbarText)
        delete.style(colors, null, KeyIcon.DELETE)
        back.style(colors, null)
        back.setTextColor(colors.emphasis)
        search.style(colors, colors.chip)
        emojis.invalidateViews()
        styleTabs()
        styleLetters()
    }

    private fun refresh() {
        if (picker.searching && letters.isEmpty()) createSearchPad()
        title.text = if (picker.searching) {
            picker.query.ifEmpty { "Type to search" }
        } else EmojiCatalog.categories[picker.category].name
        search.text = if (picker.searching) "Done" else "Search"
        delete.contentDescription = if (picker.searching) "Erase search letter" else "Backspace"
        letters.visibility = if (picker.searching) VISIBLE else GONE
        tabs.visibility = if (picker.searching) GONE else VISIBLE
        if (!picker.searching) styleTabs()
        results.notifyDataSetChanged()
        emojis.setSelection(0)
    }

    private fun styleTabs() {
        for (i in 0 until tabs.childCount) {
            val tab = tabs.getChildAt(i) as GlassButton
            tab.isSelected = i == picker.category
            tab.style(palette, if (tab.isSelected) palette.accent else null)
        }
    }

    private fun createSearchPad() {
        for (row in listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")) {
            val line = LinearLayout(context)
            for (letter in row) {
                val button = label(letter.toString(), 16f) {
                    picker.type(letter)
                    refresh()
                }
                val gap = dp(1)
                line.addView(button, weighted().apply { setMargins(gap, gap, gap, gap) })
            }
            letters.addView(line, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        }
        styleLetters()
    }

    private fun styleLetters() {
        for (i in 0 until letters.childCount) {
            val row = letters.getChildAt(i) as LinearLayout
            for (j in 0 until row.childCount) {
                val key = row.getChildAt(j) as GlassButton
                key.style(palette, palette.letter)
            }
        }
    }

    private fun label(value: String, size: Float, click: (() -> Unit)? = null) = GlassButton(context).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        text = value
        if (click != null) setOnClickListener { click() }
    }

    private fun weighted() = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
}
