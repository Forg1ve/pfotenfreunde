package de.pfotenfreunde.contract;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogIndex;
import de.pfotenfreunde.gui.Ui;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hundeverträge: Der Besitzer stellt im Hund-Menü einen Vertrag aus (optional für einen bestimmten
 * Spieler und mit Preis). Der Vertrag ist ein Item, das man weitergeben kann. Wer ihn mit Rechtsklick
 * unterschreibt, wird neuer Besitzer. Jeder Vertrag gilt genau einmal; ein neuer Vertrag für denselben
 * Hund macht den alten ungültig. Der Aussteller kann seinen Vertrag per Rechtsklick widerrufen.
 */
@SuppressWarnings("UnstableApiUsage")
public final class ContractManager {

    public enum Status { AKTIV, ERFUELLT, WIDERRUFEN, UNGUELTIG }

    public static final class Contract {
        public UUID id, dog, seller, buyer;
        public String sellerName, buyerName, dogName, breed;
        public int price, level;
        public long created;
        public Status status = Status.AKTIV;
    }

    private static final ClickCallback.Options ONCE = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(5)).build();

    private final Pfotenfreunde plugin;
    private final File file;
    private final NamespacedKey idKey;
    private final Map<UUID, Contract> contracts = new HashMap<>();
    private final Map<UUID, Integer> payouts = new HashMap<>();

    public ContractManager(Pfotenfreunde plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "vertraege.yml");
        this.idKey = new NamespacedKey(plugin, "vertrag");
        load();
    }

    // ------------------------------------------------------------------ Speichern

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = yml.getConfigurationSection("vertraege");
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                ConfigurationSection s = sec.getConfigurationSection(key);
                if (s == null) continue;
                try {
                    Contract c = new Contract();
                    c.id = UUID.fromString(key);
                    c.dog = UUID.fromString(s.getString("hund", ""));
                    c.seller = UUID.fromString(s.getString("verkaeufer", ""));
                    String b = s.getString("kaeufer", "");
                    c.buyer = b.isEmpty() ? null : UUID.fromString(b);
                    c.sellerName = s.getString("verkaeufer-name", "?");
                    c.buyerName = s.getString("kaeufer-name", "");
                    c.dogName = s.getString("hund-name", "Hund");
                    c.breed = s.getString("rasse", "mischling");
                    c.price = s.getInt("preis");
                    c.level = s.getInt("stufe");
                    c.created = s.getLong("erstellt");
                    c.status = Status.valueOf(s.getString("status", "AKTIV"));
                    contracts.put(c.id, c);
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("Ungültiger Vertrag in vertraege.yml: " + key);
                }
            }
        }
        ConfigurationSection pay = yml.getConfigurationSection("auszahlungen");
        if (pay != null) for (String key : pay.getKeys(false)) payouts.put(UUID.fromString(key), pay.getInt(key));
    }

    public void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Contract c : contracts.values()) {
            String p = "vertraege." + c.id + ".";
            yml.set(p + "status", c.status.name());
            yml.set(p + "hund", c.dog.toString());
            yml.set(p + "hund-name", c.dogName);
            yml.set(p + "rasse", c.breed);
            yml.set(p + "stufe", c.level);
            yml.set(p + "verkaeufer", c.seller.toString());
            yml.set(p + "verkaeufer-name", c.sellerName);
            yml.set(p + "kaeufer", c.buyer == null ? "" : c.buyer.toString());
            yml.set(p + "kaeufer-name", c.buyerName == null ? "" : c.buyerName);
            yml.set(p + "preis", c.price);
            yml.set(p + "erstellt", c.created);
        }
        for (Map.Entry<UUID, Integer> e : payouts.entrySet()) yml.set("auszahlungen." + e.getKey(), e.getValue());
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte vertraege.yml nicht speichern: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ Ausstellen

    /** Dialog im Hund-Menü: Empfänger und Preis festlegen. */
    public void openCreateDialog(Player seller, Wolf wolf) {
        DogData d = new DogData(wolf);
        int maxPrice = Math.max(0, plugin.getConfig().getInt("vertraege.max-preis", 256));
        List<DialogInput> inputs = new ArrayList<>();
        inputs.add(DialogInput.text("empfaenger", Ui.mm("Nur für Spieler (leer = jeder, der den Vertrag hat)"))
                .maxLength(16).width(260).build());
        if (maxPrice > 0) {
            inputs.add(DialogInput.numberRange("preis", Ui.mm("Preis in " + plugin.dogs().currencyName()), 0, maxPrice)
                    .step(1f).initial(0f).width(260).labelFormat("%s: %s").build());
        }
        Dialog dialog = Dialog.create(f -> f.empty()
                .base(DialogBase.builder(Ui.mm("<#E8C170><b>📜 Hundevertrag ausstellen"))
                        .body(List.of(DialogBody.plainMessage(Ui.mm(
                                "<gray>Hund: <white>" + Ui.esc(d.name()) + "</white> (" + d.breed().name() + ", Lv " + d.totalLevel() + ")\n"
                                        + "<gray>Du bekommst einen Vertrag ins Inventar. Gib ihn dem neuen Besitzer –\n"
                                        + "<gray>mit <white>Rechtsklick</white> unterschreibt er und der Hund gehört ihm.\n"
                                        + "<dark_gray>Ein neuer Vertrag macht ältere Verträge für diesen Hund ungültig."), 300)))
                        .inputs(inputs)
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.confirmation(
                        ActionButton.create(Ui.mm("<#7CFF7A>Vertrag ausstellen"), null, 140,
                                DialogAction.customClick((view, audience) -> {
                                    String name = view.getText("empfaenger");
                                    Float price = maxPrice > 0 ? view.getFloat("preis") : Float.valueOf(0);
                                    Bukkit.getScheduler().runTask(plugin, () -> create(seller, wolf, name,
                                            price == null ? 0 : Math.round(price)));
                                }, ONCE)),
                        ActionButton.create(Ui.mm("<gray>Abbrechen"), null, 140, null))));
        seller.showDialog(dialog);
    }

    private void create(Player seller, Wolf wolf, String buyerName, int price) {
        if (!wolf.isValid() || !seller.getUniqueId().equals(wolf.getOwnerUniqueId())) {
            seller.sendMessage(Ui.msg("Das ist nicht (mehr) dein Hund."));
            return;
        }
        UUID buyer = null;
        String cleanName = buyerName == null ? "" : buyerName.strip();
        if (!cleanName.isEmpty()) {
            OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(cleanName);
            if (target == null) {
                seller.sendMessage(Ui.msg("Spieler <white>" + Ui.esc(cleanName) + "</white> war noch nie auf dem Server."));
                return;
            }
            if (target.getUniqueId().equals(seller.getUniqueId())) {
                seller.sendMessage(Ui.msg("Du kannst keinen Vertrag mit dir selbst schließen."));
                return;
            }
            buyer = target.getUniqueId();
            cleanName = target.getName() == null ? cleanName : target.getName();
        }
        if (seller.getInventory().firstEmpty() < 0) {
            seller.sendMessage(Ui.msg("Mach erst einen Platz im Inventar frei."));
            return;
        }
        // ältere Verträge für diesen Hund werden ungültig
        for (Contract old : contracts.values()) {
            if (old.dog.equals(wolf.getUniqueId()) && old.status == Status.AKTIV) old.status = Status.UNGUELTIG;
        }
        DogData d = new DogData(wolf);
        Contract c = new Contract();
        c.id = UUID.randomUUID();
        c.dog = wolf.getUniqueId();
        c.seller = seller.getUniqueId();
        c.sellerName = seller.getName();
        c.buyer = buyer;
        c.buyerName = cleanName;
        c.dogName = d.name();
        c.breed = d.breed().id();
        c.level = d.totalLevel();
        c.price = Math.max(0, price);
        c.created = System.currentTimeMillis();
        contracts.put(c.id, c);
        save();
        seller.getInventory().addItem(item(c));
        seller.playSound(seller.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 1f);
        seller.playSound(seller.getLocation(), Sound.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 0.8f, 1.2f);
        seller.sendMessage(Ui.msg("📜 Vertrag für <white>" + Ui.esc(c.dogName) + "</white> ausgestellt"
                + (buyer == null ? "" : " – nur gültig für <white>" + Ui.esc(c.buyerName) + "</white>")
                + (c.price > 0 ? " – Preis <white>" + c.price + "× " + plugin.dogs().currencyName() + "</white>" : " – kostenlos")
                + ". Gib ihn dem neuen Besitzer."));
    }

    private ItemStack item(Contract c) {
        Breed b = Breeds.byId(c.breed);
        String color = b == null ? "#FFFFFF" : b.textColor();
        String date = new SimpleDateFormat("dd.MM.yyyy").format(new Date(c.created));
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Hund: <" + color + ">" + Ui.esc(c.dogName) + "</" + color + "> <dark_gray>(" + (b == null ? "?" : b.name()) + ", Lv " + c.level + ")");
        lore.add("<gray>Bisheriger Besitzer: <white>" + Ui.esc(c.sellerName));
        lore.add("<gray>Neuer Besitzer: <white>" + (c.buyer == null ? "wer unterschreibt" : Ui.esc(c.buyerName)));
        lore.add("<gray>Preis: " + (c.price > 0 ? "<white>" + c.price + "× " + plugin.dogs().currencyName() : "<#7CFF7A>kostenlos"));
        lore.add("<dark_gray>Ausgestellt am " + date + " · Nr. " + c.id.toString().substring(0, 8).toUpperCase());
        lore.add("");
        lore.add("<#9CFF8A>Rechtsklick: <gray>unterschreiben");
        lore.add("<dark_gray>Aussteller: Rechtsklick = widerrufen");
        ItemStack it = Ui.modelItem(Material.PAPER, "vertrag", "<#E8C170><b>📜 Hundevertrag: " + Ui.esc(c.dogName), lore);
        it.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        it.editPersistentDataContainer(pdc -> pdc.set(idKey, PersistentDataType.STRING, c.id.toString()));
        return it;
    }

    public boolean isContract(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getPersistentDataContainer().has(idKey, PersistentDataType.STRING);
    }

    private Contract of(ItemStack stack) {
        String id = stack.getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
        try {
            return id == null ? null : contracts.get(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ Benutzen

    /** Rechtsklick mit einem Vertrag in der Hand. */
    public void use(Player player, ItemStack stack) {
        Contract c = of(stack);
        String problem = c == null ? "Dieser Vertrag ist unbekannt." : validate(c, player, false);
        if (c != null && c.seller.equals(player.getUniqueId())) {
            if (c.status == Status.AKTIV) openRevokeDialog(player, c);
            else {
                stack.setAmount(0);
                player.sendMessage(Ui.msg("Der Vertrag war schon ungültig und wurde entsorgt."));
            }
            return;
        }
        if (problem != null) {
            player.sendMessage(Ui.msg("<#FF6B6B>" + problem));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            if (c == null || c.status != Status.AKTIV) stack.setAmount(0);
            return;
        }
        openSignDialog(player, c);
    }

    /** @return Fehlermeldung oder null, wenn der Vertrag unterschrieben werden kann */
    private String validate(Contract c, Player signer, boolean checkPayment) {
        if (c.status == Status.ERFUELLT) return "Dieser Vertrag wurde bereits erfüllt.";
        if (c.status == Status.WIDERRUFEN) return "Dieser Vertrag wurde vom Aussteller widerrufen.";
        if (c.status == Status.UNGUELTIG) return "Dieser Vertrag ist ungültig (es gibt einen neueren für diesen Hund).";
        DogIndex.Entry e = plugin.index().get(c.dog);
        if (e == null) {
            c.status = Status.UNGUELTIG;
            save();
            return "Den Hund aus diesem Vertrag gibt es nicht mehr.";
        }
        if (!e.owner.equals(c.seller)) {
            c.status = Status.UNGUELTIG;
            save();
            return "Der Hund gehört inzwischen jemand anderem – der Vertrag ist ungültig.";
        }
        if (c.buyer != null && !c.buyer.equals(signer.getUniqueId())) return "Dieser Vertrag ist nur für " + c.buyerName + " bestimmt.";
        int max = plugin.getConfig().getInt("adoption.max-hunde", 6);
        if (plugin.index().count(signer.getUniqueId()) >= max && !signer.hasPermission("pfotenfreunde.unbegrenzt")) {
            return "Du hast schon " + max + " Hunde – mehr gehen nicht.";
        }
        if (checkPayment && c.price > 0 && !signer.getInventory().containsAtLeast(ItemStack.of(plugin.dogs().currency()), c.price)) {
            return "Dir fehlen " + c.price + "× " + plugin.dogs().currencyName() + " für diesen Vertrag.";
        }
        return null;
    }

    private void openSignDialog(Player player, Contract c) {
        Breed b = Breeds.byId(c.breed);
        String price = c.price > 0 ? "<white>" + c.price + "× " + plugin.dogs().currencyName() + "</white> <gray>(geht an " + Ui.esc(c.sellerName) + ")" : "<#7CFF7A>kostenlos";
        Dialog dialog = Dialog.create(f -> f.empty()
                .base(DialogBase.builder(Ui.mm("<#E8C170><b>📜 Hundevertrag unterschreiben?"))
                        .body(List.of(DialogBody.plainMessage(Ui.mm(
                                "<gray>Hund: <white>" + Ui.esc(c.dogName) + "</white> (" + (b == null ? "?" : b.name()) + ", Lv " + c.level + ")\n"
                                        + "<gray>Bisheriger Besitzer: <white>" + Ui.esc(c.sellerName) + "\n"
                                        + "<gray>Preis: " + price + "\n\n"
                                        + "<gray>Mit deiner Unterschrift gehört der Hund dir und kommt zu dir.\n"
                                        + "<gray>Training und Fähigkeiten bleiben erhalten, die Bindung beginnt neu."), 300)))
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.confirmation(
                        ActionButton.create(Ui.mm("<#7CFF7A>✍ Unterschreiben"), null, 140,
                                DialogAction.customClick((view, audience) -> Bukkit.getScheduler().runTask(plugin, () -> sign(player, c.id)), ONCE)),
                        ActionButton.create(Ui.mm("<gray>Abbrechen"), null, 140, null))));
        player.showDialog(dialog);
    }

    private void sign(Player buyer, UUID contractId) {
        Contract c = contracts.get(contractId);
        if (c == null || !buyer.isOnline()) return;
        String problem = validate(c, buyer, true);
        if (problem != null) {
            buyer.sendMessage(Ui.msg("<#FF6B6B>" + problem));
            return;
        }
        ItemStack contractItem = findItem(buyer, contractId);
        if (contractItem == null) {
            buyer.sendMessage(Ui.msg("Du musst den Vertrag dabeihaben."));
            return;
        }
        DogIndex.Entry entry = plugin.index().get(c.dog);
        Wolf loaded = plugin.dogs().loaded(c.dog);
        if (loaded != null) {
            complete(buyer, c, loaded, contractItem);
            return;
        }
        Location last = entry.location();
        if (last == null) {
            buyer.sendMessage(Ui.msg("Der Hund konnte nicht gefunden werden – versuche es später noch einmal."));
            return;
        }
        last.getWorld().getChunkAtAsync(last).thenAccept(chunk -> Bukkit.getScheduler().runTask(plugin, () -> {
            Wolf w = plugin.dogs().loaded(c.dog);
            if (w == null) {
                buyer.sendMessage(Ui.msg("Der Hund konnte nicht gefunden werden – versuche es später noch einmal."));
                return;
            }
            // erneut prüfen, es ist Zeit vergangen
            String again = validate(c, buyer, true);
            ItemStack item = findItem(buyer, contractId);
            if (again != null || item == null) {
                buyer.sendMessage(Ui.msg("<#FF6B6B>" + (again != null ? again : "Du musst den Vertrag dabeihaben.")));
                return;
            }
            complete(buyer, c, w, item);
        }));
    }

    private void complete(Player buyer, Contract c, Wolf wolf, ItemStack contractItem) {
        if (!c.seller.equals(wolf.getOwnerUniqueId())) {
            c.status = Status.UNGUELTIG;
            save();
            buyer.sendMessage(Ui.msg("<#FF6B6B>Der Hund gehört inzwischen jemand anderem – der Vertrag ist ungültig."));
            return;
        }
        if (c.price > 0) {
            buyer.getInventory().removeItem(ItemStack.of(plugin.dogs().currency(), c.price));
            pay(c.seller, c.price);
        }
        contractItem.setAmount(0);
        c.status = Status.ERFUELLT;

        plugin.training().stopFor(wolf);
        plugin.behavior().setMode(wolf, DogData.Mode.FOLGEN);
        wolf.setOwner(buyer);
        DogData d = new DogData(wolf);
        d.bond(10);
        plugin.dogs().updateName(wolf);
        plugin.index().update(wolf);
        plugin.index().save();
        save();
        plugin.dogs().teleportToOwner(wolf, buyer);
        wolf.getWorld().spawnParticle(Particle.HEART, wolf.getLocation().add(0, wolf.getHeight(), 0), 6, 0.4, 0.3, 0.4, 0);
        buyer.playSound(buyer.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.3f);
        buyer.sendMessage(Ui.msg("✍ Vertrag unterschrieben! <white>" + Ui.esc(d.name()) + "</white> gehört jetzt dir."));
        Player seller = Bukkit.getPlayer(c.seller);
        if (seller != null) {
            seller.sendMessage(Ui.msg("📜 <white>" + Ui.esc(buyer.getName()) + "</white> hat den Vertrag für <white>" + Ui.esc(d.name())
                    + "</white> unterschrieben." + (c.price > 0 ? " Du hast <white>" + c.price + "× " + plugin.dogs().currencyName() + "</white> erhalten." : "")));
        }
        plugin.getLogger().info("Vertrag " + c.id + ": " + d.name() + " von " + c.sellerName + " an " + buyer.getName()
                + (c.price > 0 ? " für " + c.price + " " + plugin.dogs().currency() : ""));
    }

    private ItemStack findItem(Player player, UUID contractId) {
        for (ItemStack it : player.getInventory().getContents()) {
            if (!isContract(it)) continue;
            Contract c = of(it);
            if (c != null && c.id.equals(contractId)) return it;
        }
        return null;
    }

    private void openRevokeDialog(Player seller, Contract c) {
        Dialog dialog = Dialog.create(f -> f.empty()
                .base(DialogBase.builder(Ui.mm("<#FF8A8A><b>Vertrag widerrufen?"))
                        .body(List.of(DialogBody.plainMessage(Ui.mm(
                                "<gray>Der Vertrag für <white>" + Ui.esc(c.dogName) + "</white> wird ungültig.\n"
                                        + "<gray>Niemand kann ihn danach noch unterschreiben."), 300)))
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.confirmation(
                        ActionButton.create(Ui.mm("<#FF8A8A>Widerrufen"), null, 140,
                                DialogAction.customClick((view, audience) -> Bukkit.getScheduler().runTask(plugin, () -> {
                                    if (c.status == Status.AKTIV) c.status = Status.WIDERRUFEN;
                                    save();
                                    ItemStack it = findItem(seller, c.id);
                                    if (it != null) it.setAmount(0);
                                    seller.sendMessage(Ui.msg("Der Vertrag für " + Ui.esc(c.dogName) + " wurde widerrufen."));
                                }), ONCE)),
                        ActionButton.create(Ui.mm("<gray>Behalten"), null, 140, null))));
        seller.showDialog(dialog);
    }

    /** Macht alle aktiven Verträge eines Hundes ungültig (z. B. wenn er stirbt oder abgegeben wird). */
    public void voidFor(UUID dog) {
        boolean changed = false;
        for (Contract c : contracts.values()) {
            if (c.dog.equals(dog) && c.status == Status.AKTIV) {
                c.status = Status.UNGUELTIG;
                changed = true;
            }
        }
        if (changed) save();
    }

    public Contract activeFor(UUID dog) {
        for (Contract c : contracts.values()) if (c.dog.equals(dog) && c.status == Status.AKTIV) return c;
        return null;
    }

    // ------------------------------------------------------------------ Auszahlung

    private void pay(UUID seller, int amount) {
        Player p = Bukkit.getPlayer(seller);
        if (p != null) {
            give(p, amount);
        } else {
            payouts.merge(seller, amount, Integer::sum);
        }
    }

    private void give(Player p, int amount) {
        Material cur = plugin.dogs().currency();
        int left = amount;
        while (left > 0) {
            int n = Math.min(left, cur.getMaxStackSize());
            for (ItemStack rest : p.getInventory().addItem(ItemStack.of(cur, n)).values()) {
                p.getWorld().dropItemNaturally(p.getLocation(), rest);
            }
            left -= n;
        }
    }

    /** Beim Joinen: offene Erlöse aus Verträgen auszahlen. */
    public void payoutOnJoin(Player p) {
        Integer amount = payouts.remove(p.getUniqueId());
        if (amount == null || amount <= 0) return;
        give(p, amount);
        save();
        p.sendMessage(Ui.msg("📜 Während du weg warst, wurden Hundeverträge erfüllt: <white>+" + amount + "× "
                + plugin.dogs().currencyName() + "</white>."));
    }
}
