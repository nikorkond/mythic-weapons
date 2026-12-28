package com.mythicweapons.client;

import java.util.Set;
import net.minecraft.client.Minecraft;

/**
 * Who sees the mod's creative tab: only the mod's owner (and anyone in the dev game). For everyone else the tab is
 * empty, so the game hides it and its items are not in the creative search either (ModItems.TAB). Client only.
 */
public final class CreativeAccess {
    private static final Set<String> OWNERS = Set.of("nikorkon");

    private CreativeAccess() {}

    public static boolean allowed() {
        if (!net.minecraftforge.fml.loading.FMLEnvironment.production) return true;
        return OWNERS.contains(Minecraft.getInstance().getUser().getName().toLowerCase(java.util.Locale.ROOT));
    }
}
