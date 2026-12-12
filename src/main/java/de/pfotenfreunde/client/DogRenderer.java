package de.pfotenfreunde.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.pfotenfreunde.ClientConfig;
import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.dog.DogEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.WolfModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Zeichnet Hunde mit dem in Blender gebauten Modell ihrer Rasse (assets/pfotenfreunde/dogmodels).
 * Fehlt ein Modell oder sind eigene Modelle in der Client-Config abgeschaltet, wird das Wolfsmodell genutzt.
 */
public final class DogRenderer extends MobRenderer<DogEntity, EntityModel<DogEntity>> {

    private static final ResourceLocation WOLF_COLLAR = new ResourceLocation("textures/entity/wolf/wolf_collar.png");
    private static final ResourceLocation MODEL_COLLAR = new ResourceLocation(Pfotenfreunde.MODID, "textures/entity/dogmodel/collar.png");
    private static final Map<String, ResourceLocation[]> WOLF_TEXTURES = new HashMap<>();
    private static final Map<String, ResourceLocation[]> MODEL_TEXTURES = new HashMap<>();

    private final WolfModel<DogEntity> wolfModel;
    private final ModelPart wolfHead;
    /** Je Rasse das geladene Modell (leer = kein Modell vorhanden). Wird bei jedem Ressourcen-Neuladen neu aufgebaut. */
    private final Map<String, Optional<DogModel>> models = new HashMap<>();

    public DogRenderer(EntityRendererProvider.Context ctx) {
        this(ctx, ctx.bakeLayer(ModelLayers.WOLF));
    }

    private DogRenderer(EntityRendererProvider.Context ctx, ModelPart wolfRoot) {
        super(ctx, new WolfModel<>(wolfRoot), 0.5f);
        this.wolfModel = (WolfModel<DogEntity>) this.model;
        this.wolfHead = wolfRoot.getChild("head");
        addLayer(new CollarLayer(this));
        addLayer(new MouthItemLayer(this, ctx.getItemInHandRenderer()));
    }

    private static boolean customModels() {
        try {
            return ClientConfig.EIGENE_MODELLE.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }

    /** Das Rassenmodell oder null (dann Wolfsmodell). */
    DogModel modelFor(DogEntity dog) {
        if (!customModels()) return null;
        return models.computeIfAbsent(dog.breed().id(), id -> DogModelData.load(id).map(DogModel::new)).orElse(null);
    }

    private static ResourceLocation[] textures(Map<String, ResourceLocation[]> cache, String folder, String breed) {
        return cache.computeIfAbsent(breed, id -> new ResourceLocation[]{
                new ResourceLocation(Pfotenfreunde.MODID, "textures/entity/" + folder + "/" + id + "_tame.png"),
                new ResourceLocation(Pfotenfreunde.MODID, "textures/entity/" + folder + "/" + id + "_wild.png"),
                new ResourceLocation(Pfotenfreunde.MODID, "textures/entity/" + folder + "/" + id + "_angry.png")});
    }

    @Override
    public ResourceLocation getTextureLocation(DogEntity dog) {
        ResourceLocation[] t = modelFor(dog) != null
                ? textures(MODEL_TEXTURES, "dogmodel", dog.breed().id())
                : textures(WOLF_TEXTURES, "dog", dog.breed().id());
        if (dog.isTame()) return t[0];
        return dog.isAngry() ? t[2] : t[1];
    }

    @Override
    protected void scale(DogEntity dog, PoseStack pose, float partialTick) {
        float s = dog.visualScale();
        if (this.model instanceof DogModel m) s *= m.sizeFactor();
        pose.scale(s, s, s);
    }

    /** Das Wolfsmodell nimmt den Schwanzwinkel als "ageInTicks"; das Rassenmodell bekommt die echte Zeit. */
    @Override
    protected float getBob(DogEntity dog, float partialTick) {
        return this.model == wolfModel ? dog.getTailAngle() : super.getBob(dog, partialTick);
    }

    @Override
    public void render(DogEntity dog, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        DogModel custom = modelFor(dog);
        this.model = custom != null ? custom : wolfModel;
        this.shadowRadius = 0.5f * dog.visualScale();
        float shade = dog.isWet() ? dog.getWetShade(partialTick) : 1f;
        if (custom != null) custom.setShade(shade);
        else wolfModel.setColor(shade, shade, shade);
        super.render(dog, yaw, partialTick, pose, buffers, light);
        if (custom == null) wolfModel.setColor(1f, 1f, 1f);
    }

    /** Halsband in der Halsband-Farbe (nur gezähmte Hunde). */
    private static final class CollarLayer extends RenderLayer<DogEntity, EntityModel<DogEntity>> {
        CollarLayer(RenderLayerParent<DogEntity, EntityModel<DogEntity>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, DogEntity dog, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (!dog.isTame() || dog.isInvisible()) return;
            float[] c = dog.getCollarColor().getTextureDiffuseColors();
            if (getParentModel() instanceof DogModel m) {
                m.renderCollar(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(MODEL_COLLAR)), light,
                        LivingEntityRenderer.getOverlayCoords(dog, 0f), c[0], c[1], c[2]);
            } else {
                renderColoredCutoutModel(getParentModel(), WOLF_COLLAR, pose, buffers, light, dog, c[0], c[1], c[2]);
            }
        }
    }

    /** Ball oder Beute im Maul (beim Apportieren). */
    private final class MouthItemLayer extends RenderLayer<DogEntity, EntityModel<DogEntity>> {
        private final ItemInHandRenderer items;

        MouthItemLayer(RenderLayerParent<DogEntity, EntityModel<DogEntity>> parent, ItemInHandRenderer items) {
            super(parent);
            this.items = items;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, DogEntity dog, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            ItemStack stack = dog.getMainHandItem();
            if (stack.isEmpty()) return;
            pose.pushPose();
            if (getParentModel() instanceof DogModel m) {
                m.translateToMouth(pose);
            } else {
                if (dog.isBaby()) {
                    pose.scale(0.75f, 0.75f, 0.75f);
                    pose.translate(0, 0.5f, 0.209375f);
                }
                wolfHead.translateAndRotate(pose);
                pose.translate(1 / 16f, 2.6 / 16f, -4.2 / 16f);
            }
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(0.6f, 0.6f, 0.6f);
            items.renderItem(dog, stack, ItemDisplayContext.GROUND, false, pose, buffers, light);
            pose.popPose();
        }
    }
}
