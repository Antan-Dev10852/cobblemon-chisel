package antan.cobblemonchisel.client

import antan.cobblemonchisel.CobblemonChisel
import net.minecraft.client.MinecraftClient
import net.minecraft.client.gui.DrawContext
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder
import net.minecraft.client.gui.widget.ClickableWidget
import net.minecraft.client.gui.widget.PressableWidget
import net.minecraft.client.gui.widget.SliderWidget
import net.minecraft.text.Text
import net.minecraft.util.Identifier

object Sprites {
    val PANEL = of("panel")
    val INSET = of("inset")
    val PREVIEW = of("preview")
    val BUTTON = of("button")
    val BUTTON_HOVER = of("button_hover")
    val BUTTON_DISABLED = of("button_disabled")
    val BUTTON_SELECTED = of("button_selected")
    val ROW = of("row")
    val ROW_HOVER = of("row_hover")
    val ROW_SELECTED = of("row_selected")
    val FIELD = of("field")
    val FIELD_FOCUSED = of("field_focused")
    val HANDLE = of("handle")
    val HANDLE_HOVER = of("handle_hover")
    val SCROLL_TRACK = of("scroll_track")
    val SCROLL_THUMB = of("scroll_thumb")

    val TITLE = of("title")
    val GRID = of("grid")
    val DISC = of("disc")
    private val types = setOf("normal", "fire", "water", "grass", "electric", "ice", "fighting", "poison", "ground", "flying", "psychic", "bug", "rock", "ghost", "dragon", "dark", "steel", "fairy")

    fun type(name: String): Identifier = of("type_" + if (name in types) name else "unknown")

    fun of(name: String): Identifier = CobblemonChisel.id(name)
}

private fun drawLabel(context: DrawContext, widget: ClickableWidget) {
    val renderer = MinecraftClient.getInstance().textRenderer
    var value = widget.message.string
    if (renderer.getWidth(value) > widget.width - 6) value = renderer.trimToWidth(value, widget.width - 12) + "..."
    val color = if (widget.active) 0xFFFFFF else 0x827C79
    context.drawCenteredTextWithShadow(renderer, value, widget.x + widget.width / 2, widget.y + (widget.height - 8) / 2, color)
}

class PngButton(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    text: Text,
    private val selected: Boolean,
    private val icon: Identifier?,
    private val action: () -> Unit
) : PressableWidget(x, y, width, height, text) {
    override fun onPress() {
        action()
    }

    override fun renderWidget(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val sprite = when {
            selected -> Sprites.BUTTON_SELECTED
            !active -> Sprites.BUTTON_DISABLED
            isSelected -> Sprites.BUTTON_HOVER
            else -> Sprites.BUTTON
        }
        context.drawGuiTexture(sprite, x, y, width, height)
        if (icon == null) {
            drawLabel(context, this)
        } else {
            context.drawGuiTexture(icon, x + (width - 9) / 2, y + (height - 9) / 2, 9, 9)
        }
    }

    override fun appendClickableNarrations(builder: NarrationMessageBuilder) {
        appendDefaultNarrations(builder)
    }
}

class ValueSlider(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    private val min: Float,
    private val max: Float,
    initial: Float,
    private val step: Float,
    private val label: (Float) -> Text,
    private val changed: (Float) -> Unit
) : SliderWidget(x, y, width, height, Text.empty(), if (max > min) ((initial - min) / (max - min)).toDouble().coerceIn(0.0, 1.0) else 0.0) {
    init {
        updateMessage()
    }

    private fun current(): Float {
        val raw = min + (max - min) * value.toFloat()
        return (Math.round(raw / step) * step).coerceIn(min, max)
    }

    fun show(number: Float) {
        value = if (max > min) ((number - min) / (max - min)).toDouble().coerceIn(0.0, 1.0) else 0.0
        updateMessage()
    }

    override fun updateMessage() {
        message = label(current())
    }

    override fun applyValue() {
        changed(current())
    }

    override fun renderWidget(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        context.drawGuiTexture(if (active) Sprites.INSET else Sprites.BUTTON_DISABLED, x, y, width, height)
        if (active) {
            val handle = if (isSelected) Sprites.HANDLE_HOVER else Sprites.HANDLE
            context.drawGuiTexture(handle, x + (value * (width - 6)).toInt(), y, 6, height)
        }
        drawLabel(context, this)
    }
}

class Dropdown(
    private val x: Int,
    anchorY: Int,
    private val width: Int,
    screenHeight: Int,
    private val options: List<Pair<String, String>>,
    private val current: String,
    private val chosen: (String) -> Unit
) {
    private val row = 14
    private val rows = minOf(options.size, 9, maxOf(1, (screenHeight - 8) / row))
    private val y = minOf(anchorY, screenHeight - rows * row - 4).coerceAtLeast(2)
    private var scroll = (options.indexOfFirst { it.first == current } - rows / 2).coerceIn(0, maxOf(0, options.size - rows))

    private fun contains(mouseX: Double, mouseY: Double) =
        mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + rows * row

    fun render(context: DrawContext, mouseX: Int, mouseY: Int) {
        val renderer = MinecraftClient.getInstance().textRenderer
        context.matrices.push()
        context.matrices.translate(0f, 0f, 500f)
        context.drawGuiTexture(Sprites.PANEL, x - 4, y - 4, width + 8, rows * row + 8)
        for (index in 0 until rows) {
            val option = options[scroll + index]
            val top = y + index * row
            val hovered = mouseX >= x && mouseX < x + width && mouseY >= top && mouseY < top + row
            val sprite = if (option.first == current) Sprites.ROW_SELECTED else if (hovered) Sprites.ROW_HOVER else Sprites.ROW
            context.drawGuiTexture(sprite, x, top, width, row)
            context.drawText(renderer, renderer.trimToWidth(option.second, width - 8), x + 4, top + 3, 0xFFFFFF, false)
        }
        if (options.size > rows) {
            val track = rows * row
            val thumb = maxOf(6, track * rows / options.size)
            context.drawGuiTexture(Sprites.SCROLL_THUMB, x + width - 3, y + (track - thumb) * scroll / (options.size - rows), 3, thumb)
        }
        context.matrices.pop()
    }

    fun click(mouseX: Double, mouseY: Double): Boolean {
        if (!contains(mouseX, mouseY)) return false
        options.getOrNull(scroll + ((mouseY - y) / row).toInt())?.let { chosen(it.first) }
        return true
    }

    fun scroll(amount: Double) {
        scroll = (scroll - Math.signum(amount).toInt()).coerceIn(0, maxOf(0, options.size - rows))
    }
}
