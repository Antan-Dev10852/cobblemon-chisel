package antan.cobblemonchisel.client

import antan.cobblemonchisel.ChiselConfig
import antan.cobblemonchisel.Content
import antan.cobblemonchisel.OpenPayload
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry

object CobblemonChiselClient : ClientModInitializer {
    override fun onInitializeClient() {
        ClientPrefs.load()
        GhostPreview.register()
        RotateKey.register()
        StatueWorldRenderer.register()
        BuiltinItemRendererRegistry.INSTANCE.register(Content.STATUE_ITEM) { stack, _, matrices, consumers, light, _ ->
            val data = stack.get(Content.STATUE_DATA)
            if (data != null && ChiselConfig.current.itemModels) {
                StatueModelRenderer.renderItem(data, matrices, consumers, light)
            }
        }
        ClientPlayNetworking.registerGlobalReceiver(OpenPayload.ID) { payload, context ->
            context.client().setScreen(ChiselScreen(payload.pos, payload.data, payload.limits))
        }
    }
}
