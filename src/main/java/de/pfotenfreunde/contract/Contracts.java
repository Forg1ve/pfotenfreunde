package de.pfotenfreunde.contract;

import com.mojang.authlib.GameProfile;
import de.pfotenfreunde.Config;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.data.PfotenData;
import de.pfotenfreunde.dog.DogBrain;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogEntity;
import de.pfotenfreunde.dog.Dogs;
import de.pfotenfreunde.gui.ConfirmMenu;
import de.pfotenfreunde.gui.Prompt;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.train.Training;
import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Hundeverträge: Der Besitzer stellt im Hund-Menü einen Vertrag aus (optional für einen bestimmten
 * Spieler und mit Preis). Der Vertrag ist ein Item, das man weitergeben kann. Wer ihn mit Rechtsklick
 * unterschreibt, wird neuer Besitzer. Jeder Vertrag gilt genau einmal; ein neuer Vertrag für denselben
 * Hund macht den alten ungültig. Der Aussteller kann seinen Vertrag per Rechtsklick widerrufen.
 */
public final class Contracts {

    private static final Logger LOG = LoggerFactory.getLogger("pfotenfreunde");
    public static final String TAG = "PfotenVertrag";

    public enum Status { AKTIV, ERFUELLT, WIDERRUFEN, UNGUELTIG }

    public static final class Contract {
        public UUID id, dog, seller, buyer;
        public String sellerName = "?", buyerName = "", dogName = "Hund", breed = "mischling";
        public int price, level;
        public long created;
        public Status status = Status.AKTIV;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putUUID("dog", dog);
            t.putUUID("seller", seller);
            if (buyer != null) t.putUUID("buyer", buyer);
            t.putString("sellerName", sellerName);
            t.putString("buyerName", buyerName == null ? "" : buyerName);
            t.putString("dogName", dogName);
            t.putString("breed", breed);
            t.putInt("price", price);
            t.putInt("level", level);
            t.putLong("created", created);
            t.putString("status", status.name());
            return t;
        }

