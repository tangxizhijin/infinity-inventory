package dev.infinity.mixin;

import com.mojang.serialization.Codec;
import dev.infinity.Counts;
import dev.infinity.Session;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LivingEntity.class)
public abstract class EquipmentMixin {
    @Redirect(method={"addAdditionalSaveData", "readAdditionalSaveData"},
            at=@At(value="FIELD", target="Lnet/minecraft/world/entity/EntityEquipment;CODEC:Lcom/mojang/serialization/Codec;"),
            require=2)
    private Codec<EntityEquipment> equipmentCodec() {
        return (Object)this instanceof Player && Session.enabled() ? Counts.PLAYER_EQUIPMENT : EntityEquipment.CODEC;
    }
}
