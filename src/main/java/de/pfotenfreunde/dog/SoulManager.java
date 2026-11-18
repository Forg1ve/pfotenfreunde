package de.pfotenfreunde.dog;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.gui.Ui;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * Stirbt ein Hund, landet seine Seele im Inventar des Besitzers. Die Seele enthält alle Daten des Hundes.
 * Mit dem Rezept (Seele + 2 Goldene Äpfel + Ghast-Träne + Knochenblock) entsteht ein Erweckungsritual,
 * das den Hund mit allen Fähigkeiten, Training und Bindung zurückholt.
 */
@SuppressWarnings("UnstableApiUsage")
public final class SoulManager implements Listener {

    private final Pfotenfreunde plugin;
    private final NamespacedKey kType, kData, kOwner, kName, kBreed, kLevel, kCollar, kBaby, kRecipe;
    private final File pendingFile;

    public SoulManager(Pfotenfreunde plugin) {
        this.plugin = plugin;
        kType = new NamespacedKey(plugin, "soul_type");
        kData = new NamespacedKey(plugin, "soul_data");
        kOwner = new NamespacedKey(plugin, "soul_owner");
        kName = new NamespacedKey(plugin, "soul_name");
        kBreed = new NamespacedKey(plugin, "soul_breed");
        kLevel = new NamespacedKey(plugin, "soul_level");
        kCollar = new NamespacedKey(plugin, "soul_collar");
        kBaby = new NamespacedKey(plugin, "soul_baby");
        kRecipe = new NamespacedKey(plugin, "ritual");
        pendingFile = new File(plugin.getDataFolder(), "seelen.yml");
        registerRecipe();
    }

    // ------------------------------------------------------------------ Seele erzeugen

    public void onDeath(Wolf wolf) {
        UUID ownerId = wolf.getOwnerUniqueId();
        if (ownerId == null) return;
        ItemStack soul;
        try {
            soul = createSoul(wolf);
        } catch (IOException e) {
            plugin.getLogger().warning("Seele von " + wolf.getUniqueId() + " konnte nicht gespeichert werden: " + e.getMessage());
            return;
        }
        Player owner = Bukkit.getPlayer(ownerId);
        if (owner != null) {
            give(owner, soul);
        } else {
            storePending(ownerId, soul);
        }
    }

    private ItemStack createSoul(Wolf wolf) throws IOException {
        DogData d = new DogData(wolf);
        byte[] data = wolf.getPersistentDataContainer().serializeToBytes();
        ItemStack it = soulItem(d.name(), d.breed(), d.totalLevel());
        it.editPersistentDataContainer(pdc -> {
            pdc.set(kType, PersistentDataType.STRING, "seele");
            pdc.set(kData, PersistentDataType.BYTE_ARRAY, data);
            pdc.set(kOwner, PersistentDataType.STRING, String.valueOf(wolf.getOwnerUniqueId()));
            pdc.set(kName, PersistentDataType.STRING, d.name());
            pdc.set(kBreed, PersistentDataType.STRING, d.breed().id());
            pdc.set(kLevel, PersistentDataType.INTEGER, d.totalLevel());
            pdc.set(kCollar, PersistentDataType.STRING, wolf.getCollarColor().name());
            pdc.set(kBaby, PersistentDataType.BOOLEAN, !wolf.isAdult());
        });
        return it;
    }

    private ItemStack soulItem(String name, Breed breed, int level) {
        ItemStack it = Ui.modelItem(Material.ECHO_SHARD, "seele", "<#9FE8FF><b>Seele von " + Ui.esc(name), List.of(
                "<gray>" + breed.name() + " <dark_gray>·</dark_gray> <#FFD36B>Lv " + level,
                "<gray>Alle Fähigkeiten, das Training und die",
                "<gray>Bindung sind in dieser Seele bewahrt.",
                "",
                "<#9FE8FF>Erweckungsritual herstellen:",
                "<gray>       <white>Ghast-Träne",
                "<gray>Goldener Apfel · <#9FE8FF>Seele</#9FE8FF> · Goldener Apfel",
                "<gray>       <white>Knochenblock"));
        it.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return it;
    }

    private void give(Player owner, ItemStack soul) {
        for (ItemStack rest : owner.getInventory().addItem(soul).values()) {
            owner.getWorld().dropItemNaturally(owner.getLocation(), rest);
            owner.sendMessage(Ui.msg("Dein Inventar ist voll – die Seele liegt zu deinen Füßen."));
        }
        owner.playSound(owner.getLocation(), Sound.PARTICLE_SOUL_ESCAPE, 1f, 0.8f);
        owner.sendMessage(Ui.msg("<#9FE8FF>Die Seele deines Hundes ist bei dir.</#9FE8FF> Mit einem <white>Erweckungsritual</white> kannst du ihn zurückholen."));
    }

