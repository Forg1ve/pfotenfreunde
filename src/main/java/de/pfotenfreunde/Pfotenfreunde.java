package de.pfotenfreunde;

import de.pfotenfreunde.dog.DogEntity;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.net.Net;
import de.pfotenfreunde.soul.RitualRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Pfotenfreunde für Forge 1.20.1: 31 Hunderassen mit eigenen Texturen, Pflege, Training,
 * Reiten und Schwimmen. Muss auf dem Server UND bei jedem Spieler installiert sein.
 */
@Mod(Pfotenfreunde.MODID)
public final class Pfotenfreunde {

    public static final String MODID = "pfotenfreunde";

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, MODID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<EntityType<DogEntity>> DOG = ENTITIES.register("dog", () ->
            EntityType.Builder.<DogEntity>of(DogEntity::new, MobCategory.CREATURE)
                    .sized(0.6f, 0.85f)
                    .clientTrackingRange(10)
                    .build(new ResourceLocation(MODID, "dog").toString()));

    public static final RegistryObject<RecipeSerializer<RitualRecipe>> RITUAL_SERIALIZER = SERIALIZERS.register("ritual",
            () -> new SimpleCraftingRecipeSerializer<>(RitualRecipe::new));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.literal("Pfotenfreunde"))
            .icon(() -> new ItemStack(PfotenItems.BALL.get()))
            .displayItems((params, out) -> {
                out.accept(PfotenItems.LECKERLI.get());
                out.accept(PfotenItems.BALL.get());
                out.accept(PfotenItems.PFEIFE.get());
                out.accept(PfotenItems.BUERSTE.get());
            })
            .build());

    public Pfotenfreunde() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        PfotenItems.ITEMS.register(bus);
        SERIALIZERS.register(bus);
        TABS.register(bus);
        bus.addListener(this::attributes);
        bus.addListener(this::setup);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
    }

    private void attributes(EntityAttributeCreationEvent event) {
        event.put(DOG.get(), DogEntity.createAttributes().build());
    }

    private void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(Net::register);
    }
}
