package dev.infinity.mixin;

import dev.infinity.Session;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Connection.class)
public abstract class ConnectionMixin implements Session.Link {
    @Unique private volatile boolean infinity$menus;
    public void infinity$announce() { infinity$menus = true; }
    public boolean infinity$supported() { return infinity$menus; }
}
