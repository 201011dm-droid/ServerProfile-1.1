package dev.didar.serverprofiles;

import dev.didar.serverprofiles.net.ProfileNetwork;
import dev.didar.serverprofiles.server.ProfileServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

/** Common entry point. Must never reference client-only classes. */
@Mod(ServerProfiles.MOD_ID)
public final class ServerProfiles {
    public static final String MOD_ID = "serverprofiles";

    public ServerProfiles(IEventBus modBus) {
        modBus.addListener(ProfileNetwork::register);
        ProfileServer.register(NeoForge.EVENT_BUS);
    }
}