    private void storePending(UUID owner, ItemStack soul) {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(pendingFile);
        List<String> list = new ArrayList<>(yml.getStringList(owner.toString()));
        list.add(Base64.getEncoder().encodeToString(soul.serializeAsBytes()));
        yml.set(owner.toString(), list);
        try {
            yml.save(pendingFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte seelen.yml nicht speichern: " + e.getMessage());
        }
    }

    /** Beim Joinen: Seelen von Hunden, die starben, während der Besitzer offline war. */
    public void giveOnJoin(Player p) {
        if (!pendingFile.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(pendingFile);
        List<String> list = yml.getStringList(p.getUniqueId().toString());
        if (list.isEmpty()) return;
        for (String b64 : list) {
            try {
                give(p, ItemStack.deserializeBytes(Base64.getDecoder().decode(b64)));
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Ungültige Seele in seelen.yml für " + p.getName());
            }
        }
        yml.set(p.getUniqueId().toString(), null);
        try {
            yml.save(pendingFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte seelen.yml nicht speichern: " + e.getMessage());
        }
    }

    private boolean isType(ItemStack stack, String type) {
        return stack != null && !stack.isEmpty() && type.equals(stack.getPersistentDataContainer().get(kType, PersistentDataType.STRING));
    }

    public boolean isSoulOrRitual(ItemStack stack) {
        return isType(stack, "seele") || isType(stack, "ritual");
    }

    // ------------------------------------------------------------------ Rezept

    private void registerRecipe() {
        ShapedRecipe r = new ShapedRecipe(kRecipe, Ui.modelItem(Material.HEART_OF_THE_SEA, "ritual",
                "<#9FE8FF><b>Erweckungsritual", List.of("<gray>Lege eine Hundeseele in die Mitte.")));
        r.shape(" T ", "ASA", " B ");
        r.setIngredient('T', Material.GHAST_TEAR);
        r.setIngredient('A', Material.GOLDEN_APPLE);
        r.setIngredient('S', Material.ECHO_SHARD);
        r.setIngredient('B', Material.BONE_BLOCK);
        try {
            Bukkit.addRecipe(r, true);
        } catch (IllegalStateException ignored) {
            // schon registriert
        }
    }

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        ItemStack[] matrix = event.getInventory().getMatrix();
        Recipe recipe = event.getRecipe();
        boolean ours = recipe instanceof ShapedRecipe sr && sr.getKey().equals(kRecipe);
        ItemStack soul = null;
        for (ItemStack it : matrix) {
            if (isType(it, "seele")) soul = it;
            else if (isType(it, "ritual") && !ours) {
                event.getInventory().setResult(null);
                return;
            }
        }
        if (!ours) {
            // Seelen dürfen nicht versehentlich in anderen Rezepten (z. B. Bergungskompass) landen
            if (soul != null) event.getInventory().setResult(null);
            return;
        }
        if (soul == null) {
            event.getInventory().setResult(null);
            return;
        }
        io.papermc.paper.persistence.PersistentDataContainerView src = soul.getPersistentDataContainer();
        String name = src.getOrDefault(kName, PersistentDataType.STRING, "Hund");
        ItemStack ritual = Ui.modelItem(Material.HEART_OF_THE_SEA, "ritual", "<#9FE8FF><b>Erweckungsritual: " + Ui.esc(name), List.of(
                "<gray>Rechtsklick auf den Boden startet das Ritual.",
                "<gray>" + Ui.esc(name) + " kehrt mit allen Fähigkeiten,",
                "<gray>dem Training und der Bindung zurück.",
                "",
                "<dark_gray>Nur der Besitzer kann das Ritual durchführen."));
        ritual.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        ritual.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        ritual.editPersistentDataContainer(pdc -> {
            src.copyTo(pdc, true);
            pdc.set(kType, PersistentDataType.STRING, "ritual");
        });
        event.getInventory().setResult(ritual);
    }

    /** Seelen gehen nicht verloren: kein Verschwinden, kein Verbrennen. */
    @EventHandler
    public void onItemSpawn(ItemSpawnEvent event) {
        if (isSoulOrRitual(event.getEntity().getItemStack())) {
            event.getEntity().setUnlimitedLifetime(true);
            event.getEntity().setInvulnerable(true);
        }
    }

    // ------------------------------------------------------------------ Ritual

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        ItemStack item = event.getItem();
        if (isType(item, "seele")) {
            if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                event.setCancelled(true);
                event.getPlayer().sendMessage(Ui.msg("Stelle aus der Seele ein <#9FE8FF>Erweckungsritual</#9FE8FF> her (Werkbank: Ghast-Träne oben, "
                        + "Goldene Äpfel links und rechts, Knochenblock unten)."));
            }
            return;
        }
        if (!isType(item, "ritual")) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_AIR) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        io.papermc.paper.persistence.PersistentDataContainerView pdc = item.getPersistentDataContainer();
        String owner = pdc.get(kOwner, PersistentDataType.STRING);
        if (owner != null && !owner.equals(player.getUniqueId().toString())) {
            OfflinePlayer real = Bukkit.getOfflinePlayer(UUID.fromString(owner));
            player.sendMessage(Ui.msg("Diese Seele gehört <white>" + Ui.esc(real.getName() == null ? "jemand anderem" : real.getName())
                    + "</white>. Nur der Besitzer kann das Ritual durchführen."));
            return;
        }
        byte[] data = pdc.get(kData, PersistentDataType.BYTE_ARRAY);
        if (data == null) {
            player.sendMessage(Ui.msg("Dieses Ritual ist leer."));
            return;
        }
        Location loc;
        Block clicked = event.getClickedBlock();
        if (clicked != null && event.getBlockFace() != null) {
            loc = clicked.getRelative(event.getBlockFace()).getLocation().add(0.5, 0, 0.5);
        } else {
            loc = player.getLocation().add(player.getLocation().getDirection().setY(0).normalize().multiply(2));
        }
        String name = pdc.getOrDefault(kName, PersistentDataType.STRING, "Hund");
        String collar = pdc.getOrDefault(kCollar, PersistentDataType.STRING, "RED");
        boolean baby = pdc.getOrDefault(kBaby, PersistentDataType.BOOLEAN, false);
        item.setAmount(item.getAmount() - 1);
        ritual(player, loc, name, data, collar, baby);
    }

    private void ritual(Player player, Location loc, String name, byte[] data, String collar, boolean baby) {
        player.showTitle(Title.title(Ui.mm("<#9FE8FF><b>Erweckungsritual"), Ui.mm("<gray>" + Ui.esc(name) + " kehrt zurück …"),
                Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(3500), Duration.ofMillis(600))));
        loc.getWorld().playSound(loc, Sound.BLOCK_BEACON_ACTIVATE, 1f, 0.7f);
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (t >= 100) {
                    cancel();
                    revive(player, loc, name, data, collar, baby);
                    return;
                }
                double progress = t / 100.0;
                for (int i = 0; i < 3; i++) {
                    double a = t * 0.35 + i * Math.PI * 2 / 3;
                    double r = 1.6 * (1 - progress) + 0.3;
                    Location p = loc.clone().add(Math.cos(a) * r, 0.1 + progress * 1.6, Math.sin(a) * r);
                    loc.getWorld().spawnParticle(Particle.SOUL, p, 1, 0, 0, 0, 0);
                    loc.getWorld().spawnParticle(Particle.END_ROD, p, 1, 0, 0, 0, 0);
                }
                if (t % 20 == 0) loc.getWorld().playSound(loc, Sound.PARTICLE_SOUL_ESCAPE, 1f, 0.6f + (float) progress);
                if (t % 4 == 0) loc.getWorld().spawnParticle(Particle.SCULK_SOUL, loc.clone().add(0, 0.2, 0), 2, 0.6, 0.1, 0.6, 0.01);
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void revive(Player player, Location loc, String name, byte[] data, String collar, boolean baby) {
        loc.getWorld().strikeLightningEffect(loc);
        Wolf wolf = loc.getWorld().spawn(loc, Wolf.class, w -> {
            try {
                w.getPersistentDataContainer().readFromBytes(data, true);
            } catch (IOException e) {
                plugin.getLogger().warning("Seelendaten von " + name + " sind beschädigt: " + e.getMessage());
            }
            if (baby) w.setAge(-24000);
        });
        wolf.setTamed(true);
        wolf.setOwner(player);
        wolf.setPersistent(true);
        DogData d = new DogData(wolf);
        plugin.dogs().applyLook(wolf, d.breed());
        try {
            wolf.setCollarColor(DyeColor.valueOf(collar));
        } catch (IllegalArgumentException ignored) {
            // Standardfarbe behalten
        }
        d.mode(DogData.Mode.FOLGEN);
        d.armor(d.maxArmor());
        d.hunger(Math.max(d.hunger(), 60));
        d.energy(Math.max(d.energy(), 60));
        plugin.dogs().applyAttributes(wolf);
        wolf.setHealth(DogManager.maxHealth(wolf));
        plugin.dogs().updateName(wolf);
        plugin.index().update(wolf);
        plugin.index().save();
        plugin.behavior().applyEffects(wolf, d);
        wolf.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, wolf.getLocation().add(0, 0.6, 0), 60, 0.4, 0.5, 0.4, 0.35);
        wolf.getWorld().spawnParticle(Particle.HEART, wolf.getLocation().add(0, wolf.getHeight() + 0.2, 0), 8, 0.4, 0.3, 0.4, 0);
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ITEM_TOTEM_USE, 0.8f, 1.2f);
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 1f, 1.2f);
        if (player.isOnline()) {
            player.sendMessage(Ui.msg("<#9FE8FF>" + Ui.esc(name) + " ist zurück!</#9FE8FF> Alle Fähigkeiten, das Training und die Bindung sind wie zuvor."));
        }
    }
}
