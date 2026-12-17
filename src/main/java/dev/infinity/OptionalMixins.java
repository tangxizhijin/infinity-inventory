package dev.infinity;

import java.util.*;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;

/** No client mod classes are linked on a dedicated server or a plain client. */
public final class OptionalMixins implements IMixinConfigPlugin {
    @Override public List<String> getMixins() {
        FabricLoader loader = FabricLoader.getInstance();
        if (loader.getEnvironmentType() != EnvType.CLIENT || !loader.isModLoaded("litematica")) return List.of();
        var result = new ArrayList<>(List.of("PickSlots", "EasyLegacyMixin", "EasyPlaceMixin"));
        if (loader.getModContainer("litematica_printer").filter(mod ->
                mod.findPath("me/aleksilassila/litematica/printer/ActionHandler.class").isPresent()
                && mod.findPath("me/aleksilassila/litematica/printer/guides/Guide.class").isPresent()).isPresent()) {
            result.add("PrinterGuideMixin");
            result.add("PrinterQueueMixin");
        }
        return result;
    }
}
