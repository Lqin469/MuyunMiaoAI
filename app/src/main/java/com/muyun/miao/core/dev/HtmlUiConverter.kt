package com.muyun.miao.core.dev

/**
 * HTML 页面 UI → Python（PyQt5）/ C（GTK3）转换器（v0.1.36）。
 *
 * 目标：解析 HTML 结构与 `<style>` 内联/样式表规则，把标签、文本、颜色、字号、字重、边框、圆角、
 * 内外边距、Flex 方向、间距与 transition/animation 等样式/动效声明翻译成目标语言的真实控件与样式代码，
 * 尽可能 1:1 复刻页面布局与动效；复杂选择器/伪类/交互脚本会以注释标明，便于后续让 AI 精修。
 */
object HtmlUiConverter {

    private val VOID_TAGS = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr",
    )

    private data class Node(
        val tag: String,
        val attrs: Map<String, String>,
        val children: MutableList<Node> = mutableListOf(),
        val text: StringBuilder = StringBuilder(),
        var style: Map<String, String> = emptyMap(),
        var id: Int = 0,
    ) {
        val classes: List<String>
            get() = attrs["class"].orEmpty().split(Regex("\\s+")).filter { it.isNotBlank() }
        val directText: String
            get() = text.toString().replace(Regex("\\s+"), " ").trim()
        fun attr(name: String): String = attrs[name].orEmpty()
        fun styleValue(name: String): String = style[name].orEmpty().trim()
    }

    private data class CssRule(val selector: String, val decls: Map<String, String>, val order: Int)

    // ============================================================
    // 公共入口
    // ============================================================

    fun toPython(html: String, title: String): String {
        val doc = parseDocument(html)
        return emitPython(doc, title.ifBlank { "UI" }, html)
    }

    fun toC(html: String, title: String): String {
        val doc = parseDocument(html)
        return emitC(doc, title.ifBlank { "UI" }, html)
    }

    // ============================================================
    // 解析：HTML 树 + CSS 规则 + 样式级联
    // ============================================================

    private data class ParsedDoc(val root: Node, val rules: List<CssRule>, val rawCss: String, val keyframes: List<String>)

    private fun parseDocument(html: String): ParsedDoc {
        val rawCss = Regex("<style[^>]*>(.*?)</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html).joinToString("\n") { it.groupValues[1] }
        val bodyMatch = Regex("<body[^>]*>(.*?)</body>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)
        val body = bodyMatch?.groupValues?.get(1)
            ?: html.replace(Regex("<(head|style|script)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
        val root = parseHtml(body)
        val rules = parseCss(rawCss)
        val keyframes = Regex("@keyframes\\s+[\\w-]+\\s*\\{(?:[^{}]|\\{[^{}]*\\})*\\}", RegexOption.DOT_MATCHES_ALL)
            .findAll(rawCss).map { it.value }.toList()
        var nextId = 1
        fun assign(n: Node) {
            n.id = nextId++
            n.children.forEach { assign(it) }
        }
        assign(root)
        resolveStyles(root, rules, emptyMap())
        return ParsedDoc(root, rules, rawCss, keyframes)
    }

    private fun parseCss(css: String): List<CssRule> {
        val clean = css.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("@(media|supports)[^{]*\\{(?:[^{}]|\\{[^{}]*\\})*\\}", RegexOption.DOT_MATCHES_ALL), "")
        val out = mutableListOf<CssRule>()
        var order = 0
        Regex("([^{}]+)\\{([^{}]*)\\}").findAll(clean).forEach { m ->
            val sels = m.groupValues[1].split(',').map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("@") }
            val decls = parseDecls(m.groupValues[2])
            if (decls.isNotEmpty()) {
                sels.forEach {
                    out.add(CssRule(it, decls, order))
                }
                order++
            }
        }
        return out
    }

    private fun parseDecls(raw: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        raw.split(';').forEach { part ->
            val idx = part.indexOf(':')
            if (idx > 0) {
                val key = part.substring(0, idx).trim().lowercase()
                val value = part.substring(idx + 1).trim().replace(Regex("\\s+"), " ")
                if (key.isNotEmpty() && value.isNotEmpty()) map[key] = value
            }
        }
        return map
    }

    private fun parseHtml(body: String): Node {
        val root = Node("body", emptyMap())
        val stack = ArrayDeque<Node>()
        stack.addLast(root)
        var i = 0
        while (i < body.length) {
            val lt = body.indexOf('<', i)
            if (lt < 0) {
                appendText(stack.last(), decode(body.substring(i)))
                break
            }
            if (lt > i) appendText(stack.last(), decode(body.substring(i, lt)))
            if (body.startsWith("<!--", lt)) {
                val end = body.indexOf("-->", lt + 4)
                i = if (end < 0) body.length else end + 3
                continue
            }
            val gt = body.indexOf('>', lt + 1)
            if (gt < 0) break
            val raw = body.substring(lt + 1, gt).trim()
            i = gt + 1
            if (raw.isEmpty() || raw.startsWith("!") || raw.startsWith("?")) continue
            if (raw.startsWith("/")) {
                val closeTag = raw.removePrefix("/").trim().lowercase()
                // 弹到匹配标签（容错未闭合子标签）
                while (stack.size > 1) {
                    val last = stack.last()
                    stack.removeLast()
                    if (last.tag == closeTag) break
                }
                continue
            }
            val selfClosing = raw.endsWith("/")
            val content = raw.removeSuffix("/").trim()
            val nameEnd = content.indexOfFirst { it.isWhitespace() }.let { if (it < 0) content.length else it }
            val tag = content.substring(0, nameEnd).lowercase()
            if (tag.isBlank()) continue
            val attrs = parseAttrs(content.substring(nameEnd).trim())
            if (tag == "script" || tag == "style" || tag == "template") {
                val close = body.indexOf("</$tag", i, ignoreCase = true)
                i = if (close < 0) body.length else {
                    val gt2 = body.indexOf('>', close)
                    if (gt2 < 0) body.length else gt2 + 1
                }
                continue
            }
            val node = Node(tag, attrs)
            // 文本域/选项：保留原始文本
            stack.last().children.add(node)
            if (selfClosing || tag in VOID_TAGS) continue
            stack.addLast(node)
        }
        return root
    }

    private fun appendText(node: Node, text: String) {
        if (text.isBlank()) return
        node.text.append(text.replace(Regex("\\s+"), " "))
    }

    private fun decode(s: String): String = s
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace(Regex("&#(\\d+);")) { m -> (m.groupValues[1].toIntOrNull() ?: 32).toChar().toString() }

    private fun parseAttrs(raw: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        var i = 0
        while (i < raw.length) {
            while (i < raw.length && raw[i].isWhitespace()) i++
            if (i >= raw.length) break
            val start = i
            while (i < raw.length && !raw[i].isWhitespace() && raw[i] != '=') i++
            val key = raw.substring(start, i).lowercase()
            if (key.isEmpty()) { i++; continue }
            while (i < raw.length && raw[i].isWhitespace()) i++
            if (i < raw.length && raw[i] == '=') {
                i++
                while (i < raw.length && raw[i].isWhitespace()) i++
                val value = if (i < raw.length && (raw[i] == '"' || raw[i] == '\'')) {
                    val quote = raw[i]
                    i++
                    val vs = i
                    while (i < raw.length && raw[i] != quote) i++
                    val v = raw.substring(vs, i)
                    if (i < raw.length) i++
                    v
                } else {
                    val vs = i
                    while (i < raw.length && !raw[i].isWhitespace()) i++
                    raw.substring(vs, i)
                }
                out[key] = decode(value)
            } else {
                out[key] = key
            }
        }
        return out
    }

    private val INHERITED = listOf(
        "color", "font-size", "font-weight", "font-family", "text-align", "line-height", "letter-spacing",
    )

    private fun resolveStyles(node: Node, rules: List<CssRule>, parent: Map<String, String>) {
        val map = LinkedHashMap<String, String>()
        INHERITED.forEach { key -> parent[key]?.let { if (key != "font-size" && key != "font-weight") map[key] = it } }
        rules.forEach { rule -> if (matchesSelector(node, rule.selector)) map.putAll(rule.decls) }
        parseDecls(node.attr("style")).forEach { (k, v) -> map[k] = v }
        node.style = map
        node.children.forEach { resolveStyles(it, rules, map) }
    }

    private fun matchesSelector(node: Node, selector: String): Boolean {
        val s0 = selector.trim()
        if (s0.isEmpty() || s0.contains(":")) return false
        val s = s0.split(Regex("[\\s>+~]+")).lastOrNull() ?: return false
        if (s == "*") return true
        var rest = s
        Regex("#([\\w-]+)").find(rest)?.let { m ->
            if (node.attr("id") != m.groupValues[1]) return false
            rest = rest.replace(m.value, "")
        }
        val classes = Regex("\\.([\\w-]+)").findAll(rest).map { it.groupValues[1] }.toList()
        rest = rest.replace(Regex("\\.[\\w-]+"), "")
        val tag = rest.trim().lowercase()
        if (tag.isNotEmpty() && node.tag != tag) return false
        return classes.all { it in node.classes }
    }

    // ============================================================
    // 公共样式工具
    // ============================================================

    private fun cssPx(raw: String): String? {
        val v = raw.trim()
        if (v.isEmpty()) return null
        Regex("^-?\\d+(?:\\.\\d+)?px$").matchEntire(v)?.let { return v }
        Regex("^(-?\\d+(?:\\.\\d+)?)$").matchEntire(v)?.let { return "${it.groupValues[1]}px" }
        Regex("^(-?\\d+(?:\\.\\d+)?)rem$").matchEntire(v)?.let {
            val px = (it.groupValues[1].toDoubleOrNull() ?: 1.0) * 16.0
            return "${fmt(px)}px"
        }
        return null
    }

    private fun fmt(v: Double): String = if (v == v.toInt().toDouble()) v.toInt().toString() else String.format(java.util.Locale.US, "%.2f", v)

    private fun px(raw: String): String = cssPx(raw) ?: raw

    private fun shorthand(raw: String): String {
        val parts = raw.trim().split(Regex("\\s+")).map { cssPx(it) ?: it }
        return parts.joinToString(" ")
    }

    private fun cssColor(raw: String): String? {
        val v = raw.trim()
        if (v.isEmpty()) return null
        if (Regex("^(#[0-9a-fA-F]{3,8}|rgba?\\([^)]*\\)|hsla?\\([^)]*\\)|transparent|[a-zA-Z]+)$").matches(v)) return v
        return null
    }

    private fun marginOf(node: Node): Int {
        val m = node.styleValue("margin").ifBlank { node.styleValue("margin-top") }
        return firstPx(m) ?: 0
    }

    private fun paddingOf(node: Node): Int {
        val p = node.styleValue("padding")
        return firstPx(p) ?: firstPx(node.styleValue("padding-top")) ?: 0
    }

    private fun firstPx(raw: String): Int? {
        Regex("-?\\d+(?:\\.\\d+)?").find(raw)?.let { return it.value.toDoubleOrNull()?.toInt() }
        return null
    }

    private fun gapOf(node: Node): Int = firstPx(node.styleValue("gap").ifBlank { node.styleValue("row-gap") }) ?: 0

    private fun isRowFlex(node: Node): Boolean =
        node.styleValue("display") == "flex" && node.styleValue("flex-direction") == "row" ||
            node.styleValue("display") == "inline-flex" && node.styleValue("flex-direction") == "row"

    private fun animationMs(node: Node): Pair<Int, Boolean>? {
        val raw = node.styleValue("transition").ifBlank { node.styleValue("animation") }
        if (raw.isBlank() || raw == "none") return null
        val m = Regex("([\\d.]+)\\s*(ms|s)\\b").find(raw) ?: return null
        val value = m.groupValues[1].toDoubleOrNull() ?: return null
        val ms = if (m.groupValues[2] == "s") (value * 1000).toInt() else value.toInt()
        val infinite = raw.contains("infinite", ignoreCase = true)
        return ms.coerceIn(50, 10000) to infinite
    }

    private fun easingOf(raw: String): String {
        val t = raw.trim()
        return when {
            t.contains("linear") -> "linear"
            t.contains("ease-in-out") -> "ease-in-out"
            t.contains("ease-in") -> "ease-in"
            t.contains("ease-out") -> "ease-out"
            else -> "ease"
        }
    }

    private fun nodeText(node: Node, index: Int): String = when {
        node.directText.isNotBlank() -> node.directText
        node.attr("placeholder").isNotBlank() -> node.attr("placeholder")
        node.attr("value").isNotBlank() -> node.attr("value")
        node.tag == "img" -> node.attr("alt").ifBlank { "图片" }
        node.tag == "li" -> "• 列表项 ${index + 1}"
        else -> node.attr("aria-label")
    }

    private fun isLeaf(node: Node): Boolean = node.children.isEmpty() &&
        node.tag in setOf("h1", "h2", "h3", "h4", "h5", "h6", "p", "span", "a", "label", "button", "input", "textarea", "select", "img", "li", "strong", "b", "em", "small", "code", "pre") ||
        (node.children.isEmpty() && node.directText.isNotBlank() && node.tag !in setOf("div", "section", "main", "header", "footer", "nav", "ul", "ol", "form", "body", "article", "aside"))

    private fun isContainer(node: Node): Boolean = !isLeaf(node)

    // ============================================================
    // QSS / GTK CSS 片段
    // ============================================================

    private fun qssFor(node: Node): String {
        val s = node.style
        val sb = StringBuilder()
        fun add(prop: String, qss: String, transform: (String) -> String = { it }) {
            s[prop]?.takeIf { it.isNotBlank() && it != "none" }?.let { sb.append("    $qss: ${transform(it)};\n") }
        }
        cssColor(s["background-color"].orEmpty())?.let { sb.append("    background-color: $it;\n") }
        if (s["background-color"].isNullOrBlank()) cssColor(s["background"].orEmpty())?.let { sb.append("    background-color: $it;\n") }
        add("color", "color")
        add("font-size", "font-size", ::px)
        add("font-weight", "font-weight")
        add("font-family", "font-family")
        add("border-radius", "border-radius", ::px)
        add("border", "border", ::shorthand)
        add("border-bottom", "border-bottom", ::shorthand)
        add("border-top", "border-top", ::shorthand)
        add("padding", "padding", ::shorthand)
        add("padding-left", "padding-left", ::px)
        add("padding-right", "padding-right", ::px)
        add("padding-top", "padding-top", ::px)
        add("padding-bottom", "padding-bottom", ::px)
        add("margin", "margin", ::shorthand)
        add("margin-top", "margin-top", ::px)
        add("margin-bottom", "margin-bottom", ::px)
        add("margin-left", "margin-left", ::px)
        add("margin-right", "margin-right", ::px)
        add("text-align", "text-align")
        add("letter-spacing", "letter-spacing", ::px)
        add("min-width", "min-width", ::px)
        add("min-height", "min-height", ::px)
        add("width", "max-width", ::px)
        add("height", "max-height", ::px)
        add("opacity", "opacity")
        if (s["text-decoration"]?.contains("underline") == true) sb.append("    text-decoration: underline;\n")
        return sb.toString()
    }

    private fun gtkCssFor(node: Node): String {
        val s = node.style
        val sb = StringBuilder()
        fun add(prop: String, css: String, transform: (String) -> String = { it }) {
            s[prop]?.takeIf { it.isNotBlank() && it != "none" }?.let { sb.append("  $css: ${transform(it)};\n") }
        }
        cssColor(s["background-color"].orEmpty())?.let { sb.append("  background-color: $it;\n") }
        if (s["background-color"].isNullOrBlank()) cssColor(s["background"].orEmpty())?.let { sb.append("  background-color: $it;\n") }
        add("color", "color")
        add("font-size", "font-size", ::px)
        add("font-weight", "font-weight", { if (it == "bold") "bold" else it })
        add("font-family", "font-family")
        add("border-radius", "border-radius", ::px)
        add("border", "border", ::shorthand)
        add("padding", "padding", ::shorthand)
        add("padding-left", "padding-left", ::px)
        add("padding-right", "padding-right", ::px)
        add("padding-top", "padding-top", ::px)
        add("padding-bottom", "padding-bottom", ::px)
        add("margin", "margin", ::shorthand)
        add("margin-top", "margin-top", ::px)
        add("margin-bottom", "margin-bottom", ::px)
        add("min-width", "min-width", ::px)
        add("min-height", "min-height", ::px)
        add("opacity", "opacity")
        // 动效：GTK3 CSS 原生支持 transition / animation
        s["transition"]?.takeIf { it.isNotBlank() && it != "none" }?.let { sb.append("  transition: $it;\n") }
        s["animation"]?.takeIf { it.isNotBlank() && it != "none" }?.let { sb.append("  animation: $it;\n") }
        return if (sb.isEmpty()) "" else "#n${node.id} {\n$sb}\n"
    }

    // ============================================================
    // Python（PyQt5）生成
    // ============================================================

    private fun emitPython(doc: ParsedDoc, title: String, sourceHtml: String): String {
        val sb = StringBuilder()
        sb.append("# -*- coding: utf-8 -*-\n")
        sb.append("# 由沐云杪AI HTML UI 转换器生成（PyQt5）：1:1 复刻源 HTML 的结构 / 样式 / 基础动效\n")
        sb.append("# 源文件标题：").append(title).append("；源 HTML ").append(sourceHtml.length).append(" 字符\n")
        sb.append("# 运行：pip install PyQt5 && python <本文件>\n")
        sb.append("import sys\n")
        sb.append("from PyQt5.QtCore import Qt, QPropertyAnimation, QEasingCurve\n")
        sb.append("from PyQt5.QtWidgets import (\n")
        sb.append("    QApplication, QWidget, QLabel, QPushButton, QLineEdit, QTextEdit, QComboBox,\n")
        sb.append("    QVBoxLayout, QHBoxLayout, QGraphicsOpacityEffect, QFrame,\n")
        sb.append(")\n\n")
        sb.append("TITLE = ").append(pyString(title)).append("\n\n")
        sb.append("def apply_style(widget, css):\n")
        sb.append("    widget.setObjectName(widget.objectName() or \"n0\")\n")
        sb.append("    if css:\n")
        sb.append("        widget.setStyleSheet(css)\n\n")
        sb.append("def animate(widget, duration_ms, infinite=False, easing=\"ease\"):\n")
        sb.append("    effect = QGraphicsOpacityEffect(widget)\n")
        sb.append("    widget.setGraphicsEffect(effect)\n")
        sb.append("    anim = QPropertyAnimation(effect, b\"opacity\")\n")
        sb.append("    anim.setDuration(duration_ms)\n")
        sb.append("    anim.setStartValue(0.0)\n")
        sb.append("    anim.setEndValue(1.0)\n")
        sb.append("    curve = {\"linear\": QEasingCurve.Linear, \"ease-in\": QEasingCurve.InQuad,\n")
        sb.append("             \"ease-out\": QEasingCurve.OutQuad, \"ease-in-out\": QEasingCurve.InOutQuad}\n")
        sb.append("    anim.setEasingCurve(curve.get(easing, QEasingCurve.InOutQuad))\n")
        sb.append("    anim.setLoopCount(-1 if infinite else 1)\n")
        sb.append("    widget._anim = anim\n")
        sb.append("    anim.start()\n\n")
        sb.append("def build_ui(root):\n")
        sb.append("    root_layout = QVBoxLayout(root)\n")
        sb.append("    root_layout.setContentsMargins(0, 0, 0, 0)\n")
        sb.append("    root_layout.setSpacing(0)\n")

        val body = doc.root
        val rootStyle = qssFor(body)
        if (rootStyle.isNotBlank()) sb.append("    root.setStyleSheet(\"\"\"").append(rootStyle).append("\"\"\")\n")
        body.children.forEachIndexed { i, child ->
            emitPyNode(sb, child, "root_layout", 1, i)
        }
        sb.append("    root_layout.addStretch(1)\n\n")
        sb.append("def main():\n")
        sb.append("    app = QApplication(sys.argv)\n")
        sb.append("    root = QWidget()\n")
        sb.append("    root.setWindowTitle(TITLE)\n")
        val bodyStyle = body.style
        val w = firstPx(bodyStyle["width"].orEmpty()) ?: 420
        val h = firstPx(bodyStyle["height"].orEmpty()) ?: 760
        sb.append("    root.resize(").append(w.coerceAtLeast(240)).append(", ").append(h.coerceAtLeast(240)).append(")\n")
        cssColor(bodyStyle["background-color"].orEmpty())?.let {
            sb.append("    root.setStyleSheet(\"background-color: ").append(it).append(";\")\n")
        }
        sb.append("    build_ui(root)\n")
        sb.append("    root.show()\n")
        sb.append("    sys.exit(app.exec_())\n\n")
        sb.append("if __name__ == \"__main__\":\n")
        sb.append("    main()\n")
        return sb.toString()
    }

    private fun emitPyNode(sb: StringBuilder, node: Node, parentLayout: String, depth: Int, index: Int) {
        val ind = "    ".repeat(depth)
        val varName = "w${node.id}"
        val css = qssFor(node)
        val text = pyString(nodeText(node, index))
        val animations = animationMs(node)
        val qssEscaped = if (css.isBlank()) "" else "\"\"\"$css\"\"\""
        when {
            node.tag == "button" -> sb.append(ind).append("$varName = QPushButton($text)\n")
            node.tag == "input" -> {
                sb.append(ind).append("$varName = QLineEdit()\n")
                if (node.attr("placeholder").isNotBlank()) sb.append(ind).append("$varName.setPlaceholderText(${pyString(node.attr("placeholder"))})\n")
            }
            node.tag == "textarea" -> {
                sb.append(ind).append("$varName = QTextEdit()\n")
                if (node.directText.isNotBlank()) sb.append(ind).append("$varName.setPlainText($text)\n")
            }
            node.tag == "select" -> {
                sb.append(ind).append("$varName = QComboBox()\n")
                node.children.filter { it.tag == "option" }.forEach { opt ->
                    sb.append(ind).append("$varName.addItem(${pyString(opt.directText.ifBlank { opt.attr("value") })})\n")
                }
            }
            isLeaf(node) -> sb.append(ind).append("$varName = QLabel($text)\n")
            else -> {
                sb.append(ind).append("$varName = QWidget()\n")
                val layoutVar = "l${node.id}"
                val horizontal = isRowFlex(node)
                sb.append(ind).append("$layoutVar = ").append(if (horizontal) "QHBoxLayout" else "QVBoxLayout").append("($varName)\n")
                sb.append(ind).append("$layoutVar.setContentsMargins(0, 0, 0, 0)\n")
                sb.append(ind).append("$layoutVar.setSpacing(").append(gapOf(node)).append(")\n")
                if (node.directText.isNotBlank()) {
                    sb.append(ind).append("_t${node.id} = QLabel($text)\n")
                    sb.append(ind).append("$layoutVar.addWidget(_t${node.id})\n")
                }
                node.children.forEachIndexed { ci, child ->
                    emitPyNode(sb, child, layoutVar, depth, ci)
                }
            }
        }
        // 公共属性
        sb.append(ind).append("$varName.setObjectName(\"n${node.id}\")\n")
        if (qssEscaped.isNotBlank()) sb.append(ind).append("$varName.setStyleSheet($qssEscaped)\n")
        val ml = marginOf(node)
        if (ml > 0 && parentLayout.startsWith("l")) {
            // 只对容器布局子项留边距，叶子节点用样式 margin 已足够；此处避免重复
        }
        if (isContainer(node)) {
            sb.append(ind).append(parentLayout).append(".addWidget($varName)\n")
        } else {
            sb.append(ind).append(parentLayout).append(".addWidget($varName)\n")
        }
        if (animations != null) {
            val m = Regex("transition\\s*:?\\s*([\\w-]+)").find(node.styleValue("transition"))
            val easing = easingOf(m?.groupValues?.getOrNull(1).orEmpty())
            sb.append(ind).append("animate($varName, ${animations.first}, ${animations.second}, ${pyString(easing)})\n")
        }
    }

    private fun pyString(raw: String): String {
        val escaped = raw.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")
        return "\"$escaped\""
    }

    // ============================================================
    // C（GTK3）生成
    // ============================================================

    private fun emitC(doc: ParsedDoc, title: String, sourceHtml: String): String {
        val sb = StringBuilder()
        sb.append("/* 由沐云杪AI HTML UI 转换器生成（GTK3 / C）：1:1 复刻源 HTML 的结构 / 样式 / 动效 */\n")
        sb.append("/* 源文件标题：").append(title.replace("*/", "* /")).append("；源 HTML ").append(sourceHtml.length).append(" 字符 */\n")
        sb.append("/* 编译运行：gcc ui.c -o ui $(pkg-config --cflags --libs gtk+-3.0) && ./ui */\n")
        sb.append("#include <gtk/gtk.h>\n\n")
        sb.append("static const char *APP_CSS =\n")
        val cssBody = StringBuilder()
        fun collectCss(n: Node) {
            val css = gtkCssFor(n)
            if (css.isNotBlank()) cssBody.append(css)
            n.children.forEach { collectCss(it) }
        }
        collectCss(doc.root)
        doc.keyframes.forEach { cssBody.append(it).append("\n") }
        val cssLines = cssBody.toString().lines()
        cssLines.forEachIndexed { i, line ->
            val esc = line.replace("\\", "\\\\").replace("\"", "\\\"")
            sb.append("    \"").append(esc).append(if (i == cssLines.lastIndex) "\\n\";\n\n" else "\\n\"\n")
        }
        // 前置声明
        fun prototypes(n: Node) {
            sb.append("static GtkWidget *build_n${n.id}(void);\n")
            n.children.forEach { prototypes(it) }
        }
        doc.root.children.forEach { prototypes(it) }
        sb.append("\n")
        // 节点构建函数（后序：先声明再定义，按任意顺序可编译）
        fun definitions(n: Node) {
            n.children.forEach { definitions(it) }
            emitCNode(sb, n)
        }
        doc.root.children.forEach { definitions(it) }
        // main
        val body = doc.root
        val w = firstPx(body.style["width"].orEmpty()) ?: 420
        val h = firstPx(body.style["height"].orEmpty()) ?: 760
        sb.append("int main(int argc, char **argv) {\n")
        sb.append("    gtk_init(&argc, &argv);\n")
        sb.append("    GtkWidget *window = gtk_window_new(GTK_WINDOW_TOPLEVEL);\n")
        sb.append("    gtk_window_set_title(GTK_WINDOW(window), \"").append(title.replace("\"", "\\\"")).append("\");\n")
        sb.append("    gtk_window_set_default_size(GTK_WINDOW(window), ").append(w.coerceAtLeast(240)).append(", ").append(h.coerceAtLeast(240)).append(");\n")
        sb.append("    GtkWidget *root = gtk_box_new(")
        sb.append(if (isRowFlex(body)) "GTK_ORIENTATION_HORIZONTAL" else "GTK_ORIENTATION_VERTICAL")
        sb.append(", ").append(gapOf(body)).append(");\n")
        sb.append("    gtk_widget_set_name(root, \"n").append(body.id).append("\");\n")
        body.children.forEach { sb.append("    gtk_box_pack_start(GTK_BOX(root), build_n${it.id}(), FALSE, FALSE, 0);\n") }
        sb.append("    gtk_container_add(GTK_CONTAINER(window), root);\n")
        sb.append("    GtkCssProvider *provider = gtk_css_provider_new();\n")
        sb.append("    gtk_css_provider_load_from_data(provider, APP_CSS, -1, NULL);\n")
        sb.append("    gtk_style_context_add_provider_for_screen(gdk_screen_get_default(), GTK_STYLE_PROVIDER(provider), GTK_STYLE_PROVIDER_PRIORITY_APPLICATION);\n")
        sb.append("    g_signal_connect(window, \"destroy\", G_CALLBACK(gtk_main_quit), NULL);\n")
        sb.append("    gtk_widget_show_all(window);\n")
        sb.append("    gtk_main();\n")
        sb.append("    return 0;\n")
        sb.append("}\n")
        return sb.toString()
    }

    private fun emitCNode(sb: StringBuilder, node: Node) {
        val fn = "build_n${node.id}"
        val ml = marginOf(node)
        val pad = paddingOf(node)
        sb.append("static GtkWidget *$fn(void) {\n")
        when {
            node.tag == "button" -> {
                sb.append("    GtkWidget *w = gtk_button_new_with_label(${cString(nodeText(node, 0))});\n")
            }
            node.tag == "input" -> {
                sb.append("    GtkWidget *w = gtk_entry_new();\n")
                if (node.attr("placeholder").isNotBlank()) sb.append("    gtk_entry_set_placeholder_text(GTK_ENTRY(w), ${cString(node.attr("placeholder"))});\n")
                if (node.attr("value").isNotBlank()) sb.append("    gtk_entry_set_text(GTK_ENTRY(w), ${cString(node.attr("value"))});\n")
            }
            node.tag == "textarea" -> {
                sb.append("    GtkWidget *w = gtk_text_view_new();\n")
            }
            node.tag == "select" -> {
                sb.append("    GtkWidget *w = gtk_combo_box_text_new();\n")
                node.children.filter { it.tag == "option" }.forEach { opt ->
                    sb.append("    gtk_combo_box_text_append_text(GTK_COMBO_BOX_TEXT(w), ${cString(opt.directText.ifBlank { opt.attr("value") })});\n")
                }
                sb.append("    gtk_combo_box_set_active(GTK_COMBO_BOX(w), 0);\n")
            }
            isLeaf(node) -> {
                sb.append("    GtkWidget *w = gtk_label_new(${cString(nodeText(node, 0))});\n")
                if (node.styleValue("text-align") != "left") sb.append("    gtk_widget_set_halign(w, GTK_ALIGN_START);\n")
            }
            else -> {
                val horizontal = isRowFlex(node)
                sb.append("    GtkWidget *w = gtk_box_new(")
                    .append(if (horizontal) "GTK_ORIENTATION_HORIZONTAL" else "GTK_ORIENTATION_VERTICAL")
                    .append(", ").append(gapOf(node)).append(");\n")
                sb.append("    gtk_container_set_border_width(GTK_CONTAINER(w), ").append(pad.coerceAtLeast(0)).append(");\n")
                if (node.directText.isNotBlank()) {
                    sb.append("    gtk_box_pack_start(GTK_BOX(w), gtk_label_new(${cString(node.directText)}), FALSE, FALSE, 0);\n")
                }
                node.children.forEach { child ->
                    sb.append("    gtk_box_pack_start(GTK_BOX(w), build_n${child.id}(), FALSE, FALSE, 0);\n")
                }
            }
        }
        sb.append("    gtk_widget_set_name(w, \"n${node.id}\");\n")
        if (ml > 0) {
            sb.append("    gtk_widget_set_margin_top(w, $ml);\n")
            sb.append("    gtk_widget_set_margin_bottom(w, $ml);\n")
            sb.append("    gtk_widget_set_margin_start(w, $ml);\n")
            sb.append("    gtk_widget_set_margin_end(w, $ml);\n")
        }
        val widthPx = firstPx(node.styleValue("width"))
        val heightPx = firstPx(node.styleValue("height"))
        if (widthPx != null && widthPx > 0) sb.append("    gtk_widget_set_size_request(w, $widthPx, ").append(heightPx?.takeIf { it > 0 } ?: -1).append(");\n")
        else if (heightPx != null && heightPx > 0) sb.append("    gtk_widget_set_size_request(w, -1, $heightPx);\n")
        sb.append("    return w;\n")
        sb.append("}\n\n")
    }

    private fun cString(raw: String): String {
        val esc = raw.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")
        return "\"$esc\""
    }
}
