package com.mythicweapons.item;

import java.util.Map;

/**
 * Colours of one weapon's interface: item tooltip, stats screen, Power bar. All ARGB. No client-only
 * classes here, so the item can use it for its tooltip text.
 *
 * @param title        name, labels
 * @param accent       bars, ability keys
 * @param dark         empty bars, dividers
 * @param light        highlight on top of filled bars
 * @param lore         muted text (legend, stat labels)
 * @param tooltipBg    tooltip background
 * @param borderTop    tooltip border, top of the gradient
 * @param borderBottom tooltip border, bottom of the gradient
 */
public record WeaponTheme(int title, int accent, int dark, int light, int lore,
                          int tooltipBg, int borderTop, int borderBottom) {
    /** Colours of tier II and III (tier I uses the weapon's accent). */
    public static final int TIER2 = 0xFFFFD54A, TIER3 = 0xFFFF7B3A;

    private static final Map<String, WeaponTheme> THEMES = Map.of(
            "rootspear", new WeaponTheme(0xFFB6F07C, 0xFF55B443, 0xFF1F3A18, 0xFFB6F07C, 0xFF86A070,
                    0xF0070F06, 0xE055B443, 0xE0254A16),
            "crimson_cleaver", new WeaponTheme(0xFFFF8A78, 0xFFD0303A, 0xFF3A0A10, 0xFFFF8A78, 0xFFB07870,
                    0xF0120306, 0xE0E3443F, 0xE0C4902C),
            "void_edge", new WeaponTheme(0xFFD2B8FF, 0xFF3FD6D2, 0xFF241050, 0xFFAEFCF1, 0xFF9686BC,
                    0xF0080413, 0xE09A6CF2, 0xE03FD6D2),
            "storm_hammer", new WeaponTheme(0xFFFFF07A, 0xFFEAB92A, 0xFF2F3644, 0xFFFFF07A, 0xFF9FAABB,
                    0xF00B0E13, 0xE0EAB92A, 0xE06D798E));

    /** Colour that marks the tier: the weapon's accent at I, gold at II, flame orange at III. */
    public int tierColor(int tier) {
        return tier >= 3 ? TIER3 : tier == 2 ? TIER2 : accent;
    }

    public static WeaponTheme of(String weaponId) {
        return THEMES.getOrDefault(weaponId, THEMES.get("void_edge"));
    }
}
