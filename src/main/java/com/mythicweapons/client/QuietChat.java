package com.mythicweapons.client;

import java.lang.reflect.Method;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;

/**
 * A line put in chat as if it came long ago: it does not pop up over the game (closed chat only shows the last 10 s),
 * but it is there to reread when chat is opened. Used for the Blood Ring's hints, already shown on screen.
 */
public final class QuietChat {
    /** ChatComponent's private addMessage(Component, MessageSignature, int addedTime, GuiMessageTag, boolean onlyTrim),
     *  found by its parameters, so it works with any names (dev game or released jar). */
    private static Method addAt;
    private static boolean looked;

    private QuietChat() {}

    public static void add(Component text) {
        Minecraft mc = Minecraft.getInstance();
        ChatComponent chat = mc.gui.getChat();
        Method m = method();
        if (m != null) {
            try {
                m.invoke(chat, text, null, mc.gui.getGuiTicks() - 1000, null, false);
                return;
            } catch (ReflectiveOperationException | RuntimeException e) {
                addAt = null;
            }
        }
        chat.addMessage(text); // could not do it quietly: plain chat line
    }

    private static Method method() {
        if (looked) return addAt;
        looked = true;
        for (Method m : ChatComponent.class.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 5 && p[0] == Component.class && p[1] == MessageSignature.class && p[2] == int.class
                    && p[3] == GuiMessageTag.class && p[4] == boolean.class) {
                m.setAccessible(true);
                addAt = m;
                break;
            }
        }
        return addAt;
    }
}
