package de.pfotenfreunde.gui;

import de.pfotenfreunde.Config;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.data.PfotenData;
import de.pfotenfreunde.dog.DogEntity;
import de.pfotenfreunde.dog.Dogs;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Das Tierheim: hier adoptiert man Hunde aller Rassen. */
public final class AdoptMenu extends Menu {

    private static final int PER_PAGE = 28;
    private int page;

    public AdoptMenu(ServerPlayer player) {
        super(player, 6, "<#C08A5B>🏠 Tierheim <dark_gray>– wähle deinen Hund");
    }

    @Override
    protected void build() {
        frame(Items.BROWN_STAINED_GLASS_PANE, null);
        List<Breed> breeds = Breeds.all();
        int pages = Math.max(1, (breeds.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        int i = page * PER_PAGE;
        if (page > 0) set(48, Ui.item(Items.ARROW, "<white>◀ Vorherige Seite", "<gray>Seite " + page + "/" + pages), c -> {
            page--;
            refresh();
        });
        if (page < pages - 1) set(50, Ui.item(Items.ARROW, "<white>Nächste Seite ▶",
                "<gray>Seite " + (page + 2) + "/" + pages,
                "<gray>Noch <white>" + (breeds.size() - (page + 1) * PER_PAGE) + "</white> weitere Rassen"), c -> {
            page++;
            refresh();
        });
        for (int row = 1; row <= 4; row++) {
            for (int col = 1; col <= 7; col++) {
                if (i >= breeds.size() || i >= (page + 1) * PER_PAGE) break;
                Breed b = breeds.get(i++);
                set(row * 9 + col, icon(b), c -> adopt(b));
            }
        }
        int owned = PfotenData.get().count(player.getUUID());
        int max = Config.MAX_HUNDE.get();
        set(49, Ui.item(Items.BOOK, "<#FFD36B>So funktioniert's",
                "<gray>Klicke auf eine Rasse, um sie zu adoptieren.",
                "<gray>Jede Rasse hat eigene <white>Talente</white>, Größe",
                "<gray>und Geschwindigkeit.",
                "",
                "<gray>Rassen: <white>" + breeds.size() + (pages > 1 ? "</white> <dark_gray>· Seite " + (page + 1) + "/" + pages : ""),
                "<gray>Deine Hunde: <white>" + owned + (max > 0 ? "/" + max : ""),
                "<gray>Bezahlt wird mit: <white>" + Dogs.currencyName()));
        set(45, Ui.item(Items.LEAD, "<#9CFF8A>Meine Hunde", "<gray>Zur Übersicht deiner Hunde"), c -> new MyDogsMenu(player).open());
        set(53, Ui.item(Items.BARRIER, "<#FF6B6B>Schließen"), c -> close());
    }

    private ItemStack icon(Breed b) {
        List<String> lore = new ArrayList<>();
        lore.add("<" + b.tier().color + ">" + b.tier().displayName);
        lore.add("<gray><i>" + b.lore() + "</i>");
        lore.add("");
        lore.add("<gray>Größe: <white>" + Dogs.sizeText(b));
        lore.add("<gray>Tempo: " + Ui.stars((int) Math.round(Math.max(1, Math.min(5, (b.speed() - 0.85) / 0.1 + 1))), 5));
        lore.add("<gray>Leben: <#FF6B6B>" + (int) b.health() + " ❤</#FF6B6B>  <gray>Biss: <white>" + (int) b.damage());
        lore.add("");
        lore.add("<gray>Talente:");
        boolean any = false;
        for (Skill s : Skill.values()) {
            int t = b.talent(s);
            if (t <= 1) continue;
            any = true;
            lore.add(" <" + s.color + ">" + s.displayName + "</" + s.color + "> " + Ui.stars(t, 3)
                    + (t == 3 ? " <gold>Naturtalent" : " <yellow>begabt"));
        }
        if (!any) lore.add(" <dark_gray>Allrounder");
        lore.add("");
        lore.add(priceLine(b));
        lore.add("<#9CFF8A>▶ Klicken zum Adoptieren");
        return Ui.name(PfotenItems.icon(b.id()), "<" + b.textColor() + "><b>" + b.name(), lore);
    }

    private boolean firstFree() {
        return Config.ERSTER_GRATIS.get() && PfotenData.get().count(player.getUUID()) == 0;
    }

    private String priceLine(Breed b) {
        if (firstFree()) return "<gray>Preis: <#7CFF7A>Gratis</#7CFF7A> <dark_gray>(dein erster Hund)";
        int cost = Dogs.adoptionCost(b);
        return cost == 0 ? "<gray>Preis: <#7CFF7A>Gratis" : "<gray>Preis: <white>" + cost + "× " + Dogs.currencyName();
    }

    private void adopt(Breed b) {
        int max = Config.MAX_HUNDE.get();
        if (!Dogs.canTakeAnotherDog(player)) {
            Ui.send(player, "Du hast schon <white>" + max + "</white> Hunde – mehr passen nicht in dein Zuhause.");
            Fx.ping(player, SoundEvents.VILLAGER_NO, 1f, 1f);
            return;
        }
        boolean free = firstFree() || player.getAbilities().instabuild;
        int cost = free ? 0 : Dogs.adoptionCost(b);
        if (cost > 0) {
            if (!Dogs.takeCurrency(player, cost)) {
                Ui.send(player, "Dafür brauchst du <white>" + cost + "× " + Dogs.currencyName() + "</white>. "
                        + "<dark_gray>(du hast " + Dogs.countCurrency(player) + ")");
                Fx.ping(player, SoundEvents.VILLAGER_NO, 1f, 1f);
                return;
            }
            Ui.send(player, "<white>" + cost + "× " + Dogs.currencyName() + "</white> bezahlt.");
        }
        close();
        Vec3 look = player.getLookAngle();
        Vec3 at = player.position().add(look.x * 1.5, 0, look.z * 1.5);
        DogEntity dog = Dogs.spawn(player, b, b.name(), Config.ALS_WELPE.get(), at);
        if (dog == null) return;
        Fx.particle(dog, ParticleTypes.HEART, 0.6, 8, 0.4, 0);
        Fx.particle(dog, ParticleTypes.TOTEM_OF_UNDYING, 0.5, 30, 0.3, 0.2);
        Fx.ping(player, SoundEvents.WOLF_AMBIENT, 1f, 1.5f);
        Fx.ping(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.5f, 1.4f);
        Ui.send(player, "Willkommen zu Hause, kleiner <" + b.textColor() + ">" + b.name() + "</" + b.textColor() + ">! "
                + "<white>Schleichen + Rechtsklick</white> öffnet sein Menü.");
        DogMenu.rename(player, dog);
    }
}
