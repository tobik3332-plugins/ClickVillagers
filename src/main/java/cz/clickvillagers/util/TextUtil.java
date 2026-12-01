package cz.clickvillagers.util;

import cz.clickvillagers.ClickVillagersPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextUtil {

    private static final Pattern HEX_AMPERSAND_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final Pattern HEX_BRACKET_PATTERN = Pattern.compile("<#([A-Fa-f0-9]{6})>");
    private static final LegacyComponentSerializer LEGACY_AMPERSAND = LegacyComponentSerializer.legacyAmpersand();
    private static final LegacyComponentSerializer LEGACY_SECTION = LegacyComponentSerializer.legacySection();
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private final ClickVillagersPlugin plugin;

    public TextUtil(ClickVillagersPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        // Není potřeba žádný stav ani přepínač v configu
    }

    public Component parse(String raw) {
        return parse(raw, Map.of());
    }

    public Component parse(String raw, Map<String, String> placeholders) {
        if (raw == null || raw.isEmpty()) {
            return Component.empty().decoration(TextDecoration.ITALIC, false);
        }

        String text = raw;
        if (text.contains("{prefix}")) {
            String prefix = plugin.getConfig().getString("messages.prefix", "");
            text = text.replace("{prefix}", prefix != null ? prefix : "");
        }

        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            text = text.replace(entry.getKey(), entry.getValue());
        }

        text = HEX_AMPERSAND_PATTERN.matcher(text).replaceAll("<#$1>");
        text = convertLegacyToMiniMessage(text);

        Component component;
        if (containsMiniMessageTags(text)) {
            component = MINI_MESSAGE.deserialize(text);
        } else {
            String withHex = translateHexToSection(rawWithPlaceholders(raw, placeholders));
            Component parsedAmp = LEGACY_AMPERSAND.deserialize(withHex);
            component = LEGACY_SECTION.deserialize(LEGACY_SECTION.serialize(parsedAmp));
        }

        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private String rawWithPlaceholders(String raw, Map<String, String> placeholders) {
        String text = raw;
        if (text.contains("{prefix}")) {
            String prefix = plugin.getConfig().getString("messages.prefix", "");
            text = text.replace("{prefix}", prefix != null ? prefix : "");
        }
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            text = text.replace(entry.getKey(), entry.getValue());
        }
        return text;
    }

    private boolean containsMiniMessageTags(String input) {
        return input.indexOf('<') != -1 && input.indexOf('>') > input.indexOf('<');
    }

    public List<Component> parseList(List<String> lines, Map<String, String> placeholders) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        List<Component> result = new ArrayList<>(lines.size());
        for (String line : lines) {
            result.add(parse(line, placeholders));
        }
        return result;
    }

    public void send(CommandSender target, String path) {
        send(target, path, Map.of());
    }

    public void send(CommandSender target, String path, Map<String, String> placeholders) {
        String raw = plugin.getConfig().getString(path, "");
        if (raw == null || raw.isEmpty()) {
            return;
        }
        target.sendMessage(parse(raw, placeholders));
    }

    private String translateHexToSection(String input) {
        String result = replaceHexPattern(HEX_AMPERSAND_PATTERN, input);
        result = replaceHexPattern(HEX_BRACKET_PATTERN, result);
        return result;
    }

    private String replaceHexPattern(Pattern pattern, String input) {
        Matcher matcher = pattern.matcher(input);
        StringBuilder buffer = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder replacement = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                replacement.append('§').append(c);
            }
            matcher.appendReplacement(buffer, replacement.toString());
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    private String convertLegacyToMiniMessage(String input) {
        return input
                .replace("&0", "<black>")
                .replace("&1", "<dark_blue>")
                .replace("&2", "<dark_green>")
                .replace("&3", "<dark_aqua>")
                .replace("&4", "<dark_red>")
                .replace("&5", "<dark_purple>")
                .replace("&6", "<gold>")
                .replace("&7", "<gray>")
                .replace("&8", "<dark_gray>")
                .replace("&9", "<blue>")
                .replace("&a", "<green>")
                .replace("&b", "<aqua>")
                .replace("&c", "<red>")
                .replace("&d", "<light_purple>")
                .replace("&e", "<yellow>")
                .replace("&f", "<white>")
                .replace("&l", "<bold>")
                .replace("&m", "<strikethrough>")
                .replace("&n", "<underlined>")
                .replace("&o", "<italic>")
                .replace("&k", "<obfuscated>")
                .replace("&r", "<reset>");
    }
}
