package com.muyun.miao.core.dev

import java.io.File

/**
 * Java 源码 UI 实时预览（v0.1.42）。
 *
 * 支持三类 Java 文件的界面预览（输出自包含 HTML，由内置 WebView 实时渲染，文件更新自动刷新）：
 * 1. Android Activity：解析 `setContentView(R.layout.xxx)` 对应的 `res/layout/xxx.xml` 布局，
 *    转成手机界面；同时叠加 Java 里 `findViewById(...).setText("...")` 的运行时文案；
 *    找不到 XML 时按源码里 `new Button/TextView/LinearLayout...` 等程序化控件渲染。
 * 2. Java Swing 桌面界面：解析 JFrame / JPanel / JButton / JLabel / JTextField / JTextArea 等生成窗口预览。
 * 3. 服务 / 工具类（无界面组件）：生成类结构预览（类名、继承、字段、方法、字符串常量）与源码。
 */
object JavaUiPreview {

    private val ANDROID_WIDGETS = setOf(
        "TextView", "Button", "EditText", "ImageView", "ImageButton", "Switch", "CheckBox", "RadioButton",
        "ToggleButton", "ProgressBar", "SeekBar", "RatingBar", "RecyclerView", "ListView", "GridView",
        "LinearLayout", "RelativeLayout", "FrameLayout", "ConstraintLayout", "TableLayout", "GridLayout",
        "ScrollView", "HorizontalScrollView", "CardView", "FloatingActionButton", "Toolbar", "WebView",
        "ViewPager", "ViewPager2", "Spinner", "Chip", "ChipGroup", "BottomNavigationView", "TabLayout",
        "TextInputLayout", "TextInputEditText", "MaterialButton", "NavigationView", "DrawerLayout",
    )

    private val SWING_WIDGETS = setOf(
        "JButton", "JLabel", "JTextField", "JPasswordField", "JTextArea", "JCheckBox", "JRadioButton",
        "JToggleButton", "JComboBox", "JList", "JTable", "JProgressBar", "JSlider", "JMenu", "JMenuItem",
        "JPanel", "JScrollPane", "JToolBar", "JTabbedPane", "JSplitPane", "JSpinner",
    )

    private val LAYOUT_TAGS = setOf(
        "LinearLayout", "RelativeLayout", "FrameLayout", "ConstraintLayout", "TableLayout", "TableRow",
        "GridLayout", "ScrollView", "HorizontalScrollView", "CardView", "CoordinatorLayout",
        "AppBarLayout", "NestedScrollView", "RadioGroup", "ChipGroup", "DrawerLayout", "ConstraintLayout",
    )

    /** 解析 `setContentView(R.layout.xxx)` 中的布局名（也兼容 ViewBinding 之外最常见的写法）。 */
    fun findLayoutName(source: String): String? =
        Regex("""setContentView\s*\(\s*R\.layout\.([A-Za-z0-9_]+)""").find(source)?.groupValues?.get(1)
            ?: Regex("""inflate\s*\(\s*R\.layout\.([A-Za-z0-9_]+)""").find(source)?.groupValues?.get(1)

    /** 在 Java 文件所属项目中查找 `res/layout/<layoutName>.xml`。 */
    fun layoutXmlFor(root: File, javaFile: File, layoutName: String): String? = runCatching {
        val fileName = "$layoutName.xml"
        var dir: File? = javaFile.parentFile
        var depth = 0
        while (dir != null && depth < 8) {
            for (candidate in listOf(
                File(dir, "res/layout/$fileName"),
                File(dir, "src/main/res/layout/$fileName"),
                File(dir, "app/src/main/res/layout/$fileName"),
            )) {
                if (candidate.isFile) return@runCatching DevWorkspace.readText(candidate, 80_000)
            }
            if (dir.canonicalFile == root.canonicalFile) break
            dir = dir.parentFile
            depth++
        }
        // 兜底：在项目目录（java 文件上溯到含 res 的项目根）内按文件名扫描
        val projectRoot = generateSequence(javaFile.parentFile) { it.parentFile }
            .take(8)
            .firstOrNull { File(it, "res").isDirectory || File(it, "app/src/main/res").isDirectory }
            ?: root
        projectRoot.walkTopDown()
            .maxDepth(9)
            .firstOrNull { it.isFile && it.name == fileName && it.parentFile?.name == "layout" }
            ?.let { DevWorkspace.readText(it, 80_000) }
    }.getOrNull()

