package antan.cobblemonchisel.client

import antan.cobblemonchisel.ChiselConfig
import antan.cobblemonchisel.ConfirmPayload
import antan.cobblemonchisel.Limits
import antan.cobblemonchisel.StatueData
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.gui.DrawContext
import net.minecraft.client.gui.screen.Screen
import net.minecraft.client.gui.tooltip.Tooltip
import net.minecraft.client.gui.widget.TextFieldWidget
import net.minecraft.client.sound.PositionedSoundInstance
import net.minecraft.registry.Registries
import net.minecraft.sound.SoundEvents
import net.minecraft.text.Text
import net.minecraft.util.Identifier
import net.minecraft.util.Util
import net.minecraft.util.math.BlockPos
import org.lwjgl.glfw.GLFW

class ChiselScreen(
    private val pos: BlockPos?,
    initial: StatueData,
    private val limits: Limits
) : Screen(Text.translatable("screen.cobblemonchisel.title")) {
    private val catalog = SpeciesCatalog.entries(limits.blacklist)
    private var filtered: List<CatalogEntry> = emptyList()
    private var data = initial
    private var search = ""
    private var mode = 0
    private var alphabetical = false
    private var typeFilter = ""
    private var generationFilter = ""
    private var transformTab = false
    private var scroll = 0
    private var formIndex = 0
    private var variantIndex = 0
    private var gender = ""
    private var shiny = "shiny" in initial.aspects
    private var extra = ""
    private var previewTurn = 0f
    private var zoom = 1f
    private var previewState = FloatingState()
    private val iconStates = HashMap<String, FloatingState>()
    private val openedAt = Util.getMeasuringTimeMs()
    private var draggingScroll = false
    private var draggingPreview = false
    private var dropdown: Dropdown? = null
    private val fields = ArrayList<TextFieldWidget>()
    private val headers = ArrayList<Triple<Text, Int, Int>>()

    private var left = 0
    private var top = 0
    private var panelWidth = 0
    private var panelHeight = 0
    private var listWidth = 128
    private var sideWidth = 132
    private val rowHeight = 22

    init {
        val entry = catalog.firstOrNull { it.id == initial.species } ?: catalog.minByOrNull { it.dex }
        if (entry != null && entry.id != initial.species) data = data.copy(species = entry.id)
        if (entry != null) restore(entry, initial.aspects)
        refilter()
    }

    private fun restore(entry: CatalogEntry, aspects: List<String>) {
        val remaining = aspects.toMutableList()
        remaining.remove("shiny")
        gender = listOf("male", "female").firstOrNull { it in remaining } ?: ""
        remaining.remove(gender)
        val forms = SpeciesCatalog.forms(entry.species)
        formIndex = forms.indices.reversed().firstOrNull { forms[it].aspects.isNotEmpty() && remaining.containsAll(forms[it].aspects) } ?: 0
        remaining.removeAll(forms[formIndex].aspects.toSet())
        val variants = SpeciesCatalog.variants(entry.species)
        variantIndex = variants.indexOfFirst { it.isNotEmpty() && it in remaining }.coerceAtLeast(0)
        remaining.remove(variants[variantIndex])
        extra = remaining.joinToString(" ")
    }

    private fun selected() = catalog.firstOrNull { it.id == data.species }

    private fun rebuildAspects() {
        val entry = selected() ?: return
        val aspects = LinkedHashSet<String>()
        aspects.addAll(SpeciesCatalog.forms(entry.species).getOrNull(formIndex)?.aspects ?: emptyList())
        SpeciesCatalog.variants(entry.species).getOrNull(variantIndex)?.takeIf { it.isNotEmpty() }?.let { aspects.add(it) }
        if (gender.isNotEmpty()) aspects.add(gender)
        if (shiny) aspects.add("shiny")
        aspects.addAll(extra.split(' ', ',').filter { it.isNotBlank() })
        data = data.copy(aspects = aspects.toList())
        previewState = FloatingState()
    }

    private fun refilter() {
        val query = search.trim().lowercase()
        val matches = catalog.filter {
            (query.isEmpty() || it.name.lowercase().contains(query) || it.id.contains(query) || it.dex.toString() == query.removePrefix("#")) &&
                (typeFilter.isEmpty() || typeFilter in it.types) &&
                (generationFilter.isEmpty() || it.generation == generationFilter) &&
                (mode != 1 || it.id in ClientPrefs.data.favorites) &&
                (mode != 2 || it.id in ClientPrefs.data.recent)
        }
        filtered = when {
            mode == 2 -> matches.sortedBy { ClientPrefs.data.recent.indexOf(it.id) }
            alphabetical -> matches.sortedBy { it.name.lowercase() }
            else -> matches.sortedWith(compareBy({ it.dex }, { it.id }))
        }
        scroll = 0
    }

    private fun text(key: String, vararg args: Any): Text = Text.translatable("screen.cobblemonchisel.$key", *args)

    private fun shorten(value: String, width: Int) =
        if (textRenderer.getWidth(value) <= width) value else textRenderer.trimToWidth(value, maxOf(0, width - 8)) + "..."

    private fun pretty(value: String) = value.replace('_', ' ').replaceFirstChar { it.uppercase() }

    private fun button(
        x: Int,
        y: Int,
        width: Int,
        label: Text,
        tip: String? = null,
        selected: Boolean = false,
        icon: String? = null,
        height: Int = 16,
        action: () -> Unit
    ): PngButton {
        val widget = PngButton(x, y, width, height, label, selected, icon?.let { Sprites.of(it) }, action)
        if (tip != null) widget.setTooltip(Tooltip.of(text("tip_$tip")))
        return addDrawableChild(widget)
    }

    private fun field(x: Int, y: Int, width: Int, hint: Text, value: String, changed: (String) -> Unit): TextFieldWidget {
        val widget = TextFieldWidget(textRenderer, x + 4, y + 4, width - 8, 10, hint)
        widget.setDrawsBackground(false)
        widget.setMaxLength(200)
        widget.setPlaceholder(hint)
        widget.text = value
        widget.setChangedListener { changed(it) }
        fields.add(widget)
        return addDrawableChild(widget)
    }

    private fun select(x: Int, y: Int, width: Int, label: Text, options: List<Pair<String, String>>, current: String, height: Int = 16, chosen: (String) -> Unit): PngButton =
        button(x, y, width, label, height = height) {
            dropdown = Dropdown(x, y + height, width, this.height, options, current) {
                chosen(it)
                dropdown = null
                clearAndInit()
            }
        }

    override fun init() {
        panelWidth = minOf(width - 4, 560)
        panelHeight = minOf(height - 4, 300)
        left = (width - panelWidth) / 2
        top = (height - panelHeight) / 2
        listWidth = if (panelWidth >= 480) 156 else if (panelWidth >= 400) 128 else 110
        sideWidth = if (panelWidth >= 480) 160 else if (panelWidth >= 400) 132 else 118
        fields.clear()
        headers.clear()
        initList()

        val sideX = left + panelWidth - sideWidth - 6
        button(sideX, top + 3, sideWidth / 2, text("tab_look"), selected = !transformTab, height = 15) {
            transformTab = false
            clearAndInit()
        }
        button(sideX + sideWidth / 2, top + 3, sideWidth / 2, text("tab_transform"), selected = transformTab, height = 15) {
            transformTab = true
            clearAndInit()
        }
        if (transformTab) initTransform(sideX, top + 22) else initLook(sideX, top + 22)

        val half = sideWidth / 2
        button(sideX, top + panelHeight - 24, half - 2, text("cancel"), height = 18) { close() }
        button(sideX + half + 2, top + panelHeight - 24, half - 2, text(if (pos == null) "create" else "save"), height = 18) { confirm() }
            .active = selected() != null

        button(previewRight() - 20, top + 26, 16, text("shiny"), "shiny", selected = shiny, icon = if (shiny) "shiny_on" else "shiny_off") {
            shiny = !shiny
            rebuildAspects()
            clearAndInit()
        }
        button(previewRight() - 20, top + 44, 16, text("reset_view"), "reset_view", icon = "reset") {
            previewTurn = 0f
            zoom = 1f
        }
    }

    private fun initList() {
        val x = left + 6
        field(x, top + 22, listWidth, text("search"), search) {
            search = it
            refilter()
        }
        val third = listWidth / 3
        listOf("all", "favorites", "recent").forEachIndexed { index, key ->
            button(x + third * index, top + 40, if (index == 2) listWidth - third * 2 else third, text(key), selected = mode == index) {
                mode = index
                refilter()
                clearAndInit()
            }
        }
        button(x, top + 58, 18, text("sort_dex"), "sort", icon = if (alphabetical) "sort_name" else "sort_dex") {
            alphabetical = !alphabetical
            refilter()
            clearAndInit()
        }
        val half = (listWidth - 18) / 2
        val types = listOf("" to text("any_type").string) + catalog.flatMap { it.types }.distinct().sorted().map { it to pretty(it) }
        select(x + 18, top + 58, half, if (typeFilter.isEmpty()) text("type") else Text.literal(shorten(pretty(typeFilter), half - 4)), types, typeFilter) {
            typeFilter = it
            refilter()
        }
        val generations = listOf("" to text("any_generation").string) + catalog.map { it.generation }.filter { it.isNotEmpty() }.distinct()
            .sortedBy { it.removePrefix("gen").takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
            .map { it to pretty(it) }
        val rest = listWidth - 18 - half
        select(x + 18 + half, top + 58, rest, if (generationFilter.isEmpty()) text("generation") else Text.literal(pretty(generationFilter)), generations, generationFilter) {
            generationFilter = it
            refilter()
        }
    }

    private fun step(sections: Int) = ((panelHeight - 50 - sections * 11) / 7).coerceIn(15, 22)

    private fun header(key: String, x: Int, y: Int): Int {
        headers.add(Triple(text(key), x, y + 1))
        return y + 11
    }

    private fun initLook(x: Int, start: Int) {
        val entry = selected() ?: return
        val step = step(2)
        val h = (step - 2).coerceAtMost(18)
        var y = header("section_appearance", x, start)
        val forms = SpeciesCatalog.forms(entry.species)
        select(x, y, sideWidth, text("form", shorten(forms.getOrNull(formIndex)?.name ?: "Normal", sideWidth - 40)), forms.indices.map { it.toString() to forms[it].name }, formIndex.toString(), h) {
            formIndex = it.toInt()
            rebuildAspects()
        }.active = forms.size > 1
        y += step
        val variants = SpeciesCatalog.variants(entry.species)
        val variant = variants.getOrNull(variantIndex) ?: ""
        select(x, y, sideWidth, text("variant", shorten(variant.ifEmpty { "-" }, sideWidth - 50)), variants.indices.map { it.toString() to variants[it].ifEmpty { "-" } }, variantIndex.toString(), h) {
            variantIndex = it.toInt()
            rebuildAspects()
        }.active = variants.size > 1
        y += step
        val third = sideWidth / 3
        listOf("" to "genderless", "male" to "male", "female" to "female").forEachIndexed { index, (value, icon) ->
            button(x + third * index, y, if (index == 2) sideWidth - third * 2 else third, text("gender_$icon"), "gender_$icon", selected = gender == value, icon = icon, height = h) {
                gender = value
                rebuildAspects()
                clearAndInit()
            }
        }
        y += step
        field(x, y, sideWidth, text("aspects"), extra) {
            extra = it
            rebuildAspects()
        }
        y = header("section_animation", x, y + step)
        val poses = listOf("" to text("auto").string) + StatueModelRenderer.poses(data).map { it to it }
        select(x, y, sideWidth, text("pose", shorten(data.pose.ifEmpty { text("auto").string }, sideWidth - 40)), poses, data.pose, h) {
            data = data.copy(pose = it)
            previewState = FloatingState()
        }
        y += step
        button(x, y, 20, text(if (data.frozen) "frozen" else "animated"), "freeze", icon = if (data.frozen) "pause" else "play", height = h) {
            data = data.copy(frozen = !data.frozen)
            clearAndInit()
        }
        addDrawableChild(ValueSlider(x + 22, y, sideWidth - 22, h, 0f, limits.maxFrame.toFloat(), data.frame, 1f, { text("frame", it.toInt()) }) {
            data = data.copy(frame = it)
        }).active = data.frozen
    }

    private fun numberRow(x: Int, y: Int, h: Int, key: String, min: Float, max: Float, value: Float, step: Float, format: (Float) -> String, apply: (Float) -> Unit) {
        var syncing = false
        var input: TextFieldWidget? = null
        val slider = addDrawableChild(ValueSlider(x, y, sideWidth - 44, h, min, max, value, step, { text(key, format(it)) }) {
            apply(it)
            syncing = true
            input?.text = format(it)
            syncing = false
        })
        input = field(x + sideWidth - 42, y + (h - 16) / 2, 42, Text.empty(), format(value)) { typed ->
            val number = typed.replace(',', '.').toFloatOrNull()
            if (!syncing && number != null && number.isFinite() && number >= min && number <= max) {
                apply(number)
                slider.show(number)
            }
        }
    }

    private fun initTransform(x: Int, start: Int) {
        fun decimal(value: Float) = String.format(java.util.Locale.ROOT, "%.2f", value)
        val step = step(3)
        val h = (step - 2).coerceAtMost(18)
        var y = header("section_size", x, start)
        numberRow(x, y, h, "scale", limits.minScale, limits.maxScale, data.scale, 0.05f, ::decimal) { data = data.copy(scale = it) }
        y += step
        numberRow(x, y, h, "rotation", 0f, 359f, data.yaw, 1f, { it.toInt().toString() }) { data = data.copy(yaw = it) }
        y = header("section_offset", x, y + step)
        addDrawableChild(ValueSlider(x, y, sideWidth, h, -limits.horizontal, limits.horizontal, data.offsetX, 0.05f, { text("offset_x", decimal(it)) }) {
            data = data.copy(offsetX = it)
        })
        y += step
        addDrawableChild(ValueSlider(x, y, sideWidth, h, limits.minVertical, limits.maxVertical, data.offsetY, 0.05f, { text("offset_y", decimal(it)) }) {
            data = data.copy(offsetY = it)
        })
        y += step
        addDrawableChild(ValueSlider(x, y, sideWidth, h, -limits.horizontal, limits.horizontal, data.offsetZ, 0.05f, { text("offset_z", decimal(it)) }) {
            data = data.copy(offsetZ = it)
        })
        y = header("section_pedestal", x, y + step)
        val pedestals = listOf("" to text("none").string) + limits.pedestals.mapNotNull { id ->
            Identifier.tryParse(id)?.let { id to Registries.BLOCK.get(it).name.string }
        }
        val current = pedestals.firstOrNull { it.first == data.pedestal }?.second ?: text("none").string
        select(x, y, sideWidth, Text.literal(shorten(current, sideWidth - 8)), pedestals, data.pedestal, h) {
            data = data.copy(pedestal = it)
        }
        y += step
        button(x, y, sideWidth, text("reset"), height = h) {
            data = data.copy(scale = 1f.coerceIn(limits.minScale, limits.maxScale), yaw = 0f, offsetX = 0f, offsetY = 0f, offsetZ = 0f, pedestal = "")
            clearAndInit()
        }
    }

    private fun confirm() {
        if (selected() == null) return
        ClientPrefs.remember(data.species)
        ClientPlayNetworking.send(ConfirmPayload(pos, data))
        close()
    }

    private fun choose(entry: CatalogEntry) {
        data = data.copy(species = entry.id, pose = "", frame = 0f)
        formIndex = 0
        variantIndex = 0
        gender = ""
        extra = ""
        rebuildAspects()
        clearAndInit()
    }

    private fun click() {
        client?.soundManager?.play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1f))
    }

    private fun listTop() = top + 78

    private fun visibleRows() = maxOf(1, (panelHeight - 84) / rowHeight)

    private fun previewLeft() = left + listWidth + 12

    private fun previewRight() = left + panelWidth - sideWidth - 12

    override fun renderBackground(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        super.renderBackground(context, mouseX, mouseY, delta)
        context.drawGuiTexture(Sprites.PANEL, left, top, panelWidth, panelHeight)
        context.drawGuiTexture(Sprites.TITLE, left + 3, top + 3, listWidth + 6, 16)
        context.drawGuiTexture(Sprites.INSET, left + 4, listTop() - 2, listWidth + 4, visibleRows() * rowHeight + 4)
        val width = previewRight() - previewLeft()
        context.drawGuiTexture(Sprites.PREVIEW, previewLeft(), top + 6, width, panelHeight - 12)
        context.drawGuiTexture(Sprites.GRID, previewLeft() + 2, top + 8, width - 4, panelHeight - 16)
        val disc = minOf(96, width - 12)
        context.drawGuiTexture(Sprites.DISC, previewLeft() + (width - disc) / 2, top + panelHeight - 48, disc, 24)
        fields.forEach {
            val sprite = if (it.isFocused) Sprites.FIELD_FOCUSED else Sprites.FIELD
            context.drawGuiTexture(sprite, it.x - 4, it.y - 4, it.width + 8, 16)
        }
    }

    override fun render(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val open = dropdown
        val x = if (open == null) mouseX else -1000
        val y = if (open == null) mouseY else -1000
        super.render(context, x, y, delta)
        context.drawCenteredTextWithShadow(textRenderer, title, left + 6 + listWidth / 2, top + 7, 0xF0E8E4)
        headers.forEach { context.drawText(textRenderer, it.first, it.second, it.third, 0xFFFF7A6E.toInt(), true) }
        val time = (Util.getMeasuringTimeMs() - openedAt) / 50f
        drawList(context, x, y, time)
        drawPreview(context, time)
        open?.render(context, mouseX, mouseY)
    }

    private fun drawList(context: DrawContext, mouseX: Int, mouseY: Int, time: Float) {
        val x = left + 6
        if (filtered.isEmpty()) {
            context.drawText(textRenderer, text("empty"), x + 4, listTop() + 6, 0xA0A0A0, false)
            return
        }
        val rows = visibleRows()
        val icons = ChiselConfig.current.listIcons
        for (row in 0 until rows) {
            val entry = filtered.getOrNull(scroll + row) ?: break
            val y = listTop() + row * rowHeight
            val hovered = mouseX >= x && mouseX < x + listWidth && mouseY >= y && mouseY < y + rowHeight
            val sprite = if (entry.id == data.species) Sprites.ROW_SELECTED else if (hovered) Sprites.ROW_HOVER else Sprites.ROW
            context.drawGuiTexture(sprite, x, y, listWidth - 6, rowHeight - 1)
            if (icons) {
                context.enableScissor(x + 1, y + 1, x + 22, y + rowHeight - 2)
                val icon = StatueData.DEFAULT.copy(species = entry.id)
                StatueModelRenderer.draw(context, icon, iconStates.getOrPut(entry.id) { FloatingState() }, 0f, x + 11f, y + 19f, 17f, 25f, 10f)
                context.disableScissor()
            }
            val textX = if (icons) x + 25 else x + 4
            val space = x + listWidth - 20 - textX
            context.drawText(textRenderer, shorten(entry.name, space), textX, y + 2, 0xFFFFFF, false)
            context.drawText(textRenderer, "#%04d".format(entry.dex), textX, y + 12, 0xC8C1BD, false)
            val star = if (entry.id in ClientPrefs.data.favorites) "star" else "star_off"
            context.drawGuiTexture(Sprites.of(star), x + listWidth - 18, y + 6, 9, 9)
        }
        if (filtered.size > rows) {
            val track = rows * rowHeight
            val thumb = maxOf(8, track * rows / filtered.size)
            val offset = (track - thumb) * scroll / (filtered.size - rows)
            context.drawGuiTexture(Sprites.SCROLL_TRACK, x + listWidth - 5, listTop(), 6, track)
            context.drawGuiTexture(Sprites.SCROLL_THUMB, x + listWidth - 5, listTop() + offset, 6, thumb)
        }
    }

    private fun drawPreview(context: DrawContext, time: Float) {
        val entry = selected() ?: return
        val x1 = previewLeft()
        val x2 = previewRight()
        val center = (x1 + x2) / 2
        context.drawCenteredTextWithShadow(textRenderer, shorten(entry.name, x2 - x1 - 6), center, top + 12, 0xFFFFFF)
        val badge = minOf(52, (x2 - x1 - 30) / 2)
        var badgeX = center - (entry.types.size * (badge + 2) - 2) / 2
        entry.types.forEach {
            context.drawGuiTexture(Sprites.type(it), badgeX, top + 23, badge, 12)
            context.drawCenteredTextWithShadow(textRenderer, shorten(pretty(it), badge - 2), badgeX + badge / 2, top + 25, 0xFFFFFF)
            badgeX += badge + 2
        }
        context.enableScissor(x1 + 2, top + 37, x2 - 2, top + panelHeight - 20)
        val size = minOf((x2 - x1) * 0.7f, (panelHeight - 90) * 0.85f) * zoom
        val ticks = if (data.frozen) data.frame else time * ChiselConfig.current.animationSpeed
        StatueModelRenderer.draw(context, data, previewState, ticks, center.toFloat(), top + panelHeight - 36f, size, data.yaw + previewTurn, 10f)
        context.disableScissor()
        context.drawCenteredTextWithShadow(textRenderer, shorten(text("drag").string, x2 - x1 - 4), center, top + panelHeight - 17, 0xA29B97)
    }

    private fun inPreview(mouseX: Double, mouseY: Double) =
        mouseX > previewLeft() && mouseX < previewRight() && mouseY > top + 6 && mouseY < top + panelHeight - 6

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        dropdown?.let {
            if (it.click(mouseX, mouseY)) click() else dropdown = null
            return true
        }
        if (super.mouseClicked(mouseX, mouseY, button)) return true
        if (button != 0) return false
        val x = left + 6
        val inRows = mouseY >= listTop() && mouseY < listTop() + visibleRows() * rowHeight
        if (inRows && mouseX >= x + listWidth - 6 && mouseX <= x + listWidth + 2) {
            draggingScroll = true
            scrollTo(mouseY)
            return true
        }
        if (inRows && mouseX >= x && mouseX < x + listWidth - 6) {
            val entry = filtered.getOrNull(scroll + ((mouseY - listTop()) / rowHeight).toInt()) ?: return false
            click()
            if (mouseX >= x + listWidth - 21) {
                ClientPrefs.toggleFavorite(entry.id)
                if (mode == 1) refilter()
            } else {
                choose(entry)
            }
            return true
        }
        draggingPreview = inPreview(mouseX, mouseY)
        return draggingPreview
    }

    private fun scrollTo(mouseY: Double) {
        val fraction = ((mouseY - listTop()) / (visibleRows() * rowHeight)).coerceIn(0.0, 1.0)
        scroll = Math.round(fraction * maxOf(0, filtered.size - visibleRows())).toInt()
    }

    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, deltaX: Double, deltaY: Double): Boolean {
        if (draggingScroll) {
            scrollTo(mouseY)
            return true
        }
        if (draggingPreview) {
            previewTurn += deltaX.toFloat()
            return true
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY)
    }

    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
        draggingScroll = false
        draggingPreview = false
        return super.mouseReleased(mouseX, mouseY, button)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, horizontalAmount: Double, verticalAmount: Double): Boolean {
        dropdown?.let {
            it.scroll(verticalAmount)
            return true
        }
        if (mouseX >= left && mouseX < left + listWidth + 8) {
            scroll = (scroll - Math.signum(verticalAmount).toInt() * 2).coerceIn(0, maxOf(0, filtered.size - visibleRows()))
            return true
        }
        if (inPreview(mouseX, mouseY)) {
            zoom = (zoom + verticalAmount.toFloat() * 0.1f).coerceIn(0.5f, 2f)
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount)
    }

    private fun move(amount: Int) {
        if (filtered.isEmpty()) return
        val current = filtered.indexOfFirst { it.id == data.species }
        val index = if (current < 0) 0 else (current + amount).coerceIn(0, filtered.lastIndex)
        val searching = focused === fields.firstOrNull()
        if (index < scroll) scroll = index
        if (index >= scroll + visibleRows()) scroll = index - visibleRows() + 1
        choose(filtered[index])
        if (searching) setFocused(fields.firstOrNull())
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (dropdown != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) dropdown = null
            return true
        }
        when (keyCode) {
            GLFW.GLFW_KEY_UP -> move(-1)
            GLFW.GLFW_KEY_DOWN -> move(1)
            GLFW.GLFW_KEY_PAGE_UP -> move(-visibleRows())
            GLFW.GLFW_KEY_PAGE_DOWN -> move(visibleRows())
            GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (focused is PngButton) return super.keyPressed(keyCode, scanCode, modifiers)
                confirm()
            }
            GLFW.GLFW_KEY_D -> {
                if (!hasControlDown()) return super.keyPressed(keyCode, scanCode, modifiers)
                ClientPrefs.toggleFavorite(data.species)
                if (mode == 1) refilter()
            }
            else -> return super.keyPressed(keyCode, scanCode, modifiers)
        }
        return true
    }

    override fun shouldPause() = false
}
