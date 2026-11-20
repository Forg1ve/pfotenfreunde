package de.pfotenfreunde.dog;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.gui.DogMenu;
import de.pfotenfreunde.gui.Ui;
import de.pfotenfreunde.item.CustomItems;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Tag;
import org.bukkit.entity.AnimalTamer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTameEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Alle Spiel-Ereignisse rund um Hunde. */
public final class DogListener implements Listener {

    private final Pfotenfreunde plugin;
    private final Map<UUID, Long> whistleCooldown = new HashMap<>();

    public DogListener(Pfotenfreunde plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ Interaktion mit dem Hund

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !(event.getRightClicked() instanceof Wolf wolf)) return;
        Player player = event.getPlayer();

        if (plugin.training().isTraining(player)) {
            event.setCancelled(true);
            plugin.training().input(player, wolf);
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        CustomItems.Type custom = CustomItems.typeOf(hand);
        if (plugin.contracts().isContract(hand)) {
            event.setCancelled(true);
            plugin.contracts().use(player, hand);
            return;
        }

        // Normale (Vanilla-)Wölfe werden nie angefasst – auch keine bereits gezähmten.
        if (!DogData.isDog(wolf)) return;

        // Ein wütender Hund lässt sich mit einem Leckerli beruhigen
        if (custom == CustomItems.Type.LECKERLI && plugin.care().isAngryAtPlayer(wolf)
                && (DogManager.isOwner(wolf, player) || plugin.care().mayCalmAsVictim(wolf, player))) {
            event.setCancelled(true);
            plugin.care().calm(player, wolf);
            return;
        }

        if (!DogManager.isOwner(wolf, player)) {
            if (player.isSneaking()) {
                event.setCancelled(true);
                AnimalTamer owner = wolf.getOwner();
                DogData d = new DogData(wolf);
                player.sendActionBar(Ui.mm("<" + d.breed().textColor() + ">" + Ui.esc(d.name()) + "</" + d.breed().textColor() + "> <gray>("
                        + d.breed().name() + ", Lv " + d.totalLevel() + ") gehört <white>" + Ui.esc(owner == null ? "niemandem" : owner.getName())));
            }
            return;
        }

        if (custom == CustomItems.Type.LECKERLI) {
            event.setCancelled(true);
            plugin.care().feedTreat(player, wolf);
            return;
        }
        if (custom == CustomItems.Type.BUERSTE) {
            event.setCancelled(true);
            plugin.care().brush(player, wolf);
            return;
        }
        if (custom == CustomItems.Type.BALL) {
            event.setCancelled(true);
            plugin.behavior().throwBall(player);
            return;
        }
        if (custom == CustomItems.Type.PFEIFE) {
            event.setCancelled(true);
            return;
        }
        // Im Reitmodus aufsitzen (Rechtsklick ohne Schleichen, keine Plugin-Items, kein Futter)
        if (!player.isSneaking() && custom == null && !Tag.ITEMS_WOLF_FOOD.isTagged(hand.getType())
                && new DogData(wolf).ride() && plugin.rides().tryMount(player, wolf)) {
            event.setCancelled(true);
            return;
        }
        if (player.isSneaking() && (hand.isEmpty() || custom != null || !Tag.ITEMS_WOLF_FOOD.isTagged(hand.getType()))) {
            event.setCancelled(true);
            new DogMenu(plugin, player, wolf).open(player);
            return;
        }
        if (Tag.ITEMS_WOLF_FOOD.isTagged(hand.getType())) {
            int nutrition = hand.getType().name().startsWith("COOKED") ? 5 : 3;
            plugin.care().feedMeat(wolf, nutrition);
        }
    }

    private static Breed randomBreed() {
        List<Breed> pool = new ArrayList<>();
        for (Breed b : Breeds.all()) {
            int w = switch (b.tier()) {
                case GEWOEHNLICH -> 4;
                case SELTEN -> 2;
                case EPISCH -> 1;
            };
            if (b.id().equals("mischling")) w = 8;
            for (int i = 0; i < w; i++) pool.add(b);
        }
        return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }

