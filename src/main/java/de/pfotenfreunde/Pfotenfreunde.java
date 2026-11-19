package de.pfotenfreunde;

import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.cmd.HundCommand;
import de.pfotenfreunde.contract.ContractManager;
import de.pfotenfreunde.dog.Care;
import de.pfotenfreunde.dog.DogBehavior;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogIndex;
import de.pfotenfreunde.dog.DogListener;
import de.pfotenfreunde.dog.DogManager;
import de.pfotenfreunde.gui.Menu;
import de.pfotenfreunde.gui.Ui;
import de.pfotenfreunde.item.CustomItems;
import de.pfotenfreunde.tex.PackBuilder;
import de.pfotenfreunde.tex.PackServer;
import de.pfotenfreunde.train.TrainingManager;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

/** Pfotenfreunde – Hunderassen, Pflege und Training für Paper 26.3. */
public final class Pfotenfreunde extends JavaPlugin {

    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("pfotenfreunde-pack".getBytes());

    private DogIndex index;
    private DogManager dogs;
    private DogBehavior behavior;
    private TrainingManager training;
    private Care care;
    private ContractManager contracts;
    private de.pfotenfreunde.dog.SoulManager souls;
    private de.pfotenfreunde.dog.RideManager rides;
    private PackBuilder.Pack pack;
    private PackServer packServer;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        DogData.init(this);
        CustomItems.init(this);

        index = new DogIndex(new File(getDataFolder(), "hunde.yml"), getLogger());
        dogs = new DogManager(this);
        behavior = new DogBehavior(this);
        training = new TrainingManager(this);
        care = new Care(this);
        contracts = new ContractManager(this);
        souls = new de.pfotenfreunde.dog.SoulManager(this);
        rides = new de.pfotenfreunde.dog.RideManager(this);

        buildPack();

        getServer().getPluginManager().registerEvents(new DogListener(this), this);
        getServer().getPluginManager().registerEvents(new Menu.Listen(), this);
        getServer().getPluginManager().registerEvents(souls, this);
        getServer().getPluginManager().registerEvents(rides, this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register("hund", "Pfotenfreunde – deine Hunde", List.of("hunde", "dog", "pfotenfreunde"), new HundCommand(this)));

