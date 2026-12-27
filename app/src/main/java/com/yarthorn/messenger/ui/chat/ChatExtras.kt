package com.yarthorn.messenger.ui.chat

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.data.sameDay
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.theme.Tg
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.font.FontWeight
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ============================================================ поиск в чате

@Composable
internal fun ChatSearchBar(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Ico.LEFT, t("Назад"), onClick = onClose)
        SearchField(query, onQuery, Modifier.weight(1f).focusRequester(focus), t("Поиск в чате"))
    }
}

/** Низ экрана при поиске: «3 из 12» и стрелки (вверх - к более старым). */
@Composable
internal fun SearchNavBar(position: Int?, total: Int, hasQuery: Boolean, onOlder: () -> Unit, onNewer: () -> Unit) {
    val c = Tg.colors
    val older = position != null && position < total
    val newer = position != null && position > 1
    Row(
        Modifier.fillMaxWidth().background(c.surface).navigationBarsPadding().imePadding().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                !hasQuery -> t("Введите текст для поиска")
                position == null -> t("Ничего не найдено")
                else -> t("%s из %s", position, total)
            },
            color = c.sub, fontSize = 15.sp, modifier = Modifier.weight(1f),
        )
        RoundBtn(Ico.UP, t("Раньше"), 44.dp, if (older) c.pill else c.field, if (older) c.accent else c.quiet) { if (older) onOlder() }
        RoundBtn(Ico.DOWN, t("Позже"), 44.dp, if (newer) c.pill else c.field, if (newer) c.accent else c.quiet) { if (newer) onNewer() }
    }
}

// ============================================================ отложенные сообщения

/** «сегодня в 18:30», «завтра в 9:00», «12 нояб. в 10:15». */
fun formatScheduled(at: Long): String {
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(at))
    val now = System.currentTimeMillis()
    return when {
        sameDay(at, now) -> t("сегодня в %s", time)
        sameDay(at, now + 24 * 3600_000L) -> t("завтра в %s", time)
        else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(at)) + " " + t("в %s", time)
    }
}

/** Системный выбор даты, затем времени. Время в прошлом не принимаем. */
@Composable
internal fun DateTimePicker(onDismiss: () -> Unit, onPicked: (Long) -> Unit) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val cal = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1); set(Calendar.MINUTE, 0) }
        var done = false
        var timeDialog: TimePickerDialog? = null
        val dateDialog = DatePickerDialog(
            context,
            { _, y, m, d ->
                cal.set(y, m, d)
                timeDialog = TimePickerDialog(
                    context,
                    { _, h, min ->
                        cal.set(Calendar.HOUR_OF_DAY, h)
                        cal.set(Calendar.MINUTE, min)
                        cal.set(Calendar.SECOND, 0)
                        done = true
                        if (cal.timeInMillis <= System.currentTimeMillis() + 30_000) {
                            Toast.makeText(context, t("Выберите время в будущем"), Toast.LENGTH_SHORT).show()
                            onDismiss()
                        } else {
                            onPicked(cal.timeInMillis)
                        }
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    DateFormat.is24HourFormat(context),
                ).apply {
                    setOnDismissListener { if (!done) onDismiss() }
                    show()
                }
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH),
        )
        dateDialog.datePicker.minDate = System.currentTimeMillis() - 1000
        dateDialog.setOnCancelListener { onDismiss() }
        dateDialog.show()
        onDispose {
            dateDialog.dismiss()
            timeDialog?.setOnDismissListener(null)
            timeDialog?.dismiss()
        }
    }
}

/** Список отложенных: отправить сейчас или удалить. */
@Composable
internal fun ScheduledDialog(chatId: String, onDismiss: () -> Unit) {
    val c = Tg.colors
    val list = XmppClient.scheduled.filter { it.chatId == chatId }.sortedBy { it.at }
    if (list.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    AppDialog(t("Отложенные сообщения"), onDismiss, buttons = { WideButton(t("Готово"), kind = Kind.TONAL, onClick = onDismiss) }) {
        Spacer(Modifier.height(6.dp))
        list.forEach { s ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(formatScheduled(s.at), color = c.accent, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(s.text, color = c.textPrimary, fontSize = 15.sp, maxLines = 3)
                }
                IconBtn(Ico.SEND, t("Отправить сейчас"), tint = c.accent) { XmppClient.sendScheduledNow(s.id) }
                IconBtn(Ico.TRASH, t("Удалить"), tint = c.sub) { XmppClient.cancelScheduled(s.id) }
            }
        }
    }
}

// ============================================================ меню выделения с форматированием

