package com.muyun.miao.core.dev

import java.util.Locale

/**
 * Python / C / C++ / C# / Kotlin 源码 UI 实时预览（v0.1.45）。
 *
 * 与 [JavaUiPreview] 相同的思路：从源码识别常见 GUI 框架的界面控件并生成自包含 HTML 界面，
 * 由内置 WebView 渲染（文件变动 500ms 自动刷新）；无界面源码显示类/函数结构与源码。
 * - Python：Tkinter / ttk、PyQt5/6 / PySide2/6、Kivy；
 * - C：GTK3、Win32（CreateWindow / MessageBox）；
 * - C++：Qt Widgets、Dear ImGui、GTK；
 * - C#：WinForms、WPF、MAUI / WinUI 风格控件构造；
 * - Kotlin：Jetpack Compose 基础控件。
 */
object CodeUiPreview {
    private data class Ctl(
        val kind: String,
        val text: String = "",
        val hint: String = "",
        val items: List<String> = emptyList(),
        val checked: Boolean = false,
    )

    val EXTENSIONS = setOf("py", "c", "h", "cpp", "cc", "cxx", "hpp", "hh", "cs", "kt")

    fun supports(fileName: String): Boolean =
        fileName.substringAfterLast('.', "").lowercase(Locale.ROOT) in EXTENSIONS

    fun render(source: String, fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val src = source.replace("\r\n", "\n")
        return when (ext) {
            "py" -> renderPython(src, fileName)
            "c", "h", "cpp", "cc", "cxx", "hpp", "hh" -> renderCFamily(src, fileName)
            "cs" -> renderCSharp(src, fileName)
            "kt" -> renderKotlin(src, fileName)
            else -> shell("代码预览", "源码结构", classCardHtml(src, fileName.substringBeforeLast('.')), src)
        }
    }

    // ============================================================
    // 通用工具
    // ============================================================

    private fun unescape(raw: String): String = raw
        .replace("\\n", "\n").replace("\\r", "").replace("\\t", "\t")
        .replace("\\\"", "\"").replace("\\'", "'").replace("\\\\", "\\")

    private fun group(regex: Regex, src: String, index: Int = 1): String =
        regex.find(src)?.groupValues?.getOrNull(index)?.let(::unescape)?.trim().orEmpty()

    private fun firstString(regex: Regex, src: String, index: Int = 1): String = group(regex, src, index)

