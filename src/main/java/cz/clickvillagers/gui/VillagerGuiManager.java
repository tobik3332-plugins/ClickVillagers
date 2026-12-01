package cz.clickvillagers.gui;

import cz.clickvillagers.ClickVillagersPlugin;
import cz.clickvillagers.manager.VillagerManager;
import cz.clickvillagers.util.ItemBuilder;
import cz.clickvillagers.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class VillagerGuiManager {

    private final ClickVillagersPlugin plugin;
    private final TextUtil textUtil;
    private final ItemBuilder itemBuilder;
    private final VillagerManager villagerManager;

    public VillagerGuiManager(ClickVillagersPlugin plugin, TextUtil textUtil, ItemBuilder itemBuilder, VillagerManager villagerManager) {
        this.plugin = plugin;
        this.textUtil = textUtil;
        this.itemBuilder = itemBuilder;
        this.villagerManager = villagerManager;
    }

    public void openGui(Player player, Villager villager) {
        ConfigurationSection guiSec = plugin.getConfig().getConfigurationSection("villager-gui");
        if (guiSec == null) {
            return;
        }

        int rawSize = guiSec.getInt("size", 27);
        int size = Math.max(9, Math.min(54, (rawSize / 9) * 9));
        String profDisplay = villagerManager.getProfessionDisplayName(villager.getProfession());
        Component title = textUtil.parse(
                guiSec.getString("title", "&8Správa vesničana"),
                Map.of("{profession}", profDisplay)
        );

        VillagerGuiHolder holder = new VillagerGuiHolder(villager.getUniqueId());
        Inventory inv = Bukkit.createInventory(holder, size, title);
        holder.setInventory(inv);

        // Výplň pozadí
        ConfigurationSection fillerSec = guiSec.getConfigurationSection("filler");
        if (fillerSec != null && fillerSec.getBoolean("enabled", false)) {
            ItemStack filler = itemBuilder.buildFromSection(fillerSec, "lore", Map.of());
            for (int i = 0; i < size; i++) {
                inv.setItem(i, filler);
            }
        }

        boolean locked = villagerManager.isLocked(villager);

        // 1. Tlačítko Reset
        ConfigurationSection resetSec = guiSec.getConfigurationSection("items.reset");
        if (resetSec != null && resetSec.getBoolean("enabled", true)) {
            int slot = resetSec.getInt("slot", 11);
            if (slot >= 0 && slot < size) {
                boolean canReset = player.hasPermission("clickvillagers.reset");
                String loreKey = !canReset ? "lore-no-permission" : (locked ? "lore-locked" : "lore-unlocked");
                inv.setItem(slot, itemBuilder.buildFromSection(resetSec, loreKey, Map.of()));
            }
        }

        // 2. Tlačítko Lock / Unlock
        ConfigurationSection lockSec = guiSec.getConfigurationSection("items.lock");
        if (lockSec != null && lockSec.getBoolean("enabled", true)) {
            int slot = lockSec.getInt("slot", 13);
            if (slot >= 0 && slot < size) {
                String matKey = locked ? "material-locked" : "material-unlocked";
                String nameKey = locked ? "name-locked" : "name-unlocked";
                String loreKey = locked ? "lore-locked" : "lore-unlocked";

                ItemStack lockItem = itemBuilder.resolveBaseItem(lockSec.getString(matKey, "LEVER"), 1);
                ItemMeta meta = lockItem.getItemMeta();
                if (meta != null) {
                    meta.displayName(textUtil.parse(lockSec.getString(nameKey, "&eZámek")));
                    List<String> loreLines = lockSec.getStringList(loreKey);
                    meta.lore(textUtil.parseList(loreLines, Map.of()));
                    meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
                    lockItem.setItemMeta(meta);
                }
                inv.setItem(slot, lockItem);
            }
        }

        // 3. Tlačítko Pickup
        ConfigurationSection pickupSec = guiSec.getConfigurationSection("items.pickup");
        if (pickupSec != null && pickupSec.getBoolean("enabled", true)) {
            int slot = pickupSec.getInt("slot", 15);
            if (slot >= 0 && slot < size) {
                boolean canPickup = player.hasPermission("clickvillagers.pickup");
                String loreKey = canPickup ? "lore" : "lore-no-permission";
                inv.setItem(slot, itemBuilder.buildFromSection(pickupSec, loreKey, Map.of()));
            }
        }

        player.openInventory(inv);
    }

    public static final class VillagerGuiHolder implements InventoryHolder {
        private final UUID villagerUuid;
        private Inventory inventory;

        public VillagerGuiHolder(UUID villagerUuid) {
            this.villagerUuid = villagerUuid;
        }

        public UUID getVillagerUuid() {
            return villagerUuid;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }
}
