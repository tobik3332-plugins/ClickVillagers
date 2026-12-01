package cz.clickvillagers.command;

import cz.clickvillagers.ClickVillagersPlugin;
import cz.clickvillagers.gui.VillagerGuiManager;
import cz.clickvillagers.manager.VillagerManager;
import cz.clickvillagers.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.util.RayTraceResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

public final class VillagerCommand implements CommandExecutor, TabCompleter {

    private final ClickVillagersPlugin plugin;
    private final TextUtil textUtil;
    private final VillagerManager villagerManager;
    private final VillagerGuiManager guiManager;

    public VillagerCommand(ClickVillagersPlugin plugin, TextUtil textUtil, VillagerManager villagerManager, VillagerGuiManager guiManager) {
        this.plugin = plugin;
        this.textUtil = textUtil;
        this.villagerManager = villagerManager;
        this.guiManager = guiManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            textUtil.send(sender, "messages.player-only");
            return true;
        }

        if (!player.hasPermission("clickvillager.cmd")) {
            textUtil.send(player, "messages.no-permission");
            return true;
        }

        double maxDistance = plugin.getConfig().getDouble("settings.look-distance", 6.0);
        RayTraceResult trace = player.getWorld().rayTraceEntities(
                player.getEyeLocation(),
                player.getEyeLocation().getDirection(),
                maxDistance,
                entity -> entity instanceof Villager && !entity.equals(player)
        );

        Entity target = trace != null ? trace.getHitEntity() : null;
        if (!(target instanceof Villager villager)) {
            textUtil.send(player, "messages.no-villager-in-sight", Map.of("{distance}", String.valueOf((int) maxDistance)));
            return true;
        }

        guiManager.openGui(player, villager);
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        return List.of();
    }
}