        behavior.start();
        rides.start();
        // Spieler, die bei einem Reload schon online sind
        for (Player p : Bukkit.getOnlinePlayers()) sendPack(p);
        getLogger().info("Pfotenfreunde aktiv: " + Breeds.all().size() + " Rassen, " + index.all().size() + " Hunde im Verzeichnis.");
    }

    @Override
    public void onDisable() {
        if (training != null) training.stopAll();
        if (behavior != null) behavior.shutdown();
        if (index != null) index.save();
        if (contracts != null) contracts.save();
        if (packServer != null) packServer.stop();
    }

    // ------------------------------------------------------------------ Ressourcenpaket

    private void buildPack() {
        System.setProperty("java.awt.headless", "true");
        try {
            File extrasDir = new File(getDataFolder(), "zusatzpakete");
            if (!extrasDir.exists() && extrasDir.mkdirs()) {
                Files.writeString(new File(extrasDir, "LIESMICH.txt").toPath(),
                        """
                        Lege hier weitere Ressourcenpakete (.zip) ab, z. B. Rucksack-Ressourcenpaket.zip.
                        Sie werden beim Serverstart in das Pfotenfreunde-Paket eingebaut, sodass Spieler nur EIN Paket laden.
                        Beim anderen Plugin dann die eigene Paket-URL leer lassen, damit es nicht doppelt geladen wird.
                        """);
            }
            java.util.List<File> extras = new java.util.ArrayList<>();
            File[] zips = extrasDir.listFiles((dir, name) -> name.toLowerCase(java.util.Locale.ROOT).endsWith(".zip"));
            if (zips != null) {
                java.util.Arrays.sort(zips);
                extras.addAll(java.util.List.of(zips));
            }
            pack = PackBuilder.build(getPluginMeta().getVersion(), extras, getLogger());
            File out = new File(getDataFolder(), "Pfotenfreunde-Ressourcenpaket.zip");
            Files.write(out.toPath(), pack.data());
            getLogger().info("Ressourcenpaket erzeugt (" + pack.data().length / 1024 + " KB, SHA-1 " + pack.sha1Hex() + ").");
        } catch (IOException e) {
            getLogger().severe("Ressourcenpaket konnte nicht erzeugt werden: " + e.getMessage());
            return;
        }
        if (!getConfig().getString("ressourcenpaket.externe-url", "").isBlank()) return;
        if (!getConfig().getBoolean("ressourcenpaket.eingebauter-server", true)) return;
        int port = getConfig().getInt("ressourcenpaket.port", 8164);
        try {
            packServer = new PackServer(getConfig().getString("ressourcenpaket.bind-adresse", ""), port, pack, getLogger());
            getLogger().info("Ressourcenpaket wird auf Port " + port + " ausgeliefert" + PackServer.PATH + ". Port in der Firewall/beim Hoster freigeben!");
        } catch (IOException | RuntimeException e) {
            getLogger().severe("Webserver für das Ressourcenpaket konnte nicht starten (Port " + port + "): " + e.getMessage()
                    + " – trage in der config.yml einen freien Port oder eine externe-url ein.");
        } catch (NoClassDefFoundError e) {
            getLogger().severe("Diese Java-Laufzeit hat keinen eingebauten HTTP-Server. Bitte ressourcenpaket.externe-url nutzen.");
        }
    }

    public String packUrl(Player player) {
        String external = getConfig().getString("ressourcenpaket.externe-url", "");
        if (!external.isBlank()) return external;
        if (packServer == null) return null;
        String host = getConfig().getString("ressourcenpaket.oeffentliche-adresse", "");
        if (host.isBlank()) {
            try {
                InetSocketAddress virtual = player.getConnection().getVirtualHost();
                if (virtual != null) host = virtual.getHostString();
            } catch (RuntimeException ignored) {
                // ältere Verbindungstypen
            }
        }
        if (host == null || host.isBlank()) host = Bukkit.getIp();
        if (host == null || host.isBlank()) return null;
        if (host.contains(":") && !host.startsWith("[")) host = "[" + host + "]"; // IPv6
        return "http://" + host + ":" + getConfig().getInt("ressourcenpaket.port", 8164) + PackServer.PATH + "?v=" + pack.sha1Hex().substring(0, 10);
    }

    public void sendPack(Player player) {
        if (pack == null || !getConfig().getBoolean("ressourcenpaket.senden", true)) return;
        String url = packUrl(player);
        if (url == null) {
            getLogger().warning("Keine Adresse für das Ressourcenpaket bekannt – bitte ressourcenpaket.oeffentliche-adresse in der config.yml setzen.");
            return;
        }
        try {
            ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(PACK_ID, URI.create(url), pack.sha1Hex());
            player.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                    .packs(info)
                    .required(getConfig().getBoolean("ressourcenpaket.pflicht", false))
                    .replace(false)
                    .prompt(Ui.mm(getConfig().getString("ressourcenpaket.nachricht",
                            "<gold>Pfotenfreunde</gold> <gray>braucht ein kleines Paket für die Hunderassen.")))
                    .build());
        } catch (IllegalArgumentException e) {
            getLogger().warning("Ungültige Ressourcenpaket-URL: " + url);
        }
    }

    // ------------------------------------------------------------------ Zugriff

    public DogIndex index() {
        return index;
    }

    public DogManager dogs() {
        return dogs;
    }

    public DogBehavior behavior() {
        return behavior;
    }

    public TrainingManager training() {
        return training;
    }

    public Care care() {
        return care;
    }

    public ContractManager contracts() {
        return contracts;
    }

    public de.pfotenfreunde.dog.RideManager rides() {
        return rides;
    }

    public de.pfotenfreunde.dog.SoulManager souls() {
        return souls;
    }
}
