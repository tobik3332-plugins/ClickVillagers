package cz.clickvillagers.listener;

import cz.clickvillagers.ClickVillagersPlugin;
import cz.clickvillagers.gui.VillagerGuiManager;
import cz.clickvillagers.manager.VillagerManager;
import cz.clickvillagers.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.VillagerCareerChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.TradeSelectEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.inventory.MerchantRecipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class VillagerListener implements Listener {

    private final ClickVillagersPlugin plugin;
    private final TextUtil textUtil;
    private final VillagerManager villagerManager;
    private final VillagerGuiManager guiManager;

    public VillagerListener(ClickVillagersPlugin plugin, TextUtil textUtil, VillagerManager villagerManager, VillagerGuiManager guiManager) {
        this.plugin = plugin;
        this.textUtil = textUtil;
        this.villagerManager = villagerManager;
        this.guiManager = guiManager;
    }

    /**
     * Ochrana uzamčených obchodů proti ztrátě nebo změně profese při zničení pracovního stolku.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCareerChange(VillagerCareerChangeEvent event) {
        Villager villager = event.getEntity();
        if (villagerManager.isLocked(villager)) {
            event.setCancelled(true);
        }
    }

    /**
     * Sebrání vesničana při Shift + Pravé kliknutí (pokud je povoleno a hráč má permisi).
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVillagerInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (!(event.getRightClicked() instanceof Villager villager)) {
            return;
        }

        Player player = event.getPlayer();
        if (player.isSneaking() && plugin.getConfig().getBoolean("settings.shift-right-click-pickup", true)) {
            if (player.hasPermission("clickvillagers.pickup")) {
                event.setCancelled(true);
                villagerManager.pickupVillagerToPlayer(player, villager);
            }
        }
    }

    /**
     * Položení sebraného vesničana z hlavy zpět do světa.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHeadPlace(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        ItemStack item = event.getItem();
        if (!villagerManager.isVillagerHeadItem(item)) {
            return;
        }

        event.setCancelled(true);
        Block clicked = event.getClickedBlock();
        if (clicked == null) {
            return;
        }

        Location spawnLoc = clicked.getRelative(event.getBlockFace()).getLocation().add(0.5, 0.0, 0.5);
        if (villagerManager.spawnVillagerFromItem(item, spawnLoc)) {
            Player player = event.getPlayer();
            item.setAmount(item.getAmount() - 1);
            textUtil.send(player, "messages.villager-placed", Map.of("{profession}", ""));
        }
    }

    /**
     * Při otevření obchodování přidá spodní Reset Trade (pokud je zapnutý v configu).
     * Vždy zobrazuje podle permise konkrétního hráče, aniž by měnil entitu pro ostatní.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMerchantOpen(InventoryOpenEvent event) {
        if (!(event.getInventory() instanceof MerchantInventory merchantInventory)) {
            return;
        }
        if (!(merchantInventory.getHolder() instanceof Villager villager)) {
            return;
        }
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }

        boolean canReset = player.hasPermission("clickvillagers.reset");
        MerchantRecipe resetRecipe = villagerManager.createResetTradeRecipe(villager, canReset);
        if (resetRecipe == null) {
            return;
        }

        List<MerchantRecipe> recipes = new ArrayList<>();
        for (MerchantRecipe existing : villager.getRecipes()) {
            if (!villagerManager.isResetTradeRecipe(existing)) {
                recipes.add(existing);
            }
        }
        recipes.add(resetRecipe);
        merchantInventory.getMerchant().setRecipes(recipes);
    }

    /**
     * Reakce na kliknutí (výběr) spodního Reset Trade v levém seznamu obchodů.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTradeSelect(TradeSelectEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        MerchantInventory merchantInv = event.getInventory();
        int index = event.getIndex();
        List<MerchantRecipe> recipes = merchantInv.getMerchant().getRecipes();
        if (index < 0 || index >= recipes.size()) {
            return;
        }

        MerchantRecipe selected = recipes.get(index);
        if (!villagerManager.isResetTradeRecipe(selected)) {
            return;
        }

        event.setCancelled(true);
        handleMerchantResetClick(player, merchantInv);
    }

    /**
     * Pojistka pro kliknutí na samotný slot výsledku nebo položky Reset Trade v obchodním GUI.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMerchantSlotClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        // 1. Obsluha našeho /villager GUI
        if (event.getInventory().getHolder() instanceof VillagerGuiManager.VillagerGuiHolder holder) {
            event.setCancelled(true);
            handleVillagerGuiClick(player, holder, event.getRawSlot());
            return;
        }

        // 2. Pojistka v MerchantInventory (aby nikdo nevytáhl reset item)
        if (event.getInventory() instanceof MerchantInventory merchantInv) {
            MerchantRecipe selected = merchantInv.getSelectedRecipe();
            if (villagerManager.isResetTradeRecipe(selected)) {
                if (event.getSlotType() == InventoryType.SlotType.RESULT || event.getRawSlot() < 3) {
                    event.setCancelled(true);
                    handleMerchantResetClick(player, merchantInv);
                }
            }
        }
    }

    private void handleMerchantResetClick(Player player, MerchantInventory merchantInv) {
        if (!player.hasPermission("clickvillagers.reset")) {
            return; // Hráč bez permise -> po kliknutí se nic nestane
        }
        if (!(merchantInv.getHolder() instanceof Villager villager)) {
            return;
        }

        if (villagerManager.isLocked(villager)) {
            textUtil.send(player, "messages.trades-locked-cannot-reset");
            return;
        }

        if (villagerManager.resetVillagerTrades(villager)) {
            villagerManager.playConfiguredSound(player, "reset-trade.sound");
            textUtil.send(player, "messages.trades-reset-success");
            player.closeInventory();
            // Znovu otevře aktualizované obchody pro hráče, aby hned viděl nové nabídky
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (villager.isValid()) {
                    player.openMerchant(villager, true);
                }
            });
        }
    }

    private void handleVillagerGuiClick(Player player, VillagerGuiManager.VillagerGuiHolder holder, int rawSlot) {
        Entity entity = Bukkit.getEntity(holder.getVillagerUuid());
        if (!(entity instanceof Villager villager) || !villager.isValid()) {
            player.closeInventory();
            return;
        }

        int resetSlot = plugin.getConfig().getInt("villager-gui.items.reset.slot", 11);
        int lockSlot = plugin.getConfig().getInt("villager-gui.items.lock.slot", 13);
        int pickupSlot = plugin.getConfig().getInt("villager-gui.items.pickup.slot", 15);

        if (rawSlot == resetSlot && plugin.getConfig().getBoolean("villager-gui.items.reset.enabled", true)) {
            if (!player.hasPermission("clickvillagers.reset")) {
                textUtil.send(player, "messages.no-permission");
                return;
            }
            if (villagerManager.isLocked(villager)) {
                textUtil.send(player, "messages.trades-locked-cannot-reset");
                return;
            }
            if (villagerManager.resetVillagerTrades(villager)) {
                villagerManager.playConfiguredSound(player, "villager-gui.items.reset.sound");
                textUtil.send(player, "messages.trades-reset-success");
                guiManager.openGui(player, villager);
            }
            return;
        }

        if (rawSlot == lockSlot && plugin.getConfig().getBoolean("villager-gui.items.lock.enabled", true)) {
            boolean newState = !villagerManager.isLocked(villager);
            villagerManager.setLocked(villager, newState);
            villagerManager.playConfiguredSound(player, "villager-gui.items.lock.sound");
            textUtil.send(player, newState ? "messages.villager-locked" : "messages.villager-unlocked");
            guiManager.openGui(player, villager);
            return;
        }

        if (rawSlot == pickupSlot && plugin.getConfig().getBoolean("villager-gui.items.pickup.enabled", true)) {
            if (!player.hasPermission("clickvillagers.pickup")) {
                textUtil.send(player, "messages.no-permission");
                return;
            }
            villagerManager.playConfiguredSound(player, "villager-gui.items.pickup.sound");
            player.closeInventory();
            villagerManager.pickupVillagerToPlayer(player, villager);
        }
    }
}
