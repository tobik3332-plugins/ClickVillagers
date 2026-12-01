package cz.clickvillagers.manager;

import cz.clickvillagers.ClickVillagersPlugin;
import cz.clickvillagers.util.ItemBuilder;
import cz.clickvillagers.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class VillagerManager {

    private final ClickVillagersPlugin plugin;
    private final TextUtil textUtil;
    private final ItemBuilder itemBuilder;

    private final NamespacedKey lockedKey;
    private final NamespacedKey villagerDataKey;
    private final NamespacedKey resetMarkerKey;

    public VillagerManager(ClickVillagersPlugin plugin, TextUtil textUtil, ItemBuilder itemBuilder) {
        this.plugin = plugin;
        this.textUtil = textUtil;
        this.itemBuilder = itemBuilder;
        this.lockedKey = new NamespacedKey(plugin, "trades_locked");
        this.villagerDataKey = new NamespacedKey(plugin, "villager_snapshot");
        this.resetMarkerKey = new NamespacedKey(plugin, "reset_trade_marker");
    }

    public void reload() {
    }

    public boolean isLocked(Villager villager) {
        Byte val = villager.getPersistentDataContainer().get(lockedKey, PersistentDataType.BYTE);
        return val != null && val == (byte) 1;
    }

    public void setLocked(Villager villager, boolean locked) {
        PersistentDataContainer pdc = villager.getPersistentDataContainer();
        if (locked) {
            pdc.set(lockedKey, PersistentDataType.BYTE, (byte) 1);
        } else {
            pdc.remove(lockedKey);
        }
    }

    public boolean isResetTradeRecipe(MerchantRecipe recipe) {
        if (recipe == null) {
            return false;
        }
        ItemStack result = recipe.getResult();
        if (!result.hasItemMeta()) {
            return false;
        }
        Byte marker = result.getItemMeta().getPersistentDataContainer().get(resetMarkerKey, PersistentDataType.BYTE);
        return marker != null && marker == (byte) 1;
    }

    public MerchantRecipe createResetTradeRecipe(Villager villager, boolean hasPermission) {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("reset-trade");
        if (section == null || !section.getBoolean("enabled", true)) {
            return null;
        }

        boolean locked = isLocked(villager);
        String loreKey = !hasPermission ? "lore-no-permission" : (locked ? "lore-locked" : "lore-unlocked");

        ItemStack ing1 = itemBuilder.buildFromSection(section.getConfigurationSection("ingredient-1"), loreKey, Map.of());
        ItemStack ing2 = itemBuilder.buildFromSection(section.getConfigurationSection("ingredient-2"), "lore", Map.of());
        ItemStack result = itemBuilder.buildFromSection(section.getConfigurationSection("result"), loreKey, Map.of());

        ItemMeta resultMeta = result.getItemMeta();
        if (resultMeta != null) {
            resultMeta.getPersistentDataContainer().set(resetMarkerKey, PersistentDataType.BYTE, (byte) 1);
            result.setItemMeta(resultMeta);
        }

        MerchantRecipe recipe = new MerchantRecipe(result, 0, Integer.MAX_VALUE, false, 0, 0.0f);
        recipe.addIngredient(ing1);
        if (ing2 != null && !ing2.getType().isAir()) {
            recipe.addIngredient(ing2);
        }
        return recipe;
    }

    public boolean consumeResetCostIfNeeded(Player player) {
        ConfigurationSection priceSec = plugin.getConfig().getConfigurationSection("settings.reset-price");
        if (priceSec == null || !priceSec.getBoolean("enabled", false)) {
            return true;
        }

        String type = priceSec.getString("type", "ITEM").trim().toUpperCase(Locale.ROOT);
        return switch (type) {
            case "XP" -> consumeXpCost(player, priceSec);
            case "VAULT" -> consumeVaultCost(player, priceSec);
            default -> consumeItemCost(player, priceSec);
        };
    }

    private boolean consumeItemCost(Player player, ConfigurationSection priceSec) {
        String matSpec = priceSec.getString("material", "AIR");
        int requiredAmount = Math.max(1, priceSec.getInt("amount", 1));
        ItemStack requiredItem = itemBuilder.resolveBaseItem(matSpec, 1);
        if (requiredItem.getType() == Material.AIR) {
            return true;
        }

        int totalMatching = 0;
        for (ItemStack content : player.getInventory().getContents()) {
            if (content != null && !content.getType().isAir() && content.isSimilar(requiredItem)) {
                totalMatching += content.getAmount();
            }
        }

        if (totalMatching < requiredAmount) {
            textUtil.send(player, "messages.not-enough-reset-price", Map.of(
                    "{amount}", String.valueOf(requiredAmount),
                    "{item}", matSpec
            ));
            return false;
        }

        int remaining = requiredAmount;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack current = contents[i];
            if (current != null && !current.getType().isAir() && current.isSimilar(requiredItem)) {
                int take = Math.min(remaining, current.getAmount());
                current.setAmount(current.getAmount() - take);
                if (current.getAmount() <= 0) {
                    contents[i] = null;
                }
                remaining -= take;
            }
        }
        player.getInventory().setContents(contents);
        return true;
    }

    private boolean consumeXpCost(Player player, ConfigurationSection priceSec) {
        int amount = Math.max(1, priceSec.getInt("amount", 1));
        String xpMode = priceSec.getString("xp-mode", "LEVELS").trim().toUpperCase(Locale.ROOT);

        if ("POINTS".equals(xpMode)) {
            int currentPoints = player.calculateTotalExperiencePoints();
            if (currentPoints < amount) {
                textUtil.send(player, "messages.not-enough-reset-xp", Map.of(
                        "{amount}", String.valueOf(amount),
                        "{mode}", "XP"
                ));
                return false;
            }
            player.giveExp(-amount);
            return true;
        } else {
            if (player.getLevel() < amount) {
                textUtil.send(player, "messages.not-enough-reset-xp", Map.of(
                        "{amount}", String.valueOf(amount),
                        "{mode}", "levelů"
                ));
                return false;
            }
            player.setLevel(player.getLevel() - amount);
            return true;
        }
    }

    private boolean consumeVaultCost(Player player, ConfigurationSection priceSec) {
        double amount = Math.max(0.0, priceSec.getDouble("amount", 0.0));
        if (amount <= 0.0) {
            return true;
        }

        Object economy = getVaultEconomyProvider();
        if (economy == null) {
            textUtil.send(player, "messages.vault-not-available");
            return false;
        }

        try {
            Method hasMethod = economy.getClass().getMethod("has", org.bukkit.OfflinePlayer.class, double.class);
            boolean hasEnough = (boolean) hasMethod.invoke(economy, player, amount);
            if (!hasEnough) {
                textUtil.send(player, "messages.not-enough-reset-money", Map.of(
                        "{amount}", String.valueOf(amount)
                ));
                return false;
            }

            Method withdrawMethod = economy.getClass().getMethod("withdrawPlayer", org.bukkit.OfflinePlayer.class, double.class);
            Object response = withdrawMethod.invoke(economy, player, amount);
            Method transactionSuccess = response.getClass().getMethod("transactionSuccess");
            return (boolean) transactionSuccess.invoke(response);
        } catch (Throwable ex) {
            plugin.getLogger().warning("Chyba při komunikaci s Vault ekonomikou: " + ex.getMessage());
            textUtil.send(player, "messages.vault-not-available");
            return false;
        }
    }

    private Object getVaultEconomyProvider() {
        if (!Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            return null;
        }
        try {
            Class<?> economyClass = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(economyClass);
            return rsp != null ? rsp.getProvider() : null;
        } catch (Throwable ex) {
            return null;
        }
    }

    public void executeResetCommands(Player player) {
        List<String> commands = plugin.getConfig().getStringList("settings.reset-commands");
        if (commands.isEmpty()) {
            return;
        }

        CommandSender elevatedSender = Bukkit.createCommandSender(feedback -> {
        });
        elevatedSender.setOp(true);
        PermissionAttachment attachment = elevatedSender.addAttachment(plugin);
        attachment.setPermission("*", true);

        try {
            for (String rawCmd : commands) {
                if (rawCmd == null || rawCmd.isBlank()) {
                    continue;
                }
                String parsedCmd = rawCmd.replace("%player%", player.getName()).trim();
                if (parsedCmd.startsWith("/")) {
                    parsedCmd = parsedCmd.substring(1);
                }
                if (!parsedCmd.isEmpty()) {
                    Bukkit.dispatchCommand(elevatedSender, parsedCmd);
                }
            }
        } finally {
            elevatedSender.removeAttachment(attachment);
        }
    }

    public boolean resetVillagerTrades(Villager villager) {
        if (isLocked(villager)) {
            return false;
        }

        Villager.Profession profession = villager.getProfession();
        int level = villager.getVillagerLevel();
        int exp = villager.getVillagerExperience();

        villager.setRecipes(List.of());
        villager.setVillagerExperience(0);
        villager.setVillagerLevel(1);

        if (profession != Villager.Profession.NONE && profession != Villager.Profession.NITWIT) {
            villager.setProfession(Villager.Profession.NONE);
            villager.setProfession(profession);
            if (level > 1) {
                villager.setVillagerLevel(level);
            }
            if (exp > 0) {
                villager.setVillagerExperience(exp);
            }
        }
        return true;
    }

    public ItemStack createVillagerHeadItem(Villager villager) {
        Villager.Profession profession = villager.getProfession();
        String profKey = getProfessionKey(profession);
        String path = "pickup-item.professions." + profKey;

        String displayNameProf = plugin.getConfig().getString(path + ".display-name", profKey);
        String base64 = plugin.getConfig().getString(path + ".base64", "");
        List<String> extraLoreRaw = plugin.getConfig().getStringList(path + ".extra-lore");

        boolean locked = isLocked(villager);
        String lockedText = locked
                ? plugin.getConfig().getString("pickup-item.locked-text", "&cUzamčeno")
                : plugin.getConfig().getString("pickup-item.unlocked-text", "&aOdemčeno");

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("{profession}", displayNameProf);
        placeholders.put("{level}", String.valueOf(villager.getVillagerLevel()));
        placeholders.put("{locked}", lockedText);

        Component itemName = textUtil.parse(plugin.getConfig().getString("pickup-item.name", "&eVesničan"), placeholders);
        List<Component> lore = new ArrayList<>();
        lore.addAll(textUtil.parseList(plugin.getConfig().getStringList("pickup-item.lore"), placeholders));
        lore.addAll(textUtil.parseList(extraLoreRaw, placeholders));

        ItemStack head = itemBuilder.createSkull(base64, itemName, lore);
        ItemMeta meta = head.getItemMeta();
        if (meta != null) {
            byte[] serialized = Bukkit.getUnsafe().serializeEntity(villager);
            String encodedEntity = Base64.getEncoder().encodeToString(serialized);
            meta.getPersistentDataContainer().set(villagerDataKey, PersistentDataType.STRING, encodedEntity);
            head.setItemMeta(meta);
        }
        return head;
    }

    public boolean isVillagerHeadItem(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) {
            return false;
        }
        return stack.getItemMeta().getPersistentDataContainer().has(villagerDataKey, PersistentDataType.STRING);
    }

    public boolean spawnVillagerFromItem(ItemStack stack, Location spawnLocation) {
        if (!isVillagerHeadItem(stack) || spawnLocation.getWorld() == null) {
            return false;
        }
        String encoded = stack.getItemMeta().getPersistentDataContainer().get(villagerDataKey, PersistentDataType.STRING);
        if (encoded == null || encoded.isEmpty()) {
            return false;
        }

        byte[] data = Base64.getDecoder().decode(encoded);
        var entity = Bukkit.getUnsafe().deserializeEntity(data, spawnLocation.getWorld(), true);
        if (!(entity instanceof Villager villager)) {
            return false;
        }

        villager.setVillagerType(Villager.Type.PLAINS);
        villager.spawnAt(spawnLocation);
        return true;
    }

    public void pickupVillagerToPlayer(Player player, Villager villager) {
        if (!villager.isValid() || villager.isDead()) {
            return;
        }
        if (!villager.isAdult() && !plugin.getConfig().getBoolean("settings.allow-baby-pickup", false)) {
            textUtil.send(player, "messages.cannot-pickup-baby");
            return;
        }
        if (player.getInventory().firstEmpty() == -1) {
            textUtil.send(player, "messages.inventory-full");
            return;
        }

        String profName = getProfessionDisplayName(villager.getProfession());
        ItemStack head = createVillagerHeadItem(villager);
        villager.remove();
        player.getInventory().addItem(head);

        textUtil.send(player, "messages.villager-picked-up", Map.of("{profession}", profName));
    }

    public String getProfessionKey(Villager.Profession profession) {
        if (profession == null) {
            return "NONE";
        }
        NamespacedKey key = Registry.VILLAGER_PROFESSION.getKey(profession);
        return key != null ? key.getKey().toUpperCase(Locale.ROOT) : "NONE";
    }

    public String getProfessionDisplayName(Villager.Profession profession) {
        String key = getProfessionKey(profession);
        return plugin.getConfig().getString("pickup-item.professions." + key + ".display-name", key);
    }

    public void playConfiguredSound(Player player, String basePath) {
        ConfigurationSection soundSec = plugin.getConfig().getConfigurationSection(basePath);
        if (soundSec == null || !soundSec.getBoolean("enabled", false)) {
            return;
        }
        String soundName = soundSec.getString("type", "entity.experience_orb.pickup");
        float volume = (float) soundSec.getDouble("volume", 1.0);
        float pitch = (float) soundSec.getDouble("pitch", 1.0);

        Sound sound = resolveSound(soundName);
        if (sound == null) {
            plugin.getLogger().warning("Neplatný zvuk v config.yml: " + soundName);
            return;
        }
        player.playSound(player.getLocation(), sound, volume, pitch);
    }

    private Sound resolveSound(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return null;
        }

        String cleaned = rawName.trim().toLowerCase(Locale.ROOT);
        if (cleaned.startsWith("minecraft:")) {
            cleaned = cleaned.substring("minecraft:".length());
        }

        // 1. Přímý klíč (např. entity.experience_orb.pickup)
        NamespacedKey directKey = NamespacedKey.minecraft(cleaned);
        Sound directSound = Registry.SOUNDS.get(directKey);
        if (directSound != null) {
            return directSound;
        }

        // 2. Z podtržítek na tečky (např. ENTITY_EXPERIENCE_ORB_PICKUP -> entity.experience.orb.pickup)
        String dotted = cleaned.replace('_', '.');
        Sound dottedSound = Registry.SOUNDS.get(NamespacedKey.minecraft(dotted));
        if (dottedSound != null) {
            return dottedSound;
        }

        // 3. Typický formát u entity/block/ui/item zvuků: první tečka zůstane, další podtržítka se změní na tečku
        int firstDot = dotted.indexOf('.');
        if (firstDot > 0) {
            String prefix = dotted.substring(0, firstDot + 1);
            String rest = dotted.substring(firstDot + 1).replace('.', '_');
            Sound altSound = Registry.SOUNDS.get(NamespacedKey.minecraft(prefix + rest));
            if (altSound != null) {
                return altSound;
            }
        }

        // 4. Záložní pokus přes případnou metodu Sound.valueOf(String) v aktuálním API
        try {
            Method valueOfMethod = Sound.class.getMethod("valueOf", String.class);
            Object result = valueOfMethod.invoke(null, rawName.trim().toUpperCase(Locale.ROOT).replace('.', '_'));
            if (result instanceof Sound s) {
                return s;
            }
        } catch (Throwable ignored) {
        }

        return null;
    }
}
