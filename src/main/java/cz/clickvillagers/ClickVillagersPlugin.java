package cz.clickvillagers;

import cz.clickvillagers.command.ClickVillagersCommand;
import cz.clickvillagers.command.VillagerCommand;
import cz.clickvillagers.gui.VillagerGuiManager;
import cz.clickvillagers.listener.VillagerListener;
import cz.clickvillagers.manager.VillagerManager;
import cz.clickvillagers.util.ItemBuilder;
import cz.clickvillagers.util.TextUtil;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class ClickVillagersPlugin extends JavaPlugin {

    private TextUtil textUtil;
    private ItemBuilder itemBuilder;
    private VillagerManager villagerManager;
    private VillagerGuiManager guiManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.textUtil = new TextUtil(this);
        this.itemBuilder = new ItemBuilder(this, textUtil);
        this.villagerManager = new VillagerManager(this, textUtil, itemBuilder);
        this.guiManager = new VillagerGuiManager(this, textUtil, itemBuilder, villagerManager);

        registerCommands();
        getServer().getPluginManager().registerEvents(
                new VillagerListener(this, textUtil, villagerManager, guiManager),
                this
        );
    }

    public void reloadPluginConfig() {
        reloadConfig();
        this.textUtil.reload();
        this.itemBuilder.clearCache();
        this.villagerManager.reload();
    }

    private void registerCommands() {
        PluginCommand mainCmd = getCommand("clickvillagers");
        if (mainCmd != null) {
            ClickVillagersCommand executor = new ClickVillagersCommand(this, textUtil);
            mainCmd.setExecutor(executor);
            mainCmd.setTabCompleter(executor);
        }

        PluginCommand villagerCmd = getCommand("villager");
        if (villagerCmd != null) {
            VillagerCommand executor = new VillagerCommand(this, textUtil, villagerManager, guiManager);
            villagerCmd.setExecutor(executor);
            villagerCmd.setTabCompleter(executor);
        }
    }

    public TextUtil getTextUtil() {
        return textUtil;
    }

    public ItemBuilder getItemBuilder() {
        return itemBuilder;
    }

    public VillagerManager getVillagerManager() {
        return villagerManager;
    }

    public VillagerGuiManager getGuiManager() {
        return guiManager;
    }
}
