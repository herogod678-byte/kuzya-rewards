package ru.kuzya.rewards;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/** Текст с цветами через &. */
final class T {
    private static final LegacyComponentSerializer L = LegacyComponentSerializer.legacyAmpersand();

    private T() {}

    static Component m(String s) {
        return L.deserialize(s);
    }

    static Component c(String s) {
        return L.deserialize(s).decoration(TextDecoration.ITALIC, false);
    }
}
