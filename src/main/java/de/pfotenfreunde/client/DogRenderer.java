package de.pfotenfreunde.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.dog.DogEntity;
import net.minecraft.client.model.WolfModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.WolfRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/** Zeichnet Hunde mit dem Wolfsmodell, aber mit Rassen-Textur, Rassen-Größe und einem Item im Maul. */
public final class DogRenderer extends WolfRenderer {

    private static final Map<String, ResourceLocation[]> TEXTURES = new HashMap<>();
    private final ModelPart head;

    public DogRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        ModelPart root = ctx.bakeLayer(ModelLayers.WOLF);
        this.model = new WolfModel<>(root);
        this.head = root.getChild("head");
        addLayer(new MouthItemLayer(this, ctx.getItemInHandRenderer(), head));
    }

    private static ResourceLocation[] textures(String breed) {
        return TEXTURES.computeIfAbsent(breed, id -> new ResourceLocation[]{
                new ResourceLocation(Pfotenfreunde.MODID, "textures/entity/dog/" + id + "_tame.png"),
                new ResourceLocation(Pfotenfreunde.MODID, "textures/entity/dog/" + id + "_wild.png"),
                new ResourceLocation(Pfotenfreunde.MODID, "textures/entity/dog/" + id + "_angry.png")});
    }

    @Override
    public ResourceLocation getTextureLocation(Wolf wolf) {
        if (!(wolf instanceof DogEntity dog)) return super.getTextureLocation(wolf);
        ResourceLocation[] t = textures(dog.breed().id());
        if (dog.isTame()) return t[0];
        return dog.isAngry() ? t[2] : t[1];
    }

    @Override
    protected void scale(Wolf wolf, PoseStack pose, float partialTick) {
        if (wolf instanceof DogEntity dog) {
            float s = dog.visualScale();
            pose.scale(s, s, s);
        }
    }

    @Override
    public void render(Wolf wolf, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        this.shadowRadius = 0.5f * (wolf instanceof DogEntity dog ? dog.visualScale() : 1f);
        super.render(wolf, yaw, partialTick, pose, buffers, light);
    }

    /** Ball oder Beute im Maul (beim Apportieren). */
    private static final class MouthItemLayer extends RenderLayer<Wolf, WolfModel<Wolf>> {
        private final ItemInHandRenderer items;
        private final ModelPart head;

        MouthItemLayer(RenderLayerParent<Wolf, WolfModel<Wolf>> parent, ItemInHandRenderer items, ModelPart head) {
            super(parent);
            this.items = items;
            this.head = head;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, Wolf wolf, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            ItemStack stack = wolf.getMainHandItem();
            if (stack.isEmpty()) return;
            pose.pushPose();
            if (wolf.isBaby()) {
                pose.scale(0.75f, 0.75f, 0.75f);
                pose.translate(0, 0.5f, 0.209375f);
            }
            head.translateAndRotate(pose);
            pose.translate(1 / 16f, 2.6 / 16f, -4.2 / 16f);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(0.6f, 0.6f, 0.6f);
            items.renderItem(wolf, stack, ItemDisplayContext.GROUND, false, pose, buffers, light);
            pose.popPose();
        }
    }
}