    @EventHandler(ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        // Schleichen + Linksklick: Rufliste (mit Pfeife überall, mit leerer Hand nur in die Luft – stört kein Abbauen)
        if (event.getPlayer().isSneaking() && (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK)) {
            ItemStack held = event.getItem();
            boolean whistle = CustomItems.is(held, CustomItems.Type.PFEIFE);
            boolean emptyAir = (held == null || held.isEmpty()) && event.getAction() == Action.LEFT_CLICK_AIR;
            if ((whistle || emptyAir) && plugin.index().count(event.getPlayer().getUniqueId()) > 0) {
                event.setCancelled(true);
                new de.pfotenfreunde.gui.CallMenu(plugin, event.getPlayer()).open(event.getPlayer());
            }
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        if (plugin.contracts().isContract(event.getItem())) {
            event.setCancelled(true);
            plugin.contracts().use(player, event.getItem());
            return;
        }
        CustomItems.Type type = CustomItems.typeOf(event.getItem());
        if (type == null) return;
        switch (type) {
            case BALL -> {
                event.setCancelled(true);
                plugin.behavior().throwBall(player);
            }
            case PFEIFE -> {
                event.setCancelled(true);
                long now = System.currentTimeMillis();
                Long last = whistleCooldown.get(player.getUniqueId());
                if (last != null && now - last < 1500) return;
                whistleCooldown.put(player.getUniqueId(), now);
                plugin.behavior().whistle(player, player.isSneaking());
            }
            case BUERSTE -> event.setCancelled(true);
            case LECKERLI -> {
                // Leckerli sind für Hunde – Spieler essen sie nicht
            }
        }
    }

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent event) {
        if (CustomItems.is(event.getItem(), CustomItems.Type.LECKERLI)) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(Ui.mm("<gray>Die sind für deinen Hund! <dark_gray>(Rechtsklick auf ihn)"));
        }
    }

    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        if (plugin.training().isTraining(event.getPlayer())) {
            event.setCancelled(true);
            plugin.training().input(event.getPlayer());
        }
    }

    // ------------------------------------------------------------------ Zähmen und Züchten

    @EventHandler(ignoreCancelled = true)
    public void onTame(EntityTameEvent event) {
        if (!(event.getEntity() instanceof Wolf wolf) || !(event.getOwner() instanceof Player player)) return;
        String setting = plugin.getConfig().getString("frisch-gezaehmte-woelfe", "anbieten").toLowerCase(java.util.Locale.ROOT);
        if (setting.equals("aus")) return;
        // Nur der Standard-Wolf (Taiga-Wolf, "pale"). Biom-Wölfe (Ashen, Rusty, Spotted, ...) bleiben immer normal.
        if (!isStandardWolf(wolf)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!wolf.isValid() || DogData.isDog(wolf) || !player.isOnline()) return;
            if (setting.equals("automatisch")) {
                convert(player, wolf);
                return;
            }
            // Standard: nur anbieten – der Spieler entscheidet selbst
            player.sendMessage(Ui.msg("Gezähmt! Möchtest du aus deinem Wolf einen Rassehund machen? ")
                    .append(Ui.mm("<#7CFF7A><b>[Ja, Rasse zuweisen]</b>")
                            .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(Ui.mm("<gray>Er bekommt eine zufällige Rasse,\n<gray>Training, Pflege und ein Menü.\n<#FF8A8A>Lässt sich nicht rückgängig machen.")))
                            .clickEvent(net.kyori.adventure.text.event.ClickEvent.callback(audience -> {
                                if (wolf.isValid() && !DogData.isDog(wolf) && DogManager.isOwner(wolf, player)) convert(player, wolf);
                            }, net.kyori.adventure.text.event.ClickCallback.Options.builder().uses(1).lifetime(java.time.Duration.ofMinutes(10)).build())))
                    .append(Ui.mm(" <dark_gray>(sonst bleibt er ein normaler Wolf)")));
        });
    }

    private void convert(Player player, Wolf wolf) {
        Breed breed = randomBreed();
        plugin.dogs().makeDog(wolf, breed, player, breed.name());
        player.sendMessage(Ui.msg("Dein Wolf entpuppt sich als <" + breed.textColor() + ">" + breed.name() + "</"
                + breed.textColor() + ">! <white>Schleichen + Rechtsklick</white> öffnet sein Menü."));
    }

    static boolean isStandardWolf(Wolf wolf) {
        try {
            return wolf.getVariant().getKey().equals(Wolf.Variant.PALE.getKey());
        } catch (RuntimeException e) {
            return false;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (!(event.getEntity() instanceof Wolf child)) return;
        if (!(event.getMother() instanceof Wolf mother) || !(event.getFather() instanceof Wolf father)) return;
        if (!DogData.isDog(mother) && !DogData.isDog(father)) return;
        Player breeder = event.getBreeder() instanceof Player p ? p : DogManager.owner(mother);
        if (breeder == null) return;
        Breed a = DogData.isDog(mother) ? new DogData(mother).breed() : null;
        Breed b = DogData.isDog(father) ? new DogData(father).breed() : null;
        Breed result;
        if (a == null) result = b;
        else if (b == null) result = a;
        else if (!a.equals(b) && ThreadLocalRandom.current().nextDouble() < 0.15) result = Breeds.byId("mischling");
        else result = ThreadLocalRandom.current().nextBoolean() ? a : b;
        final Breed breed = result;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!child.isValid()) return;
            plugin.dogs().makeDog(child, breed, breeder, "Welpe");
            breeder.sendMessage(Ui.msg("Ein <" + breed.textColor() + ">" + breed.name() + "</" + breed.textColor() + ">-Welpe ist geboren! 🐶"));
        });
    }

    // ------------------------------------------------------------------ Kampf und Tod

    /** Hunde greifen nie Villager, Tiere, Golems oder neutrale Mobs an. */
    @EventHandler(ignoreCancelled = true)
    public void onTarget(org.bukkit.event.entity.EntityTargetLivingEntityEvent event) {
        if (!(event.getEntity() instanceof Wolf wolf) || !DogData.isDog(wolf)) return;
        LivingEntity target = event.getTarget();
        if (target instanceof Player p && plugin.care().isCalmedTowards(wolf, p)) {
            event.setCancelled(true);
            return;
        }
        if (target == null || target instanceof Player) return;
        if (!Hostility.isHostile(target) && !plugin.behavior().isRetaliationTarget(wolf, target)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDogAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Wolf wolf) || !DogData.isDog(wolf)) return;
        Entity victim = event.getEntity();
        if (victim instanceof Player || Hostility.isHostile(victim) || plugin.behavior().isRetaliationTarget(wolf, victim)) return;
        event.setCancelled(true);
        wolf.setTarget(null);
    }

    /** Rüstungspunkte nehmen bei jedem Angriff ab. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDogHurt(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Wolf wolf) || !DogData.isDog(wolf)) return;
        // Von einem Mob angegriffen (auch per Pfeil/Feuerball) → zurückbeißen
        Entity damager = event.getDamager();
        if (damager instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof LivingEntity shooter) damager = shooter;
        if (damager instanceof LivingEntity attacker && !(attacker instanceof Player)) plugin.behavior().retaliate(wolf, attacker);
        DogData d = new DogData(wolf);
        double before = d.armor();
        plugin.behavior().onArmorHit(wolf);
        if (before <= 0) return;
        double loss = Math.max(1, Math.round(event.getDamage() / 3.0));
        d.armor(before - loss);
        plugin.dogs().applyArmor(wolf);
        Player owner = DogManager.owner(wolf);
        if (d.armor() <= 0) {
            wolf.getWorld().playSound(wolf.getLocation(), org.bukkit.Sound.ITEM_SHIELD_BREAK, 0.8f, 1.1f);
            if (owner != null) owner.sendActionBar(Ui.mm("<#FF8A8A>" + Ui.esc(d.name()) + "s Rüstung ist aufgebraucht!"));
        } else if (owner != null && owner.getWorld() == wolf.getWorld()
                && owner.getLocation().distanceSquared(wolf.getLocation()) < 32 * 32) {
            owner.sendActionBar(Ui.mm("<#A9B4C2>🛡 " + Ui.esc(d.name()) + ": Rüstung "
                    + Ui.bar(d.armor(), d.maxArmor(), 10, "#A9B4C2") + " <white>" + (int) d.armor() + "/" + d.maxArmor()));
        }
    }

    /** Greift ein beruhigter Spieler erneut an, darf sich der Hund wieder wehren. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerAttacksAgain(EntityDamageByEntityEvent event) {
        Player attacker = event.getDamager() instanceof Player p ? p
                : event.getDamager() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player p2 ? p2 : null;
        if (attacker == null) return;
        Entity victim = event.getEntity();
        if (victim instanceof Wolf w && DogData.isDog(w)) {
            plugin.care().forgetCalm(w.getUniqueId(), attacker.getUniqueId());
        } else if (victim instanceof Player owner) {
            for (Wolf w : plugin.dogs().loadedDogs(owner.getUniqueId())) plugin.care().forgetCalm(w.getUniqueId(), attacker.getUniqueId());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Wolf wolf) || !DogData.isDog(wolf)) return;
        if (event.getDamager() instanceof Player p && DogManager.isOwner(wolf, p)
                && !plugin.getConfig().getBoolean("besitzer-kann-hund-verletzen", false)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead instanceof Wolf wolf && DogData.isDog(wolf)) {
            DogData d = new DogData(wolf);
            plugin.souls().onDeath(wolf);
            plugin.index().remove(wolf.getUniqueId());
            plugin.index().save();
            plugin.care().forget(wolf.getUniqueId());
            plugin.contracts().voidFor(wolf.getUniqueId());
            UUID ownerId = wolf.getOwnerUniqueId();
            if (ownerId != null) {
                OfflinePlayer off = Bukkit.getOfflinePlayer(ownerId);
                if (off.getPlayer() != null) {
                    off.getPlayer().sendMessage(Ui.msg("<#FF6B6B>💔 " + Ui.esc(d.name()) + " (" + d.breed().name() + ", Lv " + d.totalLevel()
                            + ") ist gestorben.</#FF6B6B> <dark_gray>" + causeText(wolf)));
                }
            }
            return;
        }
        if (dead instanceof Monster && dead.getLastDamageCause() instanceof EntityDamageByEntityEvent last
                && last.getDamager() instanceof Wolf killer && DogData.isDog(killer)) {
            DogData d = new DogData(killer);
            plugin.dogs().addXp(killer, Skill.KAMPF, 6, true);
            if (d.mode() == DogData.Mode.WACHE) plugin.dogs().addXp(killer, Skill.BEWACHEN, 5, true);
        }
    }

    private static String causeText(Wolf wolf) {
        EntityDamageEvent cause = wolf.getLastDamageCause();
        if (cause instanceof EntityDamageByEntityEvent e) {
            Entity damager = e.getDamager();
            return "(" + damager.getName() + ")";
        }
        return cause == null ? "" : "(" + cause.getCause().name().toLowerCase().replace('_', ' ') + ")";
    }

    // ------------------------------------------------------------------ Laden, Joinen

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity e : event.getEntities()) {
            if (!(e instanceof Wolf wolf) || !DogData.isDog(wolf)) continue;
            plugin.behavior().onLoad(wolf);
            plugin.rides().onLoad(wolf);
            plugin.dogs().applyAttributes(wolf);
            if (wolf.getOwnerUniqueId() != null) plugin.index().update(wolf);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            plugin.sendPack(player);
            plugin.contracts().payoutOnJoin(player);
            plugin.souls().giveOnJoin(player);
        }, 15L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.training().stop(event.getPlayer());
        whistleCooldown.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onPackStatus(PlayerResourcePackStatusEvent event) {
        switch (event.getStatus()) {
            case DECLINED -> event.getPlayer().sendMessage(Ui.msg("Ohne Ressourcenpaket sehen die Hunderassen kaputt aus. "
                    + "<white>/hund pack</white> lädt es erneut."));
            case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD -> {
                event.getPlayer().sendMessage(Ui.msg("<#FF6B6B>Das Ressourcenpaket konnte nicht geladen werden.</#FF6B6B> "
                        + "Bitte dem Server-Admin Bescheid sagen. <dark_gray>(" + event.getStatus() + ")"));
                plugin.getLogger().warning("Ressourcenpaket bei " + event.getPlayer().getName() + ": " + event.getStatus()
                        + " – ist der Port " + plugin.getConfig().getInt("ressourcenpaket.port") + " erreichbar? Siehe config.yml.");
            }
            default -> {
            }
        }
    }
}