    private fun firstQuoted(raw: String): String =
        Regex("""(?:@|[$])?"((?:\\.|[^"\\])*)"""").find(raw)?.groupValues?.getOrNull(1)?.let(::unescape).orEmpty()
            .ifBlank { Regex("""'(?:\\.|[^'\\])*'""").find(raw)?.value?.trim('\'')?.let(::unescape).orEmpty() }

    private fun listStrings(raw: String): List<String> =
        Regex("""["']([^"']+)["']""").findAll(raw).map { unescape(it.groupValues[1]) }.toList()

    private fun esc(raw: String): String = raw
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    // ============================================================
    // Python
    // ============================================================

    private fun renderPython(src: String, fileName: String): String {
        val tk = Regex("""\b(tkinter|Tk\s*\(|ttk\.|from\s+tkinter)""").containsMatchIn(src)
        val qt = Regex("""\b(PyQt[56]|PySide[26]|QApplication|QMainWindow|QWidget|QPushButton|QLabel)\b""").containsMatchIn(src)
        val kivy = Regex("""\b(kivy|Builder\.load_string|App\s*\()""").containsMatchIn(src)
        return when {
            tk -> renderTkinter(src, fileName)
            qt -> renderPyQt(src, fileName)
            kivy -> renderKivy(src, fileName)
            else -> overviewFrame(src, fileName, "Python", pythonSymbols(src))
        }
    }

    private fun renderTkinter(src: String, fileName: String): String {
        val title = firstString(Regex("""\.title\s*\(\s*["']([^"']*)["']"""), src).ifBlank { "Python 窗口" }
        val ctls = mutableListOf<Ctl>()
        val widgetRe = Regex(
            """(?:tk\.|ttk\.)?(Label|Button|Entry|Text|Checkbutton|Radiobutton|Scale|Listbox|Canvas|Frame|LabelFrame|Combobox|Progressbar|Treeview|Spinbox|Message)\s*\(([^)]*)\)""",
            RegexOption.DOT_MATCHES_ALL,
        )
        val varText = HashMap<String, String>()
        Regex("""(\w+)\.(?:config|configure)\s*\([^)]*text\s*=\s*["']([^"']*)["']""").findAll(src).forEach {
            varText[it.groupValues[1]] = it.groupValues[2]
        }
        Regex("""(?:tk\.|ttk\.)?(Label|Button|Checkbutton|Radiobutton|LabelFrame|Message)\s*\(([^)]*)\)""")
            .findAll(src).forEach { m ->
                val args = m.groupValues[2]
                val before = src.substring(0, m.range.first)
                val assign = Regex("""(\w+)\s*=\s*$""").find(before)?.groupValues?.getOrNull(1)
                val txt = firstString(Regex("""text\s*=\s*["']([^"']*)["']"""), args)
                    .ifBlank { Regex("""^\s*[^,()]+,\s*["']([^"']*)["']""").find(args)?.groupValues?.getOrNull(1).orEmpty() }
                if (assign != null && txt.isNotBlank()) varText[assign] = txt
            }
        widgetRe.findAll(src).forEach { m ->
            val typ = m.groupValues[1].lowercase(Locale.ROOT)
            val args = m.groupValues[2]
            val before = src.substring(0, m.range.first)
            val assign = Regex("""(\w+)\s*=\s*$""").find(before)?.groupValues?.getOrNull(1).orEmpty()
            val text = firstString(Regex("""text\s*=\s*["']([^"']*)["']"""), args)
                .ifBlank { varText[assign].orEmpty() }
                .ifBlank {
                    Regex("""^\s*[^,()]+,\s*["']([^"']*)["']""").find(args)?.groupValues?.getOrNull(1).orEmpty()
                }
            val hint = firstString(Regex("""(?:placeholder|hint)\s*=\s*["']([^"']*)["']"""), args)
            val values = if (args.contains("values", true)) listStrings(args.substringAfter("values")) else emptyList()
            when (typ) {
                "label", "message", "labelframe" -> ctls += Ctl("label", text.ifBlank { "标签" })
                "button" -> ctls += Ctl("button", text.ifBlank { "按钮" })
                "entry", "spinbox" -> ctls += Ctl("input", hint = hint.ifBlank { "输入框" })
                "text" -> ctls += Ctl("textarea", hint = "多行文本")
                "checkbutton" -> ctls += Ctl("checkbox", text.ifBlank { "复选项" })
                "radiobutton" -> ctls += Ctl("radio", text.ifBlank { "单选项" })
                "scale" -> ctls += Ctl("slider")
                "listbox", "treeview" -> ctls += Ctl("list", items = values)
                "combobox" -> ctls += Ctl("combo", text = values.firstOrNull().orEmpty(), items = values)
                "progressbar" -> ctls += Ctl("progress")
                "canvas" -> ctls += Ctl("image", text = "画布 Canvas")
                else -> Unit
            }
        }
        Regex("""add_(?:command|cascade)\s*\([^)]*label\s*=\s*["']([^"']*)["']""").findAll(src).forEach {
            ctls += Ctl("menu", it.groupValues[1])
        }
        if (ctls.isNotEmpty()) return desktopFrame(title, ctls, "Python · Tkinter", src)
        val msg = Regex("""messagebox\.(?:showinfo|showwarning|showerror|askyesno|askokcancel)\s*\([^,]*,\s*["']([^"']*)["']\s*,\s*["']([^"']*)["']""")
            .find(src)
        if (msg != null) {
            val box = listOf(Ctl("label", msg.groupValues[2]), Ctl("button", "确定"))
            return desktopFrame(msg.groupValues[1].ifBlank { "提示" }, box, "Python · Tkinter 对话框", src)
        }
        return overviewFrame(src, fileName, "Python", pythonSymbols(src))
    }

    private fun renderPyQt(src: String, fileName: String): String {
        val title = firstString(Regex("""setWindowTitle\s*\(\s*["']([^"']*)["']"""), src).ifBlank { "Qt 窗口" }
        val varTypes = HashMap<String, String>()
        val ctls = mutableListOf<Ctl>()
        val decl = Regex(
            """(\w+)\s*=\s*(?:QtWidgets\.|QtGui\.|QWidgets\.)?(QPushButton|QLabel|QLineEdit|QTextEdit|QPlainTextEdit|QCheckBox|QRadioButton|QComboBox|QProgressBar|QSlider|QSpinBox|QListWidget|QTableWidget|QTabWidget|QTextBrowser|QGroupBox|QCommandLinkButton|QToolButton)\s*\(([^)]*)\)""",
            RegexOption.DOT_MATCHES_ALL,
        )
        decl.findAll(src).forEach { m ->
            val name = m.groupValues[1]
            val type = m.groupValues[2]
            val args = m.groupValues[3]
            varTypes[name] = type
            val setText = firstString(Regex("""$name\.setText\s*\(\s*["']([^"']*)["']"""), src)
            val setPlaceholder = firstString(Regex("""$name\.setPlaceholderText\s*\(\s*["']([^"']*)["']"""), src)
            val ctorText = firstQuoted(args)
            val text = setText.ifBlank { ctorText }
            val items = Regex("""$name\.addItem\s*\(\s*["']([^"']*)["']""").findAll(src)
                .map { it.groupValues[1] }.toList()
            val kind = when (type) {
                "QPushButton", "QCommandLinkButton", "QToolButton" -> "button"
                "QLabel", "QGroupBox" -> "label"
                "QLineEdit", "QSpinBox" -> "input"
                "QTextEdit", "QPlainTextEdit", "QTextBrowser" -> "textarea"
                "QCheckBox" -> "checkbox"
                "QRadioButton" -> "radio"
                "QComboBox" -> "combo"
                "QProgressBar" -> "progress"
                "QSlider" -> "slider"
                "QListWidget", "QTableWidget", "QTabWidget" -> "list"
                else -> "label"
            }
            ctls += when (kind) {
                "input", "textarea" -> Ctl(kind, text = text, hint = setPlaceholder.ifBlank { if (kind == "input") "输入框" else "多行文本" })
                "combo" -> Ctl(kind, text = text.ifBlank { items.firstOrNull().orEmpty() }, items = items)
                "list" -> Ctl(kind, items = items)
                else -> Ctl(kind, text = text.ifBlank { defaultLabel(type) })
            }
        }
        if (ctls.isEmpty()) return overviewFrame(src, fileName, "Python", pythonSymbols(src))
        return desktopFrame(title, ctls, "Python · PyQt / PySide", src)
    }

    private fun renderKivy(src: String, fileName: String): String {
        val title = firstString(Regex("""\btitle\s*=\s*["']([^"']*)["']"""), src).ifBlank { "Kivy 窗口" }
        val ctls = mutableListOf<Ctl>()
        val re = Regex("""(Button|Label|TextInput|CheckBox|Switch|Slider|ProgressBar|Spinner|Image)\s*\(([^)]*)\)""")
        re.findAll(src).forEach { m ->
            val typ = m.groupValues[1].lowercase(Locale.ROOT)
            val args = m.groupValues[2]
            val text = firstString(Regex("""text\s*=\s*["']([^"']*)["']"""), args)
            val hint = firstString(Regex("""hint_text\s*=\s*["']([^"']*)["']"""), args)
            val values = if (args.contains("values", true)) listStrings(args.substringAfter("values")) else emptyList()
            ctls += when (typ) {
                "button" -> Ctl("button", text.ifBlank { "按钮" })
                "label" -> Ctl("label", text.ifBlank { "标签" })
                "textinput" -> Ctl("input", hint = hint.ifBlank { "输入框" })
                "checkbox" -> Ctl("checkbox", text.ifBlank { "复选项" })
                "switch" -> Ctl("switch", text.ifBlank { "开关" })
                "slider" -> Ctl("slider")
                "progressbar" -> Ctl("progress")
                "spinner" -> Ctl("combo", items = values)
                "image" -> Ctl("image", text = "图片")
                else -> Ctl("label", text.ifBlank { typ })
            }
        }
        if (ctls.isEmpty()) return overviewFrame(src, fileName, "Python", pythonSymbols(src))
        return desktopFrame(title, ctls, "Python · Kivy", src)
    }

    // ============================================================
    // C / C++
    // ============================================================

    private fun renderCFamily(src: String, fileName: String): String {
        // 1) GTK (C / C++)
        if (Regex("""\bgtk_|GtkWidget|GtkButton|GtkWindow""").containsMatchIn(src)) {
            val title = firstString(Regex("""gtk_window_set_title\s*\([^,]+,\s*["']([^"']*)["']"""), src).ifBlank { "GTK 窗口" }
            val comboItems = Regex("""gtk_combo_box_text_append_text\s*\([^,]+,\s*["']([^"']*)["']""").findAll(src)
                .map { it.groupValues[1] }.toList()
            val hits = mutableListOf<Pair<Int, Ctl>>()
            Regex("""gtk_(button_new_with_label|label_new|check_button_new_with_label|toggle_button_new_with_label|radio_button_new_with_label|menu_item_new_with_label)\s*\(\s*["']([^"']*)["']""")
                .findAll(src).forEach { m ->
                    val kind = when (m.groupValues[1].lowercase(Locale.ROOT)) {
                        "button_new_with_label", "toggle_button_new_with_label" -> "button"
                        "check_button_new_with_label" -> "checkbox"
                        "radio_button_new_with_label" -> "radio"
                        "menu_item_new_with_label" -> "menu"
                        else -> "label"
                    }
                    hits += m.range.first to Ctl(kind, m.groupValues[2])
                }
            Regex("""gtk_(entry_new|text_view_new|progress_bar_new|spin_button_new|slider_new|scale_new|combo_box_text_new)\s*\(""")
                .findAll(src).forEach { m ->
                    val kind = when (m.groupValues[1].lowercase(Locale.ROOT)) {
                        "entry_new", "spin_button_new" -> "input"
                        "text_view_new" -> "textarea"
                        "progress_bar_new" -> "progress"
                        "slider_new", "scale_new" -> "slider"
                        "combo_box_text_new" -> "combo"
                        else -> "label"
                    }
                    hits += m.range.first to Ctl(kind, hint = if (kind == "input") "输入框" else "")
                }
            val placeholder = firstString(Regex("""gtk_entry_set_placeholder_text\s*\([^,]+,\s*["']([^"']*)["']"""), src)
            var firstComboDone = false
            val ctls = hits.sortedBy { it.first }.map { (_, c) ->
                when (c.kind) {
                    "combo" -> if (!firstComboDone) {
                        firstComboDone = true
                        c.copy(items = comboItems)
                    } else c.copy(items = comboItems)
                    "input" -> if (c.hint.isBlank()) c.copy(hint = placeholder.ifBlank { "输入框" }) else c
                    else -> c
                }
            }
            if (ctls.isNotEmpty()) return desktopFrame(title, ctls, "C / C++ · GTK", src)
        }

        // 2) Win32 (C / C++)
        val msgBox = Regex("""MessageBox[AW]?\s*\(\s*[^,]*,\s*(?:TEXT\s*\(\s*)?"([^"]*)"[^,]*,\s*(?:TEXT\s*\(\s*)?"([^"]*)"""")
            .find(src)
        if (msgBox != null) {
            val ctls = listOf(Ctl("label", msgBox.groupValues[1]), Ctl("button", "确定"))
            return desktopFrame(msgBox.groupValues[2].ifBlank { "提示" }, ctls, "C · Win32 对话框", src)
        }
        if (Regex("""CreateWindow(?:Ex)?[AW]?\s*\(""").containsMatchIn(src)) {
            val ctls = mutableListOf<Ctl>()
            var title = ""
            Regex("""CreateWindow(?:Ex)?[AW]?\s*\((.*?)\)\s*;""", RegexOption.DOT_MATCHES_ALL).findAll(src).forEach { m ->
                val body = m.groupValues[1]
                val cls = Regex(""""(BUTTON|EDIT|STATIC|COMBOBOX|LISTBOX)"""").find(body)?.groupValues?.get(1) ?: return@forEach
                val strings = Regex(""""([^"]*)"""").findAll(body).map { it.groupValues[1] }.toList()
                val text = strings.lastOrNull { it != cls && it.isNotBlank() }.orEmpty()
                if (title.isBlank() && cls == "STATIC" && text.isNotBlank()) title = text
                ctls += when (cls) {
                    "BUTTON" -> Ctl("button", text.ifBlank { "按钮" })
                    "EDIT" -> Ctl("input", hint = text.ifBlank { "输入框" })
                    "STATIC" -> Ctl("label", text.ifBlank { "文本" })
                    "COMBOBOX" -> Ctl("combo", text = text.ifBlank { "下拉选择" })
                    "LISTBOX" -> Ctl("list")
                    else -> Ctl("label", text)
                }
            }
            if (ctls.isNotEmpty()) return desktopFrame(title.ifBlank { "Win32 窗口" }, ctls, "C · Win32", src)
        }

        // 3) Qt (C++)
        if (Regex("""#include\s*<Q|QApplication|QMainWindow|QWidget|QPushButton|QLabel""").containsMatchIn(src)) {
            val title = firstString(Regex("""setWindowTitle\s*\(\s*(?:QString\s*\(\s*)?["']([^"']*)["']"""), src).ifBlank { "Qt 窗口" }
            val ctls = mutableListOf<Ctl>()
            val decl = Regex("""(\w+)\s*=\s*new\s+(QPushButton|QLabel|QLineEdit|QTextEdit|QPlainTextEdit|QComboBox|QCheckBox|QRadioButton|QProgressBar|QSlider|QSpinBox|QListWidget|QTableWidget|QTabWidget|QGroupBox|QCommandLinkButton|QToolButton)\s*\(""")
            decl.findAll(src).forEach { m ->
                val name = m.groupValues[1]
                val type = m.groupValues[2]
                val after = src.substring(m.range.last.coerceAtMost(src.length), (m.range.last + 220).coerceAtMost(src.length))
                val ctorText = firstQuoted(after.substringBefore(';'))
                val setText = firstString(Regex("""$name\s*(?:->|\.)setText\s*\(\s*(?:QString\s*\(\s*)?["']([^"']*)["']"""), src)
                val placeholder = firstString(Regex("""$name\s*(?:->|\.)setPlaceholderText\s*\(\s*["']([^"']*)["']"""), src)
                val items = Regex("""$name\s*(?:->|\.)addItem\s*\(\s*["']([^"']*)["']""").findAll(src).map { it.groupValues[1] }.toList()
                val text = setText.ifBlank { ctorText }
                val kind = when (type) {
                    "QPushButton", "QCommandLinkButton", "QToolButton" -> "button"
                    "QLabel", "QGroupBox" -> "label"
                    "QLineEdit", "QSpinBox" -> "input"
                    "QTextEdit", "QPlainTextEdit" -> "textarea"
                    "QCheckBox" -> "checkbox"
                    "QRadioButton" -> "radio"
                    "QComboBox" -> "combo"
                    "QProgressBar" -> "progress"
                    "QSlider" -> "slider"
                    "QListWidget", "QTableWidget", "QTabWidget" -> "list"
                    else -> "label"
                }
                ctls += when (kind) {
                    "input", "textarea" -> Ctl(kind, text = text, hint = placeholder.ifBlank { if (kind == "input") "输入框" else "多行文本" })
                    "combo" -> Ctl(kind, text = text.ifBlank { items.firstOrNull().orEmpty() }, items = items)
                    "list" -> Ctl(kind, items = items)
                    else -> Ctl(kind, text = text.ifBlank { defaultLabel(type) })
                }
            }
            if (ctls.isNotEmpty()) return desktopFrame(title, ctls, "C++ · Qt", src)
        }

        // 4) Dear ImGui (C++)
        if (Regex("""ImGui::""").containsMatchIn(src)) {
            val title = firstString(Regex("""ImGui::Begin\s*\(\s*["']([^"']*)["']"""), src).ifBlank { "ImGui 窗口" }
            val hits = mutableListOf<Pair<Int, Ctl>>()
            Regex("""ImGui::(TextWrapped|Text|Button|SmallButton|BeginMenu|MenuItem)\s*\(\s*["']([^"']*)["']""")
                .findAll(src).forEach { m ->
                    val kind = when (m.groupValues[1]) {
                        "Button", "SmallButton" -> "button"
                        "BeginMenu", "MenuItem" -> "menu"
                        else -> "label"
                    }
                    hits += m.range.first to Ctl(kind, m.groupValues[2])
                }
            Regex("""ImGui::(InputText|InputFloat|InputInt|SliderFloat|SliderInt|Checkbox|Combo)\s*\(\s*["']([^"']*)["']""")
                .findAll(src).forEach { m ->
                    val kind = when (m.groupValues[1]) {
                        "Checkbox" -> "checkbox"
                        "SliderFloat", "SliderInt" -> "slider"
                        "Combo" -> "combo"
                        else -> "input"
                    }
                    hits += m.range.first to Ctl(kind, m.groupValues[2], hint = "输入")
                }
            Regex("""ImGui::ProgressBar\s*\(""").findAll(src).forEach { m ->
                hits += m.range.first to Ctl("progress")
            }
            if (hits.isNotEmpty()) return imguiFrame(title, hits.sortedBy { it.first }.map { it.second }, src)
        }

        // 5) 无界面：结构预览
        return overviewFrame(src, fileName, "C / C++", cFamilySymbols(src))
    }

    // ============================================================
    // C#
    // ============================================================

    private fun renderCSharp(src: String, fileName: String): String {
        val known = setOf(
            "Button", "Label", "LinkLabel", "TextBox", "RichTextBox", "MaskedTextBox", "CheckBox", "RadioButton",
            "ComboBox", "ProgressBar", "Slider", "TrackBar", "ListBox", "ListView", "DataGridView", "PictureBox",
            "TextBlock", "Entry", "Editor", "Switch", "Picker", "NumericUpDown", "TabControl", "TabItem",
            "Form", "Window", "ContentPage", "Page", "GroupBox", "Panel", "StackPanel", "WrapPanel",
        )
        val ctls = mutableListOf<Ctl>()
        val varTitles = HashMap<String, String>()
        val textAssign = HashMap<String, String>()
        Regex("""(\w+)\.(?:Text|Content|Title)\s*=\s*@?"((?:\\.|[^"\\])*)"""").findAll(src).forEach {
            textAssign[it.groupValues[1]] = unescape(it.groupValues[2])
        }
        Regex("""(\w+)\.PlaceholderText\s*=\s*@?"((?:\\.|[^"\\])*)"""").findAll(src).forEach {
            textAssign["${it.groupValues[1]}#hint"] = unescape(it.groupValues[2])
        }
        val itemsByVar = HashMap<String, MutableList<String>>()
        Regex("""(\w+)\.Items\.Add\s*\(\s*@?"((?:\\.|[^"\\])*)"""").findAll(src).forEach {
            itemsByVar.getOrPut(it.groupValues[1]) { mutableListOf() } += unescape(it.groupValues[2])
        }
        val decl = Regex(
            """(?:(\w+)\s*=\s*)?new\s+([A-Za-z_][\w.]*)\s*(?:\(([^)]*)\))?\s*(\{[^{}]*\})?""",
        )
        decl.findAll(src).forEach { m ->
            val rawType = m.groupValues[2].substringAfterLast('.')
            if (rawType !in known) return@forEach
            val variable = m.groupValues[1].ifBlank {
                val before = src.substring(0, m.range.first)
                Regex("""(\w+)\s*=\s*$""").find(before)?.groupValues?.getOrNull(1).orEmpty()
            }
            val ctorArgs = m.groupValues[3]
            val initBlock = m.groupValues[4]
            val propText = Regex("""(?:Text|Content|Title|Header)\s*=\s*@?"((?:\\.|[^"\\])*)"""").find(initBlock)
                ?.groupValues?.getOrNull(1)?.let(::unescape).orEmpty()
            val propHint = Regex("""PlaceholderText\s*=\s*@?"((?:\\.|[^"\\])*)"""").find(initBlock)
                ?.groupValues?.getOrNull(1)?.let(::unescape).orEmpty()
            val checked = Regex("""Checked\s*=\s*true""").containsMatchIn(initBlock)
            val varText = if (variable.isNotBlank()) textAssign[variable].orEmpty() else ""
            val varHint = if (variable.isNotBlank()) textAssign["$variable#hint"].orEmpty() else ""
            val text = propText.ifBlank { varText }.ifBlank { firstQuoted(ctorArgs) }
            val hint = propHint.ifBlank { varHint }
            if (rawType in setOf("Form", "Window", "ContentPage", "Page")) {
                if (variable.isNotBlank() && text.isNotBlank()) varTitles[variable] = text
                return@forEach
            }
            if (rawType in setOf("GroupBox", "Panel", "StackPanel", "WrapPanel")) return@forEach
            val items = itemsByVar[variable].orEmpty()
            val kind = when (rawType) {
                "Button" -> "button"
                "Label", "LinkLabel", "TextBlock" -> "label"
                "TextBox", "MaskedTextBox", "Entry", "NumericUpDown" -> "input"
                "RichTextBox", "Editor" -> "textarea"
                "CheckBox", "Switch" -> "checkbox"
                "RadioButton" -> "radio"
                "ComboBox", "Picker" -> "combo"
                "ProgressBar" -> "progress"
                "Slider", "TrackBar" -> "slider"
                "ListBox", "ListView", "DataGridView" -> "list"
                "PictureBox" -> "image"
                "TabControl", "TabItem" -> "label"
                else -> "label"
            }
            ctls += when (kind) {
                "input", "textarea" -> Ctl(kind, text = text, hint = hint.ifBlank { if (kind == "input") "输入框" else "多行文本" })
                "combo" -> Ctl(kind, text = text.ifBlank { items.firstOrNull().orEmpty() }, items = items)
                "list" -> Ctl(kind, items = items)
                "checkbox" -> Ctl(kind, text = text.ifBlank { "复选项" }, checked = checked)
                "image" -> Ctl("image", text = "图片")
                else -> Ctl(kind, text = text.ifBlank { defaultLabel(rawType) })
            }
        }
        if (ctls.isEmpty()) {
            val fallbackText = firstString(Regex("""this\.Text\s*=\s*@?"([^"]*)""""), src)
            if (fallbackText.isBlank() && !src.contains("Console.")) {
                return overviewFrame(src, fileName, "C#", cSharpSymbols(src))
            }
            return overviewFrame(src, fileName, "C#", cSharpSymbols(src))
        }
        val title = varTitles.values.firstOrNull { it.isNotBlank() }
            ?: firstString(Regex("""this\.Text\s*=\s*@?"([^"]*)""""), src)
            ?: firstString(Regex("""this\.Title\s*=\s*@?"([^"]*)""""), src)
        val framework = when {
            Regex("""System\.Windows\.Forms|new\s+(?:Form|Button|TextBox)\b""").containsMatchIn(src) -> "C# · WinForms"
            Regex("""System\.Windows|new\s+(?:TextBlock|Window)\b""").containsMatchIn(src) -> "C# · WPF"
            Regex("""Microsoft\.Maui|new\s+(?:ContentPage|Entry|Editor)\b""").containsMatchIn(src) -> "C# · MAUI"
            else -> "C# 界面"
        }
        return desktopFrame(title.ifBlank { "C# 窗口" }, ctls, framework, src)
    }

    // ============================================================
    // Kotlin (Jetpack Compose)
    // ============================================================

    private fun renderKotlin(src: String, fileName: String): String {
        if (!Regex("""@Composable|Button\s*\(|OutlinedTextField|Scaffold|LazyColumn|Text\s*\(""").containsMatchIn(src)) {
            return overviewFrame(src, fileName, "Kotlin", kotlinSymbols(src))
        }
        val title = firstString(
            Regex("""(?:TopAppBar|CenterAlignedTopAppBar)\s*\([^)]*?title\s*=\s*\{[^}]*?Text\s*\(\s*(?:text\s*=\s*)?"([^"]*)""""),
            src,
        )
        val hits = mutableListOf<Pair<Int, Ctl>>()
        val usedRanges = mutableListOf<IntRange>()
        Regex("""(Button|OutlinedButton|TextButton|FilledTonalButton|ElevatedButton)\s*\([^)]*\)\s*\{[^{}]*?Text\s*\(\s*(?:text\s*=\s*)?"([^"]*)"""")
            .findAll(src).forEach { m ->
                hits += m.range.first to Ctl("button", m.groupValues[2])
                usedRanges += m.range
            }
        Regex("""(?:OutlinedTextField|TextField)\s*\(([^)]*)\)""", RegexOption.DOT_MATCHES_ALL).findAll(src).forEach { m ->
            val args = m.groupValues[1]
            val label = firstString(Regex("""(?:label|placeholder)\s*=\s*\{[^}]*?Text\s*\(\s*(?:text\s*=\s*)?"([^"]*)""""), args)
            val value = firstString(Regex("""value\s*=\s*"([^"]*)""""), args)
            hits += m.range.first to Ctl("input", text = value, hint = label.ifBlank { "输入框" })
            usedRanges += m.range
        }
        Regex("""(?:Checkbox|Switch)\s*\(([^)]*)\)""").findAll(src).forEach { m ->
            val kind = if (m.value.startsWith("Switch")) "switch" else "checkbox"
            val checked = m.groupValues[1].contains("checked = true")
            hits += m.range.first to Ctl(kind, text = if (kind == "switch") "开关" else "复选项", checked = checked)
            usedRanges += m.range
        }
        Regex("""Slider\s*\(""").findAll(src).forEach { m -> hits += m.range.first to Ctl("slider") }
        Regex("""(?:LinearProgressIndicator|CircularProgressIndicator)\s*\(""").findAll(src).forEach { m -> hits += m.range.first to Ctl("progress") }
        Regex("""LazyColumn\s*\(""").findAll(src).forEach { m -> hits += m.range.first to Ctl("list") }
        Regex("""Text\s*\(\s*(?:text\s*=\s*)?"([^"]*)"""").findAll(src).forEach { m ->
            if (usedRanges.any { m.range.first in it }) return@forEach
            val ctx = src.substring(m.range.first.coerceAtLeast(0), (m.range.first + 120).coerceAtMost(src.length))
            if (ctx.contains("TopAppBar") || ctx.contains("title =")) return@forEach
            hits += m.range.first to Ctl("label", m.groupValues[1])
        }
        if (hits.isEmpty()) return overviewFrame(src, fileName, "Kotlin", kotlinSymbols(src))
        val body = buildString {
            append("<div class=\"phone\"><div class=\"statusbar\"><span>9:41</span><span>5G  100%</span></div><div class=\"screen\">")
            if (title.isNotBlank()) append("<div class=\"topbar\">${esc(title)}</div>")
            append("<div class=\"box\" style=\"display:flex;flex-direction:column;gap:8px;\">")
            append(controlsHtml(hits.sortedBy { it.first }.map { it.second }))
            append("</div></div></div>")
        }
        return shell(title.ifBlank { "Compose 界面" }, "Kotlin · Jetpack Compose（实时预览）", body, src)
    }

    // ============================================================
    // 兜底：结构预览
    // ============================================================

    private fun pythonSymbols(src: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        Regex("""(?m)^\s*class\s+(\w+)\s*(?:\(([^)]*)\))?\s*:""").findAll(src).forEach {
            out += "class ${it.groupValues[1]}" to "类"
        }
        Regex("""(?m)^\s*(?:async\s+)?def\s+(\w+)\s*\(([^)]*)\)""").findAll(src).forEach {
            out += "${it.groupValues[1]}(${it.groupValues[2].take(24)})" to "函数"
        }
        return out.take(36)
    }

    private fun cFamilySymbols(src: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        Regex("""\b(?:class|struct|enum)\s+(\w+)""").findAll(src).forEach { out += it.groupValues[1] to "类型" }
        Regex("""(?m)^[ \t]*(?:[\w:<>,*& ]+?)\s+(\w+)\s*\(([^;{}()]*)\)\s*\{""").findAll(src).forEach { m ->
            val name = m.groupValues[1]
            if (name !in setOf("if", "for", "while", "switch", "catch", "return", "sizeof")) {
                out += "${name}(${m.groupValues[2].take(24)})" to "函数"
            }
        }
        return out.distinctBy { it.first }.take(36)
    }

    private fun cSharpSymbols(src: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        Regex("""\b(?:class|record|struct|interface|enum)\s+(\w+)""").findAll(src).forEach { out += it.groupValues[1] to "类型" }
        Regex("""(?:public|private|protected|internal)\s+(?:static\s+|async\s+|virtual\s+|override\s+)*(?:[\w<>\[\],?.]+\s+)?(\w+)\s*\(([^)]*)\)\s*\{""")
            .findAll(src).forEach { m ->
                if (m.groupValues[1] !in setOf("if", "for", "foreach", "while", "switch", "catch", "using", "lock")) {
                    out += "${m.groupValues[1]}(${m.groupValues[2].take(24)})" to "方法"
                }
            }
        return out.distinctBy { it.first }.take(36)
    }

    private fun kotlinSymbols(src: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        Regex("""\b(?:class|object|interface|data\s+class)\s+(\w+)""").findAll(src).forEach { out += it.groupValues[1] to "类型" }
        Regex("""\bfun\s+(\w+)\s*\(([^)]*)\)""").findAll(src).forEach { out += "${it.groupValues[1]}(${it.groupValues[2].take(24)})" to "函数" }
        return out.distinctBy { it.first }.take(36)
    }

    private fun overviewFrame(src: String, fileName: String, lang: String, symbols: List<Pair<String, String>>): String {
        val name = fileName.substringBeforeLast('.')
        val body = buildString {
            append("<div class=\"classCard\"><span class=\"badge\">$lang · 无界面组件</span>")
            append("<div class=\"className\">${esc(name)}</div>")
            if (symbols.isNotEmpty()) {
                append("<div class=\"sectionTitle\">结构（${symbols.size}）</div><div class=\"chips\">")
                symbols.forEach { (s, _) -> append("<span class=\"chip\">${esc(s)}</span>") }
                append("</div>")
            }
            val literals = Regex("""["']((?:\\.|[^"'\\]){2,80})["']""").findAll(src)
                .map { unescape(it.groupValues[1]) }.filter { it.isNotBlank() && !it.contains('\n') }.distinct().take(8).toList()
            if (literals.isNotEmpty()) {
                append("<div class=\"sectionTitle\">关键文案 / 常量</div>")
                literals.forEach { append("<div class=\"literal\">${esc(it)}</div>") }
            }
            append("<div class=\"note\">未检测到 GUI 控件（${esc(lang)} 控制台/工具类），已展示结构预览；完整源码见下方。</div></div>")
        }
        return shell(name, "$lang · 类/函数结构预览", body, src)
    }

    private fun classCardHtml(src: String, name: String): String = buildString {
        append("<div class=\"classCard\"><span class=\"badge\">源码</span>")
        append("<div class=\"className\">${esc(name)}</div>")
        append("<div class=\"note\">${esc(src.lines().take(12).joinToString("\n").take(420))}</div></div>")
    }

    // ============================================================
    // HTML 控件与外壳
    // ============================================================

    private fun defaultLabel(type: String): String = when (type) {
        "QPushButton", "Button", "QCommandLinkButton", "QToolButton" -> "按钮"
        "QLabel", "Label", "QGroupBox", "GroupBox" -> "标签"
        "QLineEdit", "TextBox" -> "输入框"
        "QTextEdit", "QPlainTextEdit", "RichTextBox" -> "多行文本"
        "QComboBox", "ComboBox" -> "下拉选择"
        "QCheckBox", "CheckBox" -> "复选项"
        "QRadioButton", "RadioButton" -> "单选项"
        "QProgressBar", "ProgressBar" -> "进度"
        "QListWidget", "QTableWidget", "ListBox", "DataGridView" -> "列表"
        else -> type
    }

    private fun controlsHtml(ctls: List<Ctl>): String = buildString {
        ctls.forEach { c ->
            val t = esc(c.text)
            when (c.kind) {
                "label" -> append("<div class=\"tv\">${t.ifBlank { "文本" }}</div>")
                "button" -> append("<div class=\"btn\">${t.ifBlank { "按钮" }}</div>")
                "input" -> append("<div class=\"input\">${t.ifBlank { c.hint.ifBlank { "请输入…" } }}</div>")
                "textarea" -> append("<div class=\"textarea\">${t.ifBlank { c.hint.ifBlank { "多行文本区域" } }}</div>")
                "checkbox" -> append("<div class=\"switchRow\"><span>${t.ifBlank { "复选项" }}</span><span class=\"cb ${if (c.checked) "on" else ""}\"></span></div>")
                "switch" -> append("<div class=\"switchRow\"><span>${t.ifBlank { "开关" }}</span><span class=\"switch ${if (c.checked) "on" else ""}\"></span></div>")
                "radio" -> append("<div class=\"switchRow\"><span>${t.ifBlank { "单选项" }}</span><span class=\"radio ${if (c.checked) "on" else ""}\"></span></div>")
                "combo" -> append("<div class=\"input combo\"><span>${esc(c.items.firstOrNull().orEmpty().ifBlank { c.text.ifBlank { "请选择…" } })}</span><span class=\"arrow\">▾</span></div>")
                "progress" -> append("<div class=\"progress\"><div class=\"bar\" style=\"width:62%\"></div></div>")
                "slider" -> append("<div class=\"slider\"><div class=\"track\"><div class=\"thumb\"></div></div></div>")
                "list" -> {
                    append("<div class=\"listBox\">")
                    val rows = c.items.ifEmpty { listOf("", "", "") }
                    rows.take(5).forEachIndexed { index, item ->
                        append("<div class=\"listRow\"><div class=\"avatar\">${index + 1}</div><div class=\"grow\">")
                        if (item.isNotBlank()) append("<div class=\"rowText\">${esc(item)}</div>")
                        else append("<div class=\"line w70\"></div><div class=\"line w45\"></div>")
                        append("</div></div>")
                    }
                    append("</div>")
                }
                "image" -> append("<div class=\"img\">${t.ifBlank { "图片" }}</div>")
                "menu" -> append("<div class=\"menuItem\">${t}</div>")
                else -> append("<div class=\"tv\">${t}</div>")
            }
        }
    }

    private fun desktopFrame(title: String, ctls: List<Ctl>, framework: String, source: String): String {
        val body = buildString {
            append("<div class=\"desktop\"><div class=\"win\"><div class=\"winbar\">")
            append("<span class=\"dot r\"></span><span class=\"dot y\"></span><span class=\"dot g\"></span>")
            append("<span class=\"wintitle\">${esc(title)}</span></div><div class=\"winbody\">")
            append(controlsHtml(ctls))
            append("</div></div></div>")
        }
        return shell(title, "$framework（实时预览）", body, source)
    }

    private fun imguiFrame(title: String, ctls: List<Ctl>, source: String): String {
        val body = buildString {
            append("<div class=\"imgui\"><div class=\"imgui-bar\"><span>${esc(title)}</span><span class=\"x\">×</span></div>")
            append("<div class=\"imgui-body\">")
            append(controlsHtml(ctls))
            append("</div></div>")
        }
        return shell(title, "C++ · Dear ImGui（实时预览）", body, source)
    }

    private fun shell(title: String, subtitle: String, bodyHtml: String, source: String): String {
        val safeSource = esc(source)
        val lines = source.lines().size
        return """
<!DOCTYPE html>
<html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
<style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
body{margin:0;padding:16px 14px 22px;background:#F2F4F8;color:#1F2430;font-family:-apple-system,"HarmonyOS Sans SC","Noto Sans SC","Segoe UI",Roboto,sans-serif;}
.head{display:flex;align-items:center;gap:8px;margin:0 auto 12px;max-width:520px;}
.badge{display:inline-block;padding:3px 8px;border-radius:999px;background:rgba(79,107,237,.14);color:#4F6BED;font-size:11px;font-weight:700;}
.headTitle{font-size:14px;font-weight:700;color:#1F2430;}
.sub{font-size:11px;color:#7A8294;margin:2px 0 0;}
.stage{max-width:520px;margin:0 auto;}
.phone{max-width:380px;margin:0 auto;border-radius:30px;background:#111;padding:8px;box-shadow:0 18px 44px rgba(20,32,80,.22);}
.statusbar{display:flex;justify-content:space-between;align-items:center;padding:7px 16px 5px;color:#F5F6FA;font-size:11px;font-weight:600;}
.screen{background:#fff;border-radius:23px;min-height:420px;padding:14px;overflow:hidden;}
.topbar{display:flex;align-items:center;min-height:42px;padding:8px 12px;background:#4F6BED;color:#fff;border-radius:10px;font-size:14px;font-weight:700;margin-bottom:10px;}
.desktop{max-width:480px;margin:0 auto;}
.win{border-radius:12px;overflow:hidden;background:#fff;box-shadow:0 16px 38px rgba(20,32,80,.2);border:1px solid rgba(20,32,80,.08);}
.winbar{display:flex;align-items:center;gap:6px;padding:9px 12px;background:linear-gradient(180deg,#F7F8FB,#ECEFF5);border-bottom:1px solid rgba(20,32,80,.08);}
.dot{width:10px;height:10px;border-radius:50%;display:inline-block}
.dot.r{background:#FF5F57}.dot.y{background:#FEBC2E}.dot.g{background:#28C840}
.wintitle{margin-left:8px;font-size:12px;font-weight:600;color:#3A4256;}
.winbody{padding:16px;display:flex;flex-direction:column;gap:10px;min-height:240px;}
.imgui{max-width:460px;margin:0 auto;border-radius:6px;overflow:hidden;background:#1E222D;color:#D7DAE0;box-shadow:0 16px 38px rgba(10,14,26,.35);border:1px solid #3A4052;}
.imgui-bar{display:flex;justify-content:space-between;align-items:center;padding:8px 12px;background:#252A38;font-size:12px;font-weight:700;color:#E8EAF0;}
.imgui-bar .x{opacity:.7}
.imgui-body{padding:14px;display:flex;flex-direction:column;gap:9px;}
.imgui .tv{color:#D7DAE0}.imgui .btn{background:#3E63DD;box-shadow:none}.imgui .input,.imgui .textarea{background:#151923;border-color:#3A4052;color:#AEB6C8;}
.imgui .switchRow{color:#D7DAE0}.imgui .progress{background:#2C3242}.imgui .listBox{background:#171B26;border-color:#343B4D}
.tv{font-size:14px;line-height:20px;color:#1F2430;word-break:break-word;}
.btn{display:inline-flex;align-items:center;justify-content:center;padding:9px 14px;border-radius:11px;background:#4F6BED;color:#fff;font-size:13px;font-weight:600;margin:2px 0;box-shadow:0 4px 10px rgba(79,107,237,.25);word-break:break-word;}
.input{display:flex;align-items:center;justify-content:space-between;min-height:42px;padding:9px 12px;border-radius:11px;border:1px solid #D8DCE8;background:#FAFBFD;color:#8A92A6;font-size:13px;}
.input .arrow{color:#9AA3B8;font-size:12px;margin-left:8px}
.textarea{min-height:82px;padding:10px 12px;border-radius:10px;border:1px solid #D8DCE8;background:#FAFBFD;color:#7A8294;font-size:13px;}
.img{display:flex;align-items:center;justify-content:center;min-height:110px;border-radius:12px;background:linear-gradient(135deg,#E8ECFA,#F4F6FC);color:#7C88B3;font-size:12px;border:1px dashed #C9D1EA;}
.switchRow{display:flex;align-items:center;justify-content:space-between;gap:12px;padding:9px 2px;font-size:13.5px;color:#1F2430;}
.switch{width:40px;height:23px;border-radius:999px;background:#D5DAE6;position:relative;flex:0 0 auto;display:inline-block}
.switch:after{content:"";position:absolute;top:2px;left:2px;width:19px;height:19px;border-radius:50%;background:#fff;box-shadow:0 1px 3px rgba(0,0,0,.2)}
.switch.on{background:#4F6BED}.switch.on:after{left:19px}
.cb{width:18px;height:18px;border-radius:5px;border:1.5px solid #C3CADB;display:inline-block;background:#fff;flex:0 0 auto}
.cb.on{background:#4F6BED;border-color:#4F6BED;box-shadow:inset 0 0 0 3px #fff}
.radio{width:18px;height:18px;border-radius:50%;border:1.5px solid #C3CADB;display:inline-block;background:#fff;flex:0 0 auto}
.radio.on{border-color:#4F6BED;background:radial-gradient(circle,#4F6BED 0 45%,#fff 50%)}
.progress{height:8px;border-radius:999px;background:#E8ECF5;overflow:hidden;margin:5px 0}
.bar{height:100%;border-radius:999px;background:linear-gradient(90deg,#4F6BED,#7C9BFF)}
.slider{padding:10px 2px}.track{height:6px;border-radius:999px;background:#DFE4F0;position:relative}.thumb{position:absolute;left:46%;top:-6px;width:18px;height:18px;border-radius:50%;background:#4F6BED;box-shadow:0 2px 6px rgba(79,107,237,.4)}
.listBox{border:1px solid #E4E8F1;border-radius:13px;overflow:hidden;background:#fff}
.listRow{display:flex;align-items:center;gap:10px;padding:11px 12px;border-bottom:1px solid #EEF1F7}
.listRow:last-child{border-bottom:none}
.avatar{width:30px;height:30px;border-radius:10px;background:#E7ECFB;color:#4F6BED;font-size:12px;font-weight:700;display:flex;align-items:center;justify-content:center;flex:0 0 auto}
.grow{flex:1}.rowText{font-size:13px;color:#2A3350}.line{height:9px;border-radius:999px;background:#E6EAF3;margin:4px 0}.w70{width:70%}.w45{width:45%}
.menuItem{font-size:12px;font-weight:600;color:#4F6BED;background:#EEF2FF;border-radius:8px;padding:5px 9px;display:inline-block;margin-right:6px}
.classCard{background:#fff;border-radius:20px;padding:16px;box-shadow:0 12px 30px rgba(20,32,80,.1);border:1px solid rgba(20,32,80,.06);}
.className{font-size:18px;font-weight:800;color:#1B2440;word-break:break-all;margin-top:8px}
.sectionTitle{font-size:11.5px;font-weight:700;color:#55607A;margin:13px 0 6px}
.chips{display:flex;flex-wrap:wrap;gap:6px}
.chip{font-size:11px;padding:4px 9px;border-radius:999px;background:#EEF2FF;color:#3E55C7;font-family:ui-monospace,Menlo,Consolas,monospace}
.literal{font-size:11.5px;color:#3C4560;padding:5px 9px;margin:4px 0;border-radius:8px;background:#F6F8FC;border-left:3px solid #4F6BED;word-break:break-word}
.note{padding:12px;border-radius:12px;background:#F6F8FC;color:#6E778C;font-size:12px;line-height:18px;border:1px dashed #D5DCEB;white-space:pre-wrap;margin-top:10px}
.foot{margin:12px auto 0;max-width:520px;font-size:11px;color:#8A92A6;display:flex;justify-content:space-between;gap:10px}
.src{margin:12px auto 0;max-width:520px;background:#121722;border-radius:16px;padding:12px 14px;color:#C9D3E8;}
.src summary{font-size:12px;font-weight:600;color:#9FB0D6;cursor:pointer;outline:none}
.src pre{margin:10px 0 0;white-space:pre;overflow:auto;font:11.5px/17px ui-monospace,Menlo,Consolas,monospace;color:#C9D3E8;}
</style></head><body>
<div class="head"><span class="badge">实时预览</span><div><div class="headTitle">${esc(title)}</div><div class="sub">${esc(subtitle)}</div></div></div>
<div class="stage">$bodyHtml</div>
<div class="foot"><span>由源码解析生成 · 文件改动自动刷新</span><span>${esc(subtitle.substringBefore('（'))}</span></div>
<details class="src"><summary>查看源码（$lines 行）</summary><pre>$safeSource</pre></details>
</body></html>
        """.trimIndent()
    }
}