        static Contract load(UUID id, CompoundTag t) {
            Contract c = new Contract();
            c.id = id;
            c.dog = t.getUUID("dog");
            c.seller = t.getUUID("seller");
            c.buyer = t.hasUUID("buyer") ? t.getUUID("buyer") : null;
            c.sellerName = t.getString("sellerName");
            c.buyerName = t.getString("buyerName");
            c.dogName = t.getString("dogName");
            c.breed = t.getString("breed");
            c.price = t.getInt("price");
            c.level = t.getInt("level");
            c.created = t.getLong("created");
            try {
                c.status = Status.valueOf(t.getString("status"));
            } catch (IllegalArgumentException e) {
                c.status = Status.UNGUELTIG;
            }
            return c;
        }
    }

    private Contracts() {
    }

    // ------------------------------------------------------------------ Speichern (in PfotenData)

    private static CompoundTag section() {
        return PfotenData.get().section("vertraege");
    }

    private static Contract get(UUID id) {
        CompoundTag sec = section();
        String key = id.toString();
        return sec.contains(key) ? Contract.load(id, sec.getCompound(key)) : null;
    }

    private static void put(Contract c) {
        section().put(c.id.toString(), c.save());
        PfotenData.get().setDirty();
    }

    private static List<Contract> all() {
        List<Contract> list = new ArrayList<>();
        CompoundTag sec = section();
        for (String key : sec.getAllKeys()) {
            try {
                list.add(Contract.load(UUID.fromString(key), sec.getCompound(key)));
            } catch (RuntimeException e) {
                LOG.warn("Ungültiger Vertrag {}", key);
            }
        }
        return list;
    }

    // ------------------------------------------------------------------ Ausstellen

    /** Über den Chat: Empfänger und Preis festlegen. */
    public static void startCreate(ServerPlayer seller, DogEntity dog) {
        DogData d = dog.data();
        Prompt.ask(seller, "<#E8C170><b>📜 Hundevertrag für " + Ui.esc(d.name()) + "</b></#E8C170> <gray>– Für welchen Spieler? "
                + "Schreib einen <white>Spielernamen</white> oder <white>jeder</white>.", who -> {
            int maxPrice = Math.max(0, Config.VERTRAG_MAX_PREIS.get());
            if (maxPrice <= 0) {
                create(seller, dog, who, 0);
                return;
            }
            Prompt.ask(seller, "<#E8C170>Preis in " + Dogs.currencyName() + "?</#E8C170> <gray>Zahl von <white>0</white> (kostenlos) bis <white>"
                    + maxPrice + "</white>.", raw -> {
                int price;
                try {
                    price = Integer.parseInt(raw.replaceAll("[^0-9]", ""));
                } catch (NumberFormatException e) {
                    Ui.send(seller, "Das ist keine Zahl – Vertrag abgebrochen.");
                    return;
                }
                create(seller, dog, who, Math.min(maxPrice, price));
            });
        });
    }

    private static void create(ServerPlayer seller, DogEntity dog, String buyerName, int price) {
        if (!dog.isAlive() || !seller.getUUID().equals(dog.getOwnerUUID())) {
            Ui.send(seller, "Das ist nicht (mehr) dein Hund.");
            return;
        }
        UUID buyer = null;
        String cleanName = buyerName == null ? "" : buyerName.strip();
        if (cleanName.equalsIgnoreCase("jeder") || cleanName.equals("-")) cleanName = "";
        if (!cleanName.isEmpty()) {
            Optional<GameProfile> target = profile(seller.server, cleanName);
            if (target.isEmpty()) {
                Ui.send(seller, "Spieler <white>" + Ui.esc(cleanName) + "</white> war noch nie auf dem Server.");
                return;
            }
            if (target.get().getId().equals(seller.getUUID())) {
                Ui.send(seller, "Du kannst keinen Vertrag mit dir selbst schließen.");
                return;
            }
            buyer = target.get().getId();
            cleanName = target.get().getName();
        }
        if (seller.getInventory().getFreeSlot() < 0) {
            Ui.send(seller, "Mach erst einen Platz im Inventar frei.");
            return;
        }
        for (Contract old : all()) {
            if (old.dog.equals(dog.getUUID()) && old.status == Status.AKTIV) {
                old.status = Status.UNGUELTIG;
                put(old);
            }
        }
        DogData d = dog.data();
        Contract c = new Contract();
        c.id = UUID.randomUUID();
        c.dog = dog.getUUID();
        c.seller = seller.getUUID();
        c.sellerName = seller.getGameProfile().getName();
        c.buyer = buyer;
        c.buyerName = cleanName;
        c.dogName = d.name();
        c.breed = dog.breed().id();
        c.level = d.totalLevel();
        c.price = Math.max(0, price);
        c.created = System.currentTimeMillis();
        put(c);
        Dogs.give(seller, item(c));
        Fx.ping(seller, SoundEvents.BOOK_PAGE_TURN, 1f, 1f);
        Fx.ping(seller, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 0.8f, 1.2f);
        Ui.send(seller, "📜 Vertrag für <white>" + Ui.esc(c.dogName) + "</white> ausgestellt"
                + (buyer == null ? "" : " – nur gültig für <white>" + Ui.esc(c.buyerName) + "</white>")
                + (c.price > 0 ? " – Preis <white>" + c.price + "× " + Dogs.currencyName() + "</white>" : " – kostenlos")
                + ". Gib ihn dem neuen Besitzer.");
    }

    private static Optional<GameProfile> profile(MinecraftServer server, String name) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) return Optional.of(online.getGameProfile());
        return server.getProfileCache() == null ? Optional.empty() : server.getProfileCache().get(name);
    }

    private static ItemStack item(Contract c) {
        Breed b = Breeds.byId(c.breed);
        String color = b == null ? "#FFFFFF" : b.textColor();
        String date = new SimpleDateFormat("dd.MM.yyyy").format(new Date(c.created));
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Hund: <" + color + ">" + Ui.esc(c.dogName) + "</" + color + "> <dark_gray>(" + (b == null ? "?" : b.name()) + ", Lv " + c.level + ")");
        lore.add("<gray>Bisheriger Besitzer: <white>" + Ui.esc(c.sellerName));
        lore.add("<gray>Neuer Besitzer: <white>" + (c.buyer == null ? "wer unterschreibt" : Ui.esc(c.buyerName)));
        lore.add("<gray>Preis: " + (c.price > 0 ? "<white>" + c.price + "× " + Dogs.currencyName() : "<#7CFF7A>kostenlos"));
        lore.add("<dark_gray>Ausgestellt am " + date + " · Nr. " + c.id.toString().substring(0, 8).toUpperCase());
        lore.add("");
        lore.add("<#9CFF8A>Rechtsklick: <gray>unterschreiben");
        lore.add("<dark_gray>Aussteller: Rechtsklick = widerrufen");
        ItemStack it = Ui.glow(Ui.item(PfotenItems.VERTRAG.get(), "<#E8C170><b>📜 Hundevertrag: " + Ui.esc(c.dogName), lore));
        it.getOrCreateTag().putString(TAG, c.id.toString());
        return it;
    }

    public static boolean isContract(ItemStack stack) {
        return stack != null && stack.is(PfotenItems.VERTRAG.get()) && stack.hasTag() && stack.getTag().contains(TAG);
    }

    private static Contract of(ItemStack stack) {
        try {
            return get(UUID.fromString(stack.getTag().getString(TAG)));
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ Benutzen

    /** Rechtsklick mit einem Vertrag in der Hand. */
    public static void use(ServerPlayer player, ItemStack stack) {
        Contract c = of(stack);
        if (c != null && c.seller.equals(player.getUUID())) {
            if (c.status == Status.AKTIV) openRevoke(player, c);
            else {
                stack.setCount(0);
                Ui.send(player, "Der Vertrag war schon ungültig und wurde entsorgt.");
            }
            return;
        }
        String problem = c == null ? "Dieser Vertrag ist unbekannt." : validate(c, player, false);
        if (problem != null) {
            Ui.send(player, "<#FF6B6B>" + problem);
            Fx.ping(player, SoundEvents.VILLAGER_NO, 1f, 1f);
            if (c == null || c.status != Status.AKTIV) stack.setCount(0);
            return;
        }
        openSign(player, c);
    }

    /** @return Fehlermeldung oder null, wenn der Vertrag unterschrieben werden kann */
    private static String validate(Contract c, ServerPlayer signer, boolean checkPayment) {
        if (c.status == Status.ERFUELLT) return "Dieser Vertrag wurde bereits erfüllt.";
        if (c.status == Status.WIDERRUFEN) return "Dieser Vertrag wurde vom Aussteller widerrufen.";
        if (c.status == Status.UNGUELTIG) return "Dieser Vertrag ist ungültig (es gibt einen neueren für diesen Hund).";
        PfotenData.Entry e = PfotenData.get().entry(c.dog);
        if (e == null) {
            c.status = Status.UNGUELTIG;
            put(c);
            return "Den Hund aus diesem Vertrag gibt es nicht mehr.";
        }
        if (!e.owner.equals(c.seller)) {
            c.status = Status.UNGUELTIG;
            put(c);
            return "Der Hund gehört inzwischen jemand anderem – der Vertrag ist ungültig.";
        }
        if (c.buyer != null && !c.buyer.equals(signer.getUUID())) return "Dieser Vertrag ist nur für " + c.buyerName + " bestimmt.";
        if (!Dogs.canTakeAnotherDog(signer)) return "Du hast schon " + Config.MAX_HUNDE.get() + " Hunde – mehr gehen nicht.";
        if (checkPayment && c.price > 0 && Dogs.countCurrency(signer) < c.price) {
            return "Dir fehlen " + c.price + "× " + Dogs.currencyName() + " für diesen Vertrag.";
        }
        return null;
    }

    private static void openSign(ServerPlayer player, Contract c) {
        Breed b = Breeds.byId(c.breed);
        String price = c.price > 0 ? "<white>" + c.price + "× " + Dogs.currencyName() + "</white> <gray>(geht an " + Ui.esc(c.sellerName) + ")" : "<#7CFF7A>kostenlos";
        new ConfirmMenu(player, "<#E8C170><b>📜 Vertrag unterschreiben?",
                ConfirmMenu.info("<#E8C170><b>📜 " + Ui.esc(c.dogName), List.of(
                        "<gray>Rasse: <white>" + (b == null ? "?" : b.name()) + "</white>, Lv " + c.level,
                        "<gray>Bisheriger Besitzer: <white>" + Ui.esc(c.sellerName),
                        "<gray>Preis: " + price,
                        "",
                        "<gray>Mit deiner Unterschrift gehört der Hund dir",
                        "<gray>und kommt zu dir. Training und Fähigkeiten",
                        "<gray>bleiben erhalten, die Bindung beginnt neu.")),
                "<#7CFF7A>✍ Unterschreiben", "<gray>Abbrechen", () -> sign(player, c.id), null).open();
    }

    private static void sign(ServerPlayer buyer, UUID contractId) {
        Contract c = get(contractId);
        if (c == null || buyer.hasDisconnected()) return;
        String problem = validate(c, buyer, true);
        if (problem != null) {
            Ui.send(buyer, "<#FF6B6B>" + problem);
            return;
        }
        if (findItem(buyer, contractId) == null) {
            Ui.send(buyer, "Du musst den Vertrag dabeihaben.");
            return;
        }
        PfotenData.Entry entry = PfotenData.get().entry(c.dog);
        Dogs.withLoaded(buyer.server, entry, dog -> {
            Contract now = get(contractId);
            String again = now == null ? "Dieser Vertrag ist unbekannt." : validate(now, buyer, true);
            ItemStack item = findItem(buyer, contractId);
            if (again != null || item == null) {
                Ui.send(buyer, "<#FF6B6B>" + (again != null ? again : "Du musst den Vertrag dabeihaben."));
                return;
            }
            complete(buyer, now, dog, item);
        }, () -> Ui.send(buyer, "Der Hund konnte nicht gefunden werden – versuche es später noch einmal."));
    }

    private static void complete(ServerPlayer buyer, Contract c, DogEntity dog, ItemStack contractItem) {
        if (!c.seller.equals(dog.getOwnerUUID())) {
            c.status = Status.UNGUELTIG;
            put(c);
            Ui.send(buyer, "<#FF6B6B>Der Hund gehört inzwischen jemand anderem – der Vertrag ist ungültig.");
            return;
        }
        if (c.price > 0) {
            if (!Dogs.takeCurrency(buyer, c.price)) {
                Ui.send(buyer, "<#FF6B6B>Dir fehlen " + c.price + "× " + Dogs.currencyName() + ".");
                return;
            }
            pay(buyer.server, c.seller, c.price);
        }
        contractItem.setCount(0);
        c.status = Status.ERFUELLT;
        put(c);

        Training.stopFor(dog);
        if (dog.isVehicle()) dog.ejectPassengers();
        DogBrain.setMode(dog, DogData.Mode.FOLGEN);
        dog.setOwnerUUID(buyer.getUUID());
        DogData d = dog.data();
        d.bond(10);
        dog.updateName();
        PfotenData.get().update(dog);
        Dogs.teleportToOwner(dog, buyer);
        Fx.particle(dog, ParticleTypes.HEART, dog.getBbHeight(), 6, 0.4, 0);
        Fx.ping(buyer, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.3f);
        Ui.send(buyer, "✍ Vertrag unterschrieben! <white>" + Ui.esc(d.name()) + "</white> gehört jetzt dir.");
        ServerPlayer seller = buyer.server.getPlayerList().getPlayer(c.seller);
        if (seller != null) {
            Ui.send(seller, "📜 <white>" + Ui.esc(buyer.getGameProfile().getName()) + "</white> hat den Vertrag für <white>" + Ui.esc(d.name())
                    + "</white> unterschrieben." + (c.price > 0 ? " Du hast <white>" + c.price + "× " + Dogs.currencyName() + "</white> erhalten." : ""));
        }
        LOG.info("Vertrag {}: {} von {} an {}{}", c.id, d.name(), c.sellerName, buyer.getGameProfile().getName(),
                c.price > 0 ? " für " + c.price + " " + Dogs.currencyName() : "");
    }

    private static ItemStack findItem(ServerPlayer player, UUID contractId) {
        for (ItemStack it : player.getInventory().items) {
            if (isContract(it) && contractId.toString().equals(it.getTag().getString(TAG))) return it;
        }
        for (ItemStack it : player.getInventory().offhand) {
            if (isContract(it) && contractId.toString().equals(it.getTag().getString(TAG))) return it;
        }
        return null;
    }

    private static void openRevoke(ServerPlayer seller, Contract c) {
        new ConfirmMenu(seller, "<#FF8A8A><b>Vertrag widerrufen?",
                ConfirmMenu.info("<#FF8A8A>Vertrag für " + Ui.esc(c.dogName), List.of(
                        "<gray>Der Vertrag wird ungültig.",
                        "<gray>Niemand kann ihn danach noch unterschreiben.")),
                "<#FF8A8A>Widerrufen", "<gray>Behalten", () -> {
            Contract now = get(c.id);
            if (now != null && now.status == Status.AKTIV) {
                now.status = Status.WIDERRUFEN;
                put(now);
            }
            ItemStack it = findItem(seller, c.id);
            if (it != null) it.setCount(0);
            Ui.send(seller, "Der Vertrag für " + Ui.esc(c.dogName) + " wurde widerrufen.");
        }, null).open();
    }

    /** Macht alle aktiven Verträge eines Hundes ungültig (z. B. wenn er stirbt oder abgegeben wird). */
    public static void voidFor(UUID dog) {
        for (Contract c : all()) {
            if (c.dog.equals(dog) && c.status == Status.AKTIV) {
                c.status = Status.UNGUELTIG;
                put(c);
            }
        }
    }

    public static Contract activeFor(UUID dog) {
        for (Contract c : all()) if (c.dog.equals(dog) && c.status == Status.AKTIV) return c;
        return null;
    }

    // ------------------------------------------------------------------ Auszahlung

    private static void pay(MinecraftServer server, UUID seller, int amount) {
        ServerPlayer p = server.getPlayerList().getPlayer(seller);
        if (p != null) {
            giveCurrency(p, amount);
        } else {
            CompoundTag pay = PfotenData.get().section("auszahlungen");
            pay.putInt(seller.toString(), pay.getInt(seller.toString()) + amount);
            PfotenData.get().setDirty();
        }
    }

    private static void giveCurrency(ServerPlayer p, int amount) {
        Item cur = Dogs.currency();
        int left = amount;
        int max = new ItemStack(cur).getMaxStackSize();
        while (left > 0) {
            int n = Math.min(left, max);
            Dogs.give(p, new ItemStack(cur, n));
            left -= n;
        }
    }

    /** Beim Joinen: offene Erlöse aus Verträgen auszahlen. */
    public static void payoutOnJoin(ServerPlayer p) {
        CompoundTag pay = PfotenData.get().section("auszahlungen");
        String key = p.getUUID().toString();
        int amount = pay.getInt(key);
        if (!pay.contains(key)) return;
        pay.remove(key);
        PfotenData.get().setDirty();
        if (amount <= 0) return;
        giveCurrency(p, amount);
        Ui.send(p, "📜 Während du weg warst, wurden Hundeverträge erfüllt: <white>+" + amount + "× " + Dogs.currencyName() + "</white>.");
    }
}
