package antan.cobblemonchisel.client

import antan.cobblemonchisel.CobblemonChisel
import antan.cobblemonchisel.Footprint
import net.minecraft.registry.Registries
import antan.cobblemonchisel.StatueData
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState
import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel
import com.cobblemon.mod.common.client.render.models.blockbench.repository.RenderContext
import com.cobblemon.mod.common.client.render.models.blockbench.repository.VaryingModelRepository
import com.cobblemon.mod.common.entity.PoseType
import net.minecraft.client.render.DiffuseLighting
import net.minecraft.client.render.LightmapTextureManager
import net.minecraft.client.render.OverlayTexture
import net.minecraft.client.render.RenderLayer
import net.minecraft.client.render.VertexConsumerProvider
import net.minecraft.client.MinecraftClient
import net.minecraft.client.gui.DrawContext
import net.minecraft.client.util.math.MatrixStack
import net.minecraft.util.Identifier
import net.minecraft.util.math.RotationAxis

object StatueModelRenderer {
    private val failed = HashSet<String>()
    private val itemStates = HashMap<StatueData, FloatingState>()

    private fun poser(id: Identifier, data: StatueData, state: FloatingState): PosableModel {
        state.currentAspects = data.aspects.toSet()
        return VaryingModelRepository.getPoser(id, state)
    }

    fun poses(data: StatueData): List<String> {
        val id = data.speciesId() ?: return emptyList()
        return try {
            poser(id, data, FloatingState()).poses.keys.sorted()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun poseName(model: PosableModel, state: FloatingState, requested: String): String? {
        if (requested in model.poses) return requested
        return model.poses.entries.firstOrNull { PoseType.STAND in it.value.poseTypes && it.value.isSuitable(state) }?.key
            ?: model.poses.entries.firstOrNull { PoseType.PROFILE in it.value.poseTypes }?.key
            ?: model.poses.keys.firstOrNull()
    }

    private fun report(data: StatueData, stage: String, error: Exception) {
        if (failed.add(data.species + " " + data.aspects + " " + stage)) {
            CobblemonChisel.LOGGER.error("Could not render statue of {} {} at stage {}", data.species, data.aspects, stage, error)
        }
    }

    private fun attempt(data: StatueData, stage: String, recover: () -> Unit = {}, action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            report(data, stage, e)
            recover()
        }
    }

    fun render(
        data: StatueData,
        state: FloatingState,
        ticks: Float,
        matrices: MatrixStack,
        consumers: VertexConsumerProvider,
        light: Int,
        yaw: Float,
        scale: Float,
        tint: Int = -1
    ) {
        val id = data.speciesId() ?: return
        val species = data.resolveSpecies() ?: return
        matrices.push()
        try {
            val model = poser(id, data, state)
            val texture = VaryingModelRepository.getTexture(id, state)
            val aspects = state.currentAspects
            val baseScale = species.getForm(aspects).baseScale
            val context = RenderContext()
            context.put(RenderContext.TEXTURE, texture)
            context.put(RenderContext.SCALE, baseScale)
            context.put(RenderContext.SPECIES, id)
            context.put(RenderContext.ASPECTS, aspects)
            context.put(RenderContext.RENDER_STATE, RenderContext.RenderState.WORLD)
            context.put(RenderContext.POSABLE_STATE, state)
            context.put(RenderContext.DO_QUIRKS, false)
            model.context = context
            state.currentModel = model
            state.currentPose = null
            attempt(data, "pose") {
                state.updatePartialTicks(ticks - state.animationSeconds * 20f)
                state.currentPose = poseName(model, state, data.pose)
            }

            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - yaw))
            val total = scale * baseScale
            matrices.scale(total, total, total)
            matrices.scale(-1f, -1f, 1f)

            attempt(data, "animation", { model.setDefault() }) {
                model.applyAnimations(null, state, 0f, 0f, 0f, 0f, 0f)
            }
            val layer = if (tint == -1) RenderLayer.getEntityCutout(texture) else RenderLayer.getEntityTranslucentCull(texture)
            val buffer = consumers.getBuffer(layer)
            var drawn = false
            attempt(data, "layers") {
                model.withLayerContext(consumers, state, VaryingModelRepository.getLayers(id, state)) {
                    model.render(context, matrices, buffer, light, OverlayTexture.DEFAULT_UV, tint)
                    drawn = true
                }
            }
            if (!drawn) model.render(context, matrices, consumers.getBuffer(layer), light, OverlayTexture.DEFAULT_UV, tint)
            model.setDefault()
        } catch (e: Exception) {
            report(data, "model", e)
        } finally {
            matrices.pop()
        }
    }

    fun renderStatue(
        data: StatueData,
        state: FloatingState,
        ticks: Float,
        matrices: MatrixStack,
        consumers: VertexConsumerProvider,
        light: Int,
        tint: Int = -1
    ) {
        val lift = Footprint.pedestalHeight(data)
        matrices.push()
        val blockId = Identifier.tryParse(data.pedestal)
        if (lift > 0f && blockId != null && tint == -1) {
            val width = Footprint.width(data)
            matrices.push()
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-data.yaw))
            matrices.translate(-width / 2.0, 0.0, -width / 2.0)
            matrices.scale(width, lift, width)
            MinecraftClient.getInstance().blockRenderManager.renderBlockAsEntity(
                Registries.BLOCK.get(blockId).defaultState, matrices, consumers, light, OverlayTexture.DEFAULT_UV
            )
            matrices.pop()
        }
        matrices.translate(0.0, lift.toDouble(), 0.0)
        render(data, state, ticks, matrices, consumers, light, data.yaw, data.scale, tint)
        matrices.pop()
    }

    private fun height(data: StatueData): Float {
        val species = data.resolveSpecies() ?: return 1f
        val form = species.getForm(data.aspects.toSet())
        return maxOf(form.hitbox.height(), form.hitbox.width(), 0.4f) * form.baseScale
    }

    fun draw(context: DrawContext, data: StatueData, state: FloatingState, ticks: Float, centerX: Float, bottomY: Float, size: Float, yaw: Float, pitch: Float) {
        val shown = data.copy(scale = 1f, yaw = yaw + 180f)
        val pixels = size / (height(data) + Footprint.pedestalHeight(data))
        val matrices = context.matrices
        val consumers = MinecraftClient.getInstance().bufferBuilders.entityVertexConsumers
        context.draw()
        matrices.push()
        matrices.translate(centerX.toDouble(), bottomY.toDouble(), 150.0)
        matrices.scale(pixels, pixels, -pixels)
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180f))
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch))
        DiffuseLighting.disableGuiDepthLighting()
        renderStatue(shown, state, ticks, matrices, consumers, LightmapTextureManager.MAX_LIGHT_COORDINATE)
        consumers.draw()
        DiffuseLighting.enableGuiDepthLighting()
        matrices.pop()
    }

    fun renderItem(data: StatueData, matrices: MatrixStack, consumers: VertexConsumerProvider, light: Int) {
        if (itemStates.size > 256) itemStates.clear()
        val state = itemStates.getOrPut(data) { FloatingState() }
        val fit = 0.9f / (height(data) + Footprint.pedestalHeight(data))
        matrices.push()
        matrices.translate(0.5, 0.05, 0.5)
        renderStatue(data.copy(scale = fit, yaw = 25f), state, data.frame, matrices, consumers, light)
        matrices.pop()
    }
}