/**
 * Меню при выделении текста в поле ввода: «Копировать / Вырезать / Вставить / Выделить всё»
 * и форматирование: жирный, курсив, моноширинный, зачёркнутый, спойлер.
 */
internal class FormattingTextToolbar(private val view: android.view.View) : androidx.compose.ui.platform.TextToolbar {
    /** Обернуть выделение значками (*, _, `, ~, ||). Задаётся полем ввода. */
    var onFormat: (String) -> Unit = {}

    private var actionMode: android.view.ActionMode? = null
    private var rect = androidx.compose.ui.geometry.Rect.Zero
    private var onCopy: (() -> Unit)? = null
    private var onPaste: (() -> Unit)? = null
    private var onCut: (() -> Unit)? = null
    private var onSelectAll: (() -> Unit)? = null

    override var status: androidx.compose.ui.platform.TextToolbarStatus = androidx.compose.ui.platform.TextToolbarStatus.Hidden
        private set

    private val callback = object : android.view.ActionMode.Callback2() {
        override fun onCreateActionMode(mode: android.view.ActionMode, menu: android.view.Menu): Boolean {
            fill(menu)
            return true
        }

        override fun onPrepareActionMode(mode: android.view.ActionMode, menu: android.view.Menu): Boolean {
            menu.clear()
            fill(menu)
            return true
        }

        override fun onActionItemClicked(mode: android.view.ActionMode, item: android.view.MenuItem): Boolean {
            when (item.itemId) {
                1 -> onCopy?.invoke()
                2 -> onCut?.invoke()
                3 -> onPaste?.invoke()
                4 -> onSelectAll?.invoke()
                10 -> onFormat("*")
                11 -> onFormat("_")
                12 -> onFormat("`")
                13 -> onFormat("~")
                14 -> onFormat("||")
            }
            mode.finish()
            return true
        }

        override fun onDestroyActionMode(mode: android.view.ActionMode) {
            actionMode = null
            status = androidx.compose.ui.platform.TextToolbarStatus.Hidden
        }

        override fun onGetContentRect(mode: android.view.ActionMode, view: android.view.View, outRect: android.graphics.Rect) {
            outRect.set(rect.left.toInt(), rect.top.toInt(), rect.right.toInt(), rect.bottom.toInt())
        }
    }

    private fun fill(menu: android.view.Menu) {
        var order = 0
        if (onCopy != null) menu.add(0, 1, order++, t("Копировать"))
        if (onCut != null) menu.add(0, 2, order++, t("Вырезать"))
        if (onPaste != null) menu.add(0, 3, order++, t("Вставить"))
        if (onSelectAll != null) menu.add(0, 4, order++, t("Выделить всё"))
        // форматирование - только когда что-то выделено (есть «Копировать»)
        if (onCopy != null) {
            menu.add(1, 10, order++, t("Жирный"))
            menu.add(1, 11, order++, t("Курсив"))
            menu.add(1, 12, order++, t("Моноширинный"))
            menu.add(1, 13, order++, t("Зачёркнутый"))
            menu.add(1, 14, order, t("Спойлер"))
        }
    }

    override fun showMenu(
        rect: androidx.compose.ui.geometry.Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        this.rect = rect
        onCopy = onCopyRequested
        onPaste = onPasteRequested
        onCut = onCutRequested
        onSelectAll = onSelectAllRequested
        val mode = actionMode
        if (mode == null) {
            status = androidx.compose.ui.platform.TextToolbarStatus.Shown
            actionMode = view.startActionMode(callback, android.view.ActionMode.TYPE_FLOATING)
        } else {
            mode.invalidate()
            mode.invalidateContentRect()
        }
    }

    override fun hide() {
        status = androidx.compose.ui.platform.TextToolbarStatus.Hidden
        actionMode?.finish()
        actionMode = null
    }
}

/** Обернуть выделенный текст значками оформления. */
internal fun TextFieldValueWrap(value: androidx.compose.ui.text.input.TextFieldValue, mk: String): androidx.compose.ui.text.input.TextFieldValue? {
    val sel = value.selection
    if (sel.collapsed) return null
    val a = sel.min
    val b = sel.max
    val t = value.text
    // моноширинный на нескольких строках - блок кода ```…```
    val open = if (mk == "`" && t.substring(a, b).contains('\n')) "```\n" else mk
    val close = if (open == "```\n") "\n```" else mk
    return androidx.compose.ui.text.input.TextFieldValue(
        t.substring(0, a) + open + t.substring(a, b) + close + t.substring(b),
        androidx.compose.ui.text.TextRange(a + open.length, b + open.length),
    )
}
