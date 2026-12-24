package dev.portalix.gametest.world.mixin;

import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Connection.class)
public interface ChannelAccess {
  @Accessor("channel")
  Channel portalix$channel();
}