    /** 生成可直接 loadDataWithBaseURL 的完整 HTML 预览。 */
    fun render(source: String, fileName: String, layoutXml: String? = null): String {
        val clean = source.replace("\r\n", "\n")
        val className = Regex("""(?:class|interface|enum)\s+(\w+)""").find(clean)?.groupValues?.get(1)
            ?: fileName.substringBeforeLast('.')
        val textOverride = extractTextOverrides(clean)
        val androidDeclared = Regex("""\b(Activity|AppCompatActivity|FragmentActivity|ComponentActivity)\b""").containsMatchIn(clean) ||
            clean.contains("setContentView") || Regex("""new\s+(Button|TextView|EditText|LinearLayout|RecyclerView)\s*\(""").containsMatchIn(clean)
        val swingDeclared = Regex("""\b(JFrame|JDialog|JPanel|JButton|JLabel|JTextField|SwingUtilities|javax\.swing)\b""").containsMatchIn(clean)
        val layout = layoutXml?.takeIf { it.isNotBlank() }
        return when {
            androidDeclared && layout != null -> buildHtml(
                title = className,
                subtitle = "Android 界面 · 来自 XML 布局（实时预览）",
                tone = "android",
                bodyHtml = renderAndroidLayout(layout, textOverride),
                source = clean,
            )
            androidDeclared -> buildHtml(
                title = className,
                subtitle = "Android 界面 · 程序化控件（实时预览）",
                tone = "android",
                bodyHtml = renderAndroidProgrammatic(clean, textOverride),
                source = clean,
            )
            swingDeclared -> buildHtml(
                title = className,
                subtitle = "Java Swing 桌面界面（实时预览）",
                tone = "swing",
                bodyHtml = renderSwing(clean),
                source = clean,
            )
            else -> buildHtml(
                title = className,
                subtitle = "未检测到界面组件 · 类结构预览",
                tone = "class",
                bodyHtml = renderClassOverview(clean, className),
                source = clean,
            )
        }
    }

    /**
     * v0.1.63：XML 实时预览——Android 布局 XML 直接渲染为手机界面；普通 XML（manifest/values/资源等）输出结构化的标签内容画面。
     * 与 [render] 一样返回自包含 HTML，由 WebView 展示；文件变动由预览弹窗轮询后重新调用本方法刷新。
     */
    fun renderXml(xml: String, fileName: String): String {
        val clean = xml.replace("\r\n", "\n")
        val root = parseXml(clean)
        val rootTag = root?.tag.orEmpty()
        val looksAndroidLayout = root != null && (
            rootTag in LAYOUT_TAGS || rootTag in ANDROID_WIDGETS || rootTag == "merge" ||
                (rootTag !in setOf("resources", "selector", "shape", "vector", "layer-list", "menu", "font", "style", "manifest") &&
                    (clean.contains("android:layout_width") || clean.contains("android:layout_height") || clean.contains("tools:context")))
            )
        if (looksAndroidLayout) {
            return buildHtml(
                title = fileName.removeSuffix(".xml").ifBlank { "布局预览" },
                subtitle = "Android XML 布局 · 实时界面预览",
                tone = "android",
                bodyHtml = renderAndroidLayout(clean, emptyMap()),
                source = clean,
            )
        }
        val body = "<pre style=\"margin:0;background:#fff;border:1px solid #E4E8F1;border-radius:16px;padding:14px;" +
            "box-shadow:0 10px 26px rgba(20,32,80,.08);white-space:pre-wrap;word-break:break-word;" +
            "font:12px/19px ui-monospace,Menlo,Consolas,monospace;color:#243056;\">${escapeHtml(clean)}</pre>"
        return buildHtml(
            title = fileName.ifBlank { "XML 预览" },
            subtitle = "XML 结构实时预览 · 文件改动自动刷新",
            tone = "xml",
            bodyHtml = body,
            source = clean,
        )
    }

    // ============================================================
    // Android XML 布局 → HTML
    // ============================================================

    private data class Node(
        val tag: String,
        val attrs: Map<String, String>,
        val children: MutableList<Node> = mutableListOf(),
        var text: String = "",
    )

