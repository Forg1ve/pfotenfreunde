package de.pfotenfreunde;

import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.data.client.ClientTextureAsset;
import io.papermc.paper.registry.event.RegistryEvents;
import net.kyori.adventure.key.Key;
import org.bukkit.entity.Wolf;

/**
 * Registriert für jede Rasse eine eigene Wolfsvariante (pfotenfreunde:&lt;rasse&gt;).
 * Die Varianten haben keine Spawn-Bedingungen, wilde Wölfe bleiben also unverändert.
 * Die Texturen liefert das automatisch erzeugte Ressourcenpaket.
 */
@SuppressWarnings("UnstableApiUsage")
public final class PfotenBootstrap implements PluginBootstrap {

    public static final String NS = "pfotenfreunde";

    @Override
    public void bootstrap(BootstrapContext context) {
        context.getLifecycleManager().registerEventHandler(RegistryEvents.WOLF_VARIANT.compose().newHandler(event -> {
            for (Breed breed : Breeds.all()) {
                event.registry().register(variantKey(breed), b -> b
                        .wildClientTextureAsset(asset(breed, "wild"))
                        .tameClientTextureAsset(asset(breed, "tame"))
                        .angryClientTextureAsset(asset(breed, "angry"))
                        .babyWildClientTextureAsset(asset(breed, "wild_baby"))
                        .babyTameClientTextureAsset(asset(breed, "tame_baby"))
                        .babyAngryClientTextureAsset(asset(breed, "angry_baby")));
            }
            context.getLogger().info("{} Hunderassen als Wolfsvarianten registriert.", Breeds.all().size());
        }));
    }

    public static TypedKey<Wolf.Variant> variantKey(Breed breed) {
        return TypedKey.create(RegistryKey.WOLF_VARIANT, Key.key(NS, breed.id()));
    }

    /** Textur liegt im Paket unter assets/pfotenfreunde/textures/entity/dog/&lt;rasse&gt;_&lt;typ&gt;.png */
    public static String texturePath(Breed breed, String type) {
        return "entity/dog/" + breed.id() + "_" + type;
    }

    private static ClientTextureAsset asset(Breed breed, String type) {
        return ClientTextureAsset.clientTextureAsset(Key.key(NS, texturePath(breed, type)));
    }
}
