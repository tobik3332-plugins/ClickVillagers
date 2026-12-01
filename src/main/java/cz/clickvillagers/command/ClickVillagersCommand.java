package cz.clickvillagers.command;

import cz.clickvillagers.ClickVillagersPlugin;
import cz.clickvillagers.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class ClickVillagersCommand implements CommandExecutor, TabCompleter {

    private final ClickVillagersPlugin plugin;
    private final TextUtil textUtil;

    public ClickVillagersCommand(ClickVillagersPlugin plugin, TextUtil textUtil) {
        this.plugin = plugin;
        this.textUtil = textUtil;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("clickvillagers.admin")) {
            textUtil.send(sender, "messages.no-permission");
            return true;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            plugin.reloadPluginConfig();
            textUtil.send(sender, "messages.reloaded");
            return true;
        }

        textUtil.send(sender, "messages.usage-main");
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("clickvillagers.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            String input = args[0].toLowerCase(Locale.ROOT);
            if ("reload".startsWith(input)) {
                return List.of("reload");
            }
        }
        return List.of();
    }
}