    private fun parseXml(xml: String): Node? {
        val body = xml.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<\\?.*?\\?>", RegexOption.DOT_MATCHES_ALL), "")
        val root = Node("#root", emptyMap())
        val stack = ArrayDeque<Node>().apply { addLast(root) }
        val tagRegex = Regex("<(/?)([A-Za-z_][\\w:.\\-]*)([^>]*?)(/?)>")
        var last = 0
        for (m in tagRegex.findAll(body)) {
            if (m.range.first > last) {
                val t = body.substring(last, m.range.first).trim()
                if (t.isNotEmpty()) stack.last().text += t
            }
            last = m.range.last + 1
            val closing = m.groupValues[1] == "/"
            val name = m.groupValues[2].substringAfterLast(':')
            val attrRaw = m.groupValues[3]
            val selfClose = m.groupValues[4] == "/"
            if (closing) {
                if (stack.size > 1) stack.removeLast()
                continue
            }
            val attrs = Regex("""([\w:\-]+)\s*=\s*"([^"]*)"""").findAll(attrRaw)
                .associate { it.groupValues[1].substringAfterLast(':') to it.groupValues[2] }
                .plus(
                    Regex("""([\w:\-]+)\s*=\s*'([^']*)'""").findAll(attrRaw)
                        .associate { it.groupValues[1].substringAfterLast(':') to it.groupValues[2] },
                )
            val node = Node(name, attrs)
            stack.last().children.add(node)
            if (!selfClose && name.lowercase() !in setOf("include")) stack.addLast(node)
        }
        return root.children.firstOrNull()
    }

    private fun cssColor(raw: String?, fallback: String): String {
        val v = raw?.trim().orEmpty()
        if (v.startsWith("#")) {
            return if (v.length == 9) "#" + v.substring(3) else v
        }
        return when {
            v.startsWith("@color/") -> when (v.substringAfterLast('/').lowercase()) {
                "white" -> "#FFFFFF"
                "black" -> "#000000"
                "red" -> "#E53935"
                "green" -> "#43A047"
                "blue" -> "#1E88E5"
                "gray", "grey" -> "#9E9E9E"
                "transparent" -> "transparent"
                else -> fallback
            }
            v.startsWith("@android:color/") -> when (v.substringAfterLast('/').lowercase()) {
                "white" -> "#FFFFFF"
                "black" -> "#000000"
                "darker_gray" -> "#AAAAAA"
                else -> fallback
            }
            else -> fallback
        }
    }

    private fun dim(raw: String?, context: String): String? {
        val v = raw?.trim().orEmpty()
        if (v.isEmpty()) return null
        if (v == "match_parent" || v == "fill_parent") return "100%"
        if (v == "wrap_content") return "auto"
        val m = Regex("""^(-?[\d.]+)(dp|dip|sp|px)?$""").find(v) ?: return null
        val n = m.groupValues[1].toFloatOrNull() ?: return null
        val unit = m.groupValues[2]
        return if (context == "font" || unit == "sp") "${n}px" else "${n.toInt()}px"
    }

    private fun spanStyle(attrs: Map<String, String>): String {
        val sb = StringBuilder()
        dim(attrs["layout_width"], "width")?.let { sb.append("width:$it;") }
        dim(attrs["layout_height"], "height")?.let { if (it != "auto") sb.append("min-height:$it;") }
        attrs["layout_weight"]?.toFloatOrNull()?.let { if (it > 0f) sb.append("flex:$it;") }
        dim(attrs["layout_margin"] ?: attrs["layout_marginHorizontal"], "margin")?.let { if (it != "auto") sb.append("margin:$it;") }
        dim(attrs["layout_marginTop"], "margin")?.let { if (it != "auto") sb.append("margin-top:$it;") }
        dim(attrs["layout_marginBottom"], "margin")?.let { if (it != "auto") sb.append("margin-bottom:$it;") }
        dim(attrs["layout_marginStart"] ?: attrs["layout_marginLeft"], "margin")?.let { if (it != "auto") sb.append("margin-left:$it;") }
        dim(attrs["layout_marginEnd"] ?: attrs["layout_marginRight"], "margin")?.let { if (it != "auto") sb.append("margin-right:$it;") }
        dim(attrs["padding"] ?: attrs["paddingHorizontal"], "padding")?.let { if (it != "auto") sb.append("padding:$it;") }
        dim(attrs["paddingTop"], "padding")?.let { sb.append("padding-top:$it;") }
        dim(attrs["paddingBottom"], "padding")?.let { sb.append("padding-bottom:$it;") }
        dim(attrs["paddingStart"] ?: attrs["paddingLeft"], "padding")?.let { sb.append("padding-left:$it;") }
        dim(attrs["paddingEnd"] ?: attrs["paddingRight"], "padding")?.let { sb.append("padding-right:$it;") }
        dim(attrs["layout_marginStart"] ?: attrs["layout_marginLeft"], "margin")
        dim(attrs["layout_marginTop"], "margin")
        return sb.toString()
    }

    private fun textValue(node: Node, overrides: Map<String, String>): String {
        val id = node.attrs["id"]?.substringAfterLast('/').orEmpty()
        if (id.isNotBlank() && overrides.containsKey(id)) return overrides[id].orEmpty()
        val raw = node.attrs["text"]?.trim().orEmpty()
        if (raw.startsWith("@string/")) return raw.substringAfterLast('/').replace('_', ' ')
        return raw
    }

    private fun renderAndroidNode(node: Node, overrides: Map<String, String>, depth: Int = 0): String {
        if (depth > 18) return ""
        val tag = node.tag
        val attrs = node.attrs
        val bg = cssColor(attrs["background"], "transparent")
        val common = spanStyle(attrs)
        val textSize = dim(attrs["textSize"], "font")
        val textColor = cssColor(attrs["textColor"], "#1F2430")
        val gravity = attrs["gravity"].orEmpty()
        val center = gravity.contains("center")
        val style = StringBuilder(common)
        if (bg != "transparent") style.append("background:$bg;")
        if (textSize != null) style.append("font-size:$textSize;")
        if (textColor != "transparent") style.append("color:$textColor;")
        if (center) style.append("text-align:center;justify-content:center;align-items:center;")
        val text = escapeHtml(textValue(node, overrides))
        return when (tag) {
            "TextView", "MaterialTextView", "AppCompatTextView" -> {
                val weight = if (attrs["textStyle"]?.contains("bold") == true) "font-weight:700;" else ""
                "<div class=\"tv\" style=\"$style$weight\">${text.ifBlank { "文本" }}</div>"
            }
            "Button", "MaterialButton", "AppCompatButton" -> {
                val bgs = if (attrs.containsKey("backgroundTint")) "background:${cssColor(attrs["backgroundTint"], "#4F6BED")};" else ""
                "<div class=\"btn\" style=\"$style$bgs\">${text.ifBlank { "按钮" }}</div>"
            }
            "EditText", "TextInputEditText", "AutoCompleteTextView" -> {
                val hint = escapeHtml(attrs["hint"]?.let { if (it.startsWith("@string/")) it.substringAfterLast('/').replace('_', ' ') else it }.orEmpty())
                "<div class=\"input\" style=\"$style${if (text.isNotBlank()) "color:#1F2430;" else ""}\">${text.ifBlank { hint.ifBlank { "请输入…" } }}</div>"
            }
            "ImageView", "ImageButton" -> {
                val desc = escapeHtml(attrs["contentDescription"].orEmpty())
                "<div class=\"img\" style=\"$style\"><span>${desc.ifBlank { "图片" }}</span></div>"
            }
            "Switch", "CheckBox", "RadioButton", "ToggleButton", "SwitchCompat", "MaterialSwitch" -> {
                val checked = attrs["checked"] == "true"
                "<div class=\"switchRow\" style=\"$style\"><span>${text.ifBlank { "开关" }}</span><span class=\"switch ${if (checked) "on" else ""}\"></span></div>"
            }
            "ProgressBar", "SeekBar", "RatingBar", "LinearProgressIndicator", "CircularProgressIndicator" -> {
                "<div class=\"progress\" style=\"$style\"><div class=\"bar\" style=\"width:62%\"></div></div>"
            }
            "RecyclerView", "ListView", "GridView" -> {
                "<div class=\"listBox\" style=\"$style\">" +
                    (1..3).joinToString("") { i ->
                        "<div class=\"listRow\"><div class=\"avatar\">${i}</div><div class=\"grow\"><div class=\"line w70\"></div><div class=\"line w45\"></div></div></div>"
                    } + "</div>"
            }
            "FloatingActionButton", "ExtendedFloatingActionButton" -> {
                "<div class=\"fab\" style=\"$style\">${text.ifBlank { "+" }}</div>"
            }
            "Toolbar", "AppBarLayout", "MaterialToolbar" -> {
                val title = escapeHtml(attrs["title"]?.let { if (it.startsWith("@string/")) it.substringAfterLast('/').replace('_', ' ') else it }.orEmpty())
                "<div class=\"topbar\" style=\"$style\">${title.ifBlank { "<div class=\"line w40\"></div>" }}</div>"
            }
            "ScrollView", "NestedScrollView", "HorizontalScrollView" -> {
                val dir = if (tag == "HorizontalScrollView") "row" else "column"
                val overflow = if (tag == "HorizontalScrollView") "overflow-x:auto;" else "overflow-y:auto;"
                "<div class=\"box\" style=\"$style display:flex; flex-direction:column; ${if (tag == "HorizontalScrollView") "overflow-x:auto;" else overflow}\">" +
                    node.children.joinToString("") { renderAndroidNode(it, overrides, depth + 1) } + "</div>"
            }
            "include" -> "<div class=\"box\" style=\"$style\"><span class=\"hint\">include ${escapeHtml(attrs["layout"].orEmpty())}</span></div>"
            "View", "Space" -> "<div class=\"space\" style=\"$style\"></div>"
            else -> {
                val isLayout = tag in LAYOUT_TAGS || attrs.containsKey("orientation") ||
                    attrs.containsKey("layout_constraintTop_toTopOf") || attrs.containsKey("layout_alignParentTop")
                if (isLayout) {
                    val horizontal = attrs["orientation"] == "horizontal"
                    val inner = node.children.joinToString("") { renderAndroidNode(it, overrides, depth + 1) }
                    "<div class=\"box\" style=\"$style display:flex; flex-direction:${if (horizontal) "row" else "column"}; " +
                        "justify-content:${if (center) "center" else "flex-start"}; align-items:${if (center) "center" else "stretch"}; " +
                        "${if (horizontal) "flex-wrap:wrap;" else ""}\">$inner</div>"
                } else {
                    node.children.joinToString("") { renderAndroidNode(it, overrides, depth + 1) }
                }
            }
        }
    }

    private fun renderAndroidLayout(xml: String, overrides: Map<String, String>): String {
        val root = parseXml(xml)
        val inner = if (root != null) renderAndroidNode(root, overrides) else ""
        if (inner.isBlank()) return "<div class=\"empty\">布局已解析，但没有可显示的控件</div>"
        return "<div class=\"phone\"><div class=\"statusbar\"><span>9:41</span><span>5G  100%</span></div>" +
            "<div class=\"screen\">$inner</div></div>"
    }

    // ============================================================
    // Android 程序化控件（无 XML 布局）
    // ============================================================

    private fun extractTextOverrides(source: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val varToId = Regex("""(\w+)\s*=\s*(?:\([^)]*\)\s*)?(?:\w+\.)?findViewById\s*\(\s*R\.id\.(\w+)\s*\)""")
            .findAll(source).associate { it.groupValues[1] to it.groupValues[2] }
        Regex("""(\w+)\.setText\s*\(\s*"((?:\\.|[^"\\])*)"\s*\)""").findAll(source).forEach { m ->
            val id = varToId[m.groupValues[1]] ?: return@forEach
            out[id] = unescapeJava(m.groupValues[2])
        }
        Regex("""findViewById\s*\(\s*R\.id\.(\w+)\s*\)\s*\)?\s*\.setText\s*\(\s*"((?:\\.|[^"\\])*)"\s*\)""").findAll(source).forEach { m ->
            out[m.groupValues[1]] = unescapeJava(m.groupValues[2])
        }
        return out
    }

    private fun unescapeJava(raw: String): String = raw
        .replace("\\n", "\n")
        .replace("\\\"", "\"")
        .replace("\\'", "'")
        .replace("\\\\", "\\")

    private fun renderAndroidProgrammatic(source: String, overrides: Map<String, String>): String {
        val items = mutableListOf<Pair<String, String>>() // var -> type
        Regex("""(\w+)\s*=\s*new\s+([A-Z]\w+)\s*\(""").findAll(source).forEach { m ->
            val type = m.groupValues[2].substringAfterLast('.')
            if (type in ANDROID_WIDGETS) items.add(m.groupValues[1] to type)
        }
        // 兼容链式 new Button(this).setText? 或直接 new Button(this) 无变量名
        if (items.isEmpty()) {
            Regex("""new\s+([A-Z]\w+)\s*\(""").findAll(source).forEach { m ->
                val type = m.groupValues[1].substringAfterLast('.')
                if (type in ANDROID_WIDGETS) items.add("" to type)
            }
        }
        if (items.isEmpty()) {
            return "<div class=\"phone\"><div class=\"statusbar\"><span>9:41</span><span>5G  100%</span></div>" +
                "<div class=\"screen\"><div class=\"empty\">未找到 setContentView 布局或程序化控件，显示源码与类结构。</div></div></div>"
        }
        val horizontal = Regex("""setOrientation\s*\(\s*(?:LinearLayout\.)?HORIZONTAL""").containsMatchIn(source)
        val html = StringBuilder()
        items.forEach { (variable, type) ->
            val bodyStart = if (variable.isNotBlank()) {
                Regex("""\b${Regex.escape(variable)}\b""").find(source)?.range?.first ?: 0
            } else 0
            val window = source.substring(bodyStart.coerceAtMost(source.length), (bodyStart + 260).coerceAtMost(source.length))
            val textMatch = Regex("""\.setText\s*\(\s*"((?:\\.|[^"\\])*)"""").find(window)
                ?: Regex("""$type\s*\([^,)]*,\s*0\s*\)""").find(window)
            val hintMatch = Regex("""\.setHint\s*\(\s*"((?:\\.|[^"\\])*)"""").find(window)
            val text = textMatch?.groupValues?.get(1)?.let { unescapeJava(it) }
                ?: overrides[Regex("""R\.id\.(\w+)""").find(window)?.groupValues?.get(1).orEmpty()].orEmpty()
            val hint = hintMatch?.groupValues?.get(1)?.let { unescapeJava(it) }.orEmpty()
            val attrs = mutableMapOf("text" to text, "hint" to hint)
            // 若源码给控件 setBackgroundColor，尝试读取简单色值
            Regex("""setBackgroundColor\s*\(\s*0x([0-9A-Fa-f]{6,8})""").find(window)?.let { attrs["background"] = "#" + it.groupValues[1].takeLast(6) }
            html.append(renderAndroidNode(Node(type, attrs), overrides))
        }
        val direction = if (horizontal) "row" else "column"
        return "<div class=\"phone\"><div class=\"statusbar\"><span>9:41</span><span>5G  100%</span></div>" +
            "<div class=\"screen\"><div class=\"box\" style=\"display:flex; flex-direction:$direction; flex-wrap:wrap; gap:8px;\">$html</div></div></div>"
    }

    // ============================================================
    // Java Swing → HTML
    // ============================================================

    private fun renderSwing(source: String): String {
        val title = Regex("""new\s+JFrame\s*\(\s*"((?:\\.|[^"\\])*)"""").find(source)?.groupValues?.get(1)?.let { unescapeJava(it) }
            ?: Regex("""setTitle\s*\(\s*"((?:\\.|[^"\\])*)"""").find(source)?.groupValues?.get(1)?.let { unescapeJava(it) }
            ?: "Java 窗口"
        val menus = Regex("""new\s+JMenu(?:Item)?\s*\(\s*"((?:\\.|[^"\\])*)"""").findAll(source)
            .map { escapeHtml(unescapeJava(it.groupValues[1])) }.toList()
        val comps = mutableListOf<Pair<String, String>>() // type, text
        Regex("""new\s+(${SWING_WIDGETS.joinToString("|")})\s*\(\s*"((?:\\.|[^"\\])*)"""").findAll(source).forEach { m ->
            comps.add(m.groupValues[1] to unescapeJava(m.groupValues[2]))
        }
        // 没有字符串字面量参数的常见控件（输入框 / 进度条）
        Regex("""new\s+(JTextField|JPasswordField|JTextArea|JProgressBar|JSlider|JComboBox|JList|JTable|JPanel|JScrollPane)\s*\(""")
            .findAll(source).forEach { m ->
                val type = m.groupValues[1]
                if (comps.none { it.first == type }) {
                    comps.add(type to "")
                }
            }
        val body = StringBuilder()
        if (comps.isEmpty()) {
            body.append("<div class=\"empty\">检测到 Swing 窗口，但未解析到具体控件，可查看下方源码。</div>")
        } else {
            comps.forEach { (type, text) ->
                val safe = escapeHtml(text)
                body.append(
                    when (type) {
                        "JButton", "JToggleButton" -> "<div class=\"btn swing\">${safe.ifBlank { "按钮" }}</div>"
                        "JLabel" -> "<div class=\"tv\" style=\"font-weight:600;\">${safe.ifBlank { "标签" }}</div>"
                        "JTextField", "JPasswordField" -> "<div class=\"input\">${if (type == "JPasswordField") "••••••••" else safe.ifBlank { "输入框" }}</div>"
                        "JTextArea" -> "<div class=\"textarea\">${safe.ifBlank { "多行文本区域" }}</div>"
                        "JCheckBox", "JRadioButton" -> "<div class=\"switchRow\"><span>${safe.ifBlank { type }}</span><span class=\"cb\"></span></div>"
                        "JProgressBar", "JSlider" -> "<div class=\"progress\"><div class=\"bar\" style=\"width:58%\"></div></div>"
                        "JComboBox", "JList", "JTable" -> "<div class=\"listBox\"><div class=\"listRow\"><div class=\"grow\"><div class=\"line w70\"></div><div class=\"line w45\"></div></div></div><div class=\"listRow\"><div class=\"grow\"><div class=\"line w60\"></div><div class=\"line w40\"></div></div></div></div>"
                        "JPanel", "JScrollPane" -> "<div class=\"panel\">${safe}</div>"
                        else -> "<div class=\"tv\">${safe.ifBlank { type }}</div>"
                    },
                )
            }
        }
        val menuHtml = if (menus.isEmpty()) "" else "<div class=\"menubar\">" + menus.joinToString("") { "<span>$it</span>" } + "</div>"
        return "<div class=\"desktop\"><div class=\"win\"><div class=\"winbar\">" +
            "<span class=\"dot r\"></span><span class=\"dot y\"></span><span class=\"dot g\"></span>" +
            "<span class=\"wintitle\">${escapeHtml(title)}</span></div>$menuHtml" +
            "<div class=\"winbody\">$body</div></div></div>"
    }

    // ============================================================
    // 无界面组件：类结构预览
    // ============================================================

    private fun renderClassOverview(source: String, className: String): String {
        val decl = Regex("""(?:class|interface|enum)\s+$className([^{]*)""").find(source)?.groupValues?.get(1)?.trim().orEmpty()
        val methods = Regex("""(?:public|private|protected)\s+(?:static\s+)?(?:final\s+)?(?:synchronized\s+)?[\w<>\[\], .]+\s+(\w+)\s*\(([^)]*)\)\s*(?:throws [\w, .]+)?\s*\{""")
            .findAll(source)
            .map { it.groupValues[1] to it.groupValues[2].trim() }
            .filter { it.first != className && it.first !in setOf("if", "for", "while", "switch", "catch") }
            .distinctBy { it.first }
            .take(24)
            .toList()
        val fields = Regex("""(?:private|protected|public)\s+(?:static\s+)?(?:final\s+)?[\w<>\[\], .]+\s+(\w+)\s*(?:=|;)""")
            .findAll(source).map { it.groupValues[1] }
            .filter { it != "class" && !it.startsWith("const") }
            .distinct().take(18).toList()
        val literals = Regex(""""((?:\\.|[^"\\]){2,80})"""").findAll(source)
            .map { unescapeJava(it.groupValues[1]) }
            .filter { it.isNotBlank() && !it.contains("\n") && it.length >= 2 }
            .distinct().take(8).toList()
        val sb = StringBuilder()
        sb.append("<div class=\"classCard\">")
        sb.append("<div class=\"classHead\"><span class=\"badge\">Java 类</span><div class=\"className\">${escapeHtml(className)}</div>")
        if (decl.isNotBlank()) sb.append("<div class=\"decl\">${escapeHtml(decl.take(120))}</div>")
        sb.append("</div>")
        if (methods.isNotEmpty()) {
            sb.append("<div class=\"sectionTitle\">方法（${methods.size}）</div><div class=\"chips\">")
            methods.forEach { (name, args) ->
                val sig = if (args.isBlank()) "$name()" else "$name(${args.substringBefore(',').trim().take(26)}${if (args.contains(',')) ", …" else ""})"
                sb.append("<span class=\"chip\">${escapeHtml(sig)}</span>")
            }
            sb.append("</div>")
        }
        if (fields.isNotEmpty()) {
            sb.append("<div class=\"sectionTitle\">字段（${fields.size}）</div><div class=\"chips\">")
            fields.forEach { sb.append("<span class=\"chip\">${escapeHtml(it)}</span>") }
            sb.append("</div>")
        }
        if (literals.isNotEmpty()) {
            sb.append("<div class=\"sectionTitle\">关键文案 / 常量</div>")
            literals.forEach { sb.append("<div class=\"literal\">${escapeHtml(it)}</div>") }
        }
        sb.append("<div class=\"note\">该类没有可渲染的界面组件（属于 Service / 工具 / 数据类），已展示类结构预览；完整源码见下方。</div></div>")
        return sb.toString()
    }

    // ============================================================
    // HTML 外壳
    // ============================================================

    private fun buildHtml(title: String, subtitle: String, tone: String, bodyHtml: String, source: String): String {
        val safeTitle = escapeHtml(title)
        val safeSub = escapeHtml(subtitle)
        val safeSource = escapeHtml(source)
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
.screen{background:#fff;border-radius:23px;min-height:440px;padding:14px;overflow:hidden;}
.desktop{max-width:520px;margin:0 auto;}
.win{border-radius:12px;overflow:hidden;background:#fff;box-shadow:0 16px 38px rgba(20,32,80,.2);border:1px solid rgba(20,32,80,.08);}
.winbar{display:flex;align-items:center;gap:6px;padding:9px 12px;background:linear-gradient(180deg,#F7F8FB,#ECEFF5);border-bottom:1px solid rgba(20,32,80,.08);}
.dot{width:10px;height:10px;border-radius:50%;display:inline-block}
.dot.r{background:#FF5F57}.dot.y{background:#FEBC2E}.dot.g{background:#28C840}
.wintitle{margin-left:8px;font-size:12px;font-weight:600;color:#3A4256;}
.menubar{display:flex;gap:16px;padding:7px 14px;font-size:12px;color:#3A4256;border-bottom:1px solid rgba(20,32,80,.07);background:#FAFBFD;}
.winbody{padding:16px;display:flex;flex-direction:column;gap:10px;min-height:260px}
.box{display:flex;gap:8px;}
.tv{font-size:14px;line-height:20px;color:#1F2430;word-break:break-word;}
.btn{display:inline-flex;align-items:center;justify-content:center;padding:9px 14px;border-radius:11px;background:#4F6BED;color:#fff;font-size:13px;font-weight:600;margin:2px 0;box-shadow:0 4px 10px rgba(79,107,237,.25);word-break:break-word;}
.btn.swing{background:#E9EDF8;color:#243056;box-shadow:none;border:1px solid rgba(40,60,120,.14);border-radius:7px;font-weight:500}
.input{display:flex;align-items:center;min-height:42px;padding:9px 12px;border-radius:11px;border:1px solid #D8DCE8;background:#FAFBFD;color:#8A92A6;font-size:13px;}
.textarea{min-height:82px;padding:10px 12px;border-radius:10px;border:1px solid #D8DCE8;background:#FAFBFD;color:#7A8294;font-size:13px;}
.img{display:flex;align-items:center;justify-content:center;min-height:110px;border-radius:12px;background:linear-gradient(135deg,#E8ECFA,#F4F6FC);color:#7C88B3;font-size:12px;border:1px dashed #C9D1EA;}
.switchRow{display:flex;align-items:center;justify-content:space-between;gap:12px;padding:9px 2px;font-size:13.5px;color:#1F2430;}
.switch{width:40px;height:23px;border-radius:999px;background:#D5DAE6;position:relative;flex:0 0 auto;display:inline-block}
.switch:after{content:"";position:absolute;top:2px;left:2px;width:19px;height:19px;border-radius:50%;background:#fff;box-shadow:0 1px 3px rgba(0,0,0,.2)}
.switch.on{background:#4F6BED}.switch.on:after{left:19px}
.cb{width:18px;height:18px;border-radius:5px;border:1.5px solid #C3CADB;display:inline-block;background:#fff;flex:0 0 auto}
.progress{height:8px;border-radius:999px;background:#E8ECF5;overflow:hidden;margin:5px 0}
.bar{height:100%;border-radius:999px;background:linear-gradient(90deg,#4F6BED,#7C9BFF)}
.listBox{border:1px solid #E4E8F1;border-radius:13px;overflow:hidden;background:#fff}
.listRow{display:flex;align-items:center;gap:10px;padding:11px 12px;border-bottom:1px solid #EEF1F7}
.listRow:last-child{border-bottom:none}
.avatar{width:30px;height:30px;border-radius:10px;background:#E7ECFB;color:#4F6BED;font-size:12px;font-weight:700;display:flex;align-items:center;justify-content:center;flex:0 0 auto}
.grow{flex:1}.line{height:9px;border-radius:999px;background:#E6EAF3;margin:4px 0}.w70{width:70%}.w60{width:60%}.w45{width:45%}.w40{width:40%}
.fab{width:46px;height:46px;border-radius:50%;background:#4F6BED;color:#fff;display:inline-flex;align-items:center;justify-content:center;font-size:22px;font-weight:500;box-shadow:0 6px 14px rgba(79,107,237,.32);margin:6px 0}
.topbar{display:flex;align-items:center;min-height:42px;padding:8px 12px;background:#4F6BED;color:#fff;border-radius:10px;font-size:14px;font-weight:700;margin-bottom:8px}
.space{flex:0 0 auto;min-height:8px}
.panel{padding:10px;border:1px solid #E4E8F1;border-radius:10px;background:#FAFBFD}
.empty,.note{padding:14px;border-radius:12px;background:#F6F8FC;color:#6E778C;font-size:12px;line-height:18px;border:1px dashed #D5DCEB;}
.hint{font-size:11px;color:#8A92A6}
.classCard{background:#fff;border-radius:20px;padding:16px;box-shadow:0 12px 30px rgba(20,32,80,.1);border:1px solid rgba(20,32,80,.06);}
.classHead{display:flex;flex-direction:column;gap:4px;padding-bottom:10px;border-bottom:1px solid #EEF1F7}
.className{font-size:18px;font-weight:800;color:#1B2440;word-break:break-all}
.decl{font-size:11.5px;color:#7A8294;word-break:break-all}
.sectionTitle{font-size:11.5px;font-weight:700;color:#55607A;margin:13px 0 6px}
.chips{display:flex;flex-wrap:wrap;gap:6px}
.chip{font-size:11px;padding:4px 9px;border-radius:999px;background:#EEF2FF;color:#3E55C7;font-family:ui-monospace,Menlo,Consolas,monospace}
.literal{font-size:11.5px;color:#3C4560;padding:5px 9px;margin:4px 0;border-radius:8px;background:#F6F8FC;border-left:3px solid #4F6BED;word-break:break-word}
.foot{margin:12px auto 0;max-width:520px;font-size:11px;color:#8A92A6;display:flex;justify-content:space-between;gap:10px}
.src{margin:12px auto 0;max-width:520px;background:#121722;border-radius:16px;padding:12px 14px;color:#C9D3E8;}
.src summary{font-size:12px;font-weight:600;color:#9FB0D6;cursor:pointer;outline:none}
.src pre{margin:10px 0 0;white-space:pre;overflow:auto;font:11.5px/17px ui-monospace,Menlo,Consolas,monospace;color:#C9D3E8;}
</style></head><body>
<div class="head"><span class="badge">实时预览</span><div><div class="headTitle">${safeTitle}</div><div class="sub">${safeSub}</div></div></div>
<div class="stage">$bodyHtml</div>
<div class="foot"><span>由 Java/XML 源码解析生成 · 文件改动自动刷新</span><span>${when (tone) { "android" -> "Android"; "swing" -> "Swing"; "xml" -> "XML"; else -> "Class" }}</span></div>
<details class="src"><summary>查看 Java 源码（${source.lines().size} 行）</summary><pre>${safeSource}</pre></details>
</body></html>
        """.trimIndent()
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
