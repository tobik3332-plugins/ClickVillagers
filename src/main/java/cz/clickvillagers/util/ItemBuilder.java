package cz.clickvillagers.util;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import cz.clickvillagers.ClickVillagersPlugin;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ItemBuilder {

    private final ClickVillagersPlugin plugin;
    private final TextUtil textUtil;
    private final Map<String, PlayerProfile> profileCache = new ConcurrentHashMap<>();

    public ItemBuilder(ClickVillagersPlugin plugin, TextUtil textUtil) {
        this.plugin = plugin;
        this.textUtil = textUtil;
    }

    public void clearCache() {
        profileCache.clear();
    }

    public ItemStack resolveBaseItem(String materialSpec, int amount) {
        if (materialSpec == null || materialSpec.isBlank()) {
            return new ItemStack(Material.STONE, Math.max(1, amount));
        }

        String trimmed = materialSpec.trim();
        if (trimmed.equalsIgnoreCase("AIR")) {
            return new ItemStack(Material.AIR);
        }

        if (trimmed.toLowerCase(Locale.ROOT).startsWith("nexo-")) {
            String nexoId = trimmed.substring(5).trim();
            ItemStack nexoStack = buildNexoItem(nexoId);
            if (nexoStack != null) {
                nexoStack.setAmount(Math.max(1, amount));
                return nexoStack;
            }
            plugin.getLogger().warning("Nexo item '" + nexoId + "' nebyl nalezen nebo Nexo není načteno. Používám záložní STONE.");
            return new ItemStack(Material.STONE, Math.max(1, amount));
        }

        Material mat = Material.matchMaterial(trimmed.toUpperCase(Locale.ROOT));
        if (mat == null) {
            plugin.getLogger().warning("Neplatný materiál v config.yml: '" + trimmed + "'. Používám záložní STONE.");
            mat = Material.STONE;
        }
        return new ItemStack(mat, Math.max(1, amount));
    }

    private ItemStack buildNexoItem(String nexoId) {
        if (!Bukkit.getPluginManager().isPluginEnabled("Nexo")) {
            return null;
        }
        try {
            Class<?> nexoItemsClass = Class.forName("com.nexomc.nexo.api.NexoItems");
            Method itemFromIdMethod = nexoItemsClass.getMethod("itemFromId", String.class);
            Object itemBuilderObj = itemFromIdMethod.invoke(null, nexoId);
            if (itemBuilderObj == null) {
                return null;
            }
            Method buildMethod = itemBuilderObj.getClass().getMethod("build");
            Object built = buildMethod.invoke(itemBuilderObj);
            return built instanceof ItemStack stack ? stack : null;
        } catch (Throwable ex) {
            plugin.getLogger().warning("Nepodařilo se načíst Nexo item '" + nexoId + "': " + ex.getMessage());
            return null;
        }
    }

    public ItemStack buildFromSection(ConfigurationSection section, String loreKey, Map<String, String> placeholders) {
        if (section == null) {
            return new ItemStack(Material.STONE);
        }
        String matSpec = section.getString("material", "STONE");
        int amount = section.getInt("amount", 1);
        ItemStack stack = resolveBaseItem(matSpec, amount);
        if (stack.getType() == Material.AIR) {
            return stack;
        }

        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (section.contains("name")) {
                meta.displayName(textUtil.parse(section.getString("name", ""), placeholders));
            }
            List<String> rawLore = section.getStringList(loreKey);
            if (rawLore.isEmpty() && !"lore".equals(loreKey)) {
                rawLore = section.getStringList("lore");
            }
            if (!rawLore.isEmpty()) {
                meta.lore(textUtil.parseList(rawLore, placeholders));
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public ItemStack createSkull(String base64, Component displayName, List<Component> lore) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD, 1);
        ItemMeta rawMeta = head.getItemMeta();
        if (rawMeta instanceof SkullMeta skullMeta) {
            if (base64 != null && !base64.isBlank()) {
                PlayerProfile profile = profileCache.computeIfAbsent(base64, this::createProfile);
                skullMeta.setPlayerProfile(profile);
            }
            if (displayName != null) {
                skullMeta.displayName(displayName);
            }
            if (lore != null) {
                skullMeta.lore(lore);
            }
            skullMeta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            head.setItemMeta(skullMeta);
        }
        return head;
    }

    private PlayerProfile createProfile(String base64) {
        UUID deterministicUuid = UUID.nameUUIDFromBytes(base64.getBytes());
        PlayerProfile profile = Bukkit.createProfile(deterministicUuid, "VillagerHead");
        profile.setProperty(new ProfileProperty("textures", base64));
        return profile;
    }
}
