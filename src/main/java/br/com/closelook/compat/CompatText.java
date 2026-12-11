package br.com.closelook.compat;

import net.minecraft.network.chat.Component;

/** Conversão de páginas em JSON (componentes de texto) para texto puro, sem falhar com dados ruins. */
public final class CompatText {
    private CompatText() {
    }

    public static boolean isJson(String s) {
        String t = s.stripLeading();
        return t.startsWith("{") || t.startsWith("[") || t.startsWith("\"");
    }

    public static String flatten(String page) {
        if (!isJson(page)) return page;
        try {
            Component c = Component.Serializer.fromJson(page);
            return c == null ? page : c.getString();
        } catch (RuntimeException e) {
            return page;
        }
    }
}
