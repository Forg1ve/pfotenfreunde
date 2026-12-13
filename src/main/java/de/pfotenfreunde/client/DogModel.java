package de.pfotenfreunde.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.pfotenfreunde.dog.DogEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Animiertes Hundemodell aus einem Blender-Export. Knochen: body (Hüfte) mit neck/head, Vorderbeinen,
 * collar und tail; Hinterbeine hängen direkt am Wurzelknochen. Bewegungen: Laufen, Kopf, Schwanzwedeln,
 * Sitzen (aus den Beinlängen berechnet), Schnüffeln, Schütteln und Welpen-Proportionen. Neuere Modelle bringen
 * je Rasse Korrekturwerte mit ({@link DogModelData.Tune}), damit dabei nichts durch Körper, Beine oder Boden ragt.
 */
public final class DogModel extends EntityModel<DogEntity> {

    private static final float DEFAULT_TAIL = 0.55f * Mth.PI;
    /** Nur für Galerie-Screenshots: "run" oder "sniff" erzwingt diese Bewegung, "" = normal. */
    public static volatile String forcedPose = "";

    private final DogModelData data;
    private final ModelPart root;
    private final Map<String, ModelPart> parts = new HashMap<>();
    /** Knochenkette von der Wurzel bis zum Kopf (body, neck, head) – für das Item im Maul. */
    private final List<ModelPart> headChain = new java.util.ArrayList<>();
    private final ModelPart body, neck, head, collar, tail, tailTip, rightFront, leftFront, rightHind, leftHind, leftEar, rightEar;
    private final DogModelData.Tune tune;
    private final float sitDrop, sitPitch, frontTilt, hindFold;
    /** Gleicht die Modellgröße an den Wolf an – die Rassengröße kommt danach wie bisher aus Breed.scale. */
    private final float sizeFactor;
    private float partialTick;
    private float shade = 1f;

    public DogModel(DogModelData data) {
        super(RenderType::entityCutoutNoCull);
        this.data = data;
        this.root = build(data).bakeRoot();
        collect(data);
        body = parts.get("body");
        neck = parts.get("neck");
        head = parts.get("head");
        leftEar = parts.get("left_ear");
        rightEar = parts.get("right_ear");
        tune = data.tune();
        collar = parts.get("collar");
        tail = parts.get("tail");
        tailTip = parts.get("tail_tip");
        rightFront = parts.get("right_front_leg");
        leftFront = parts.get("left_front_leg");
        rightHind = parts.get("right_hind_leg");
        leftHind = parts.get("left_hind_leg");
        // Sitzen: Hüfte sinkt fast bis zum Boden, die Brust kippt so weit hoch, dass die Vorderbeine senkrecht stehen bleiben
        sitDrop = Math.max(0, data.hindLeg() - 2.5f);
        DogModelData.Bone fl = data.bone("right_front_leg");
        DogModelData.Bone bodyBone = data.bone("body");
        float flY = fl == null ? 0 : fl.offset()[1];
        float flZ = fl == null ? -8 : fl.offset()[2];
        float dz = Math.max(3, -flZ);
        float sinT = Mth.clamp(sitDrop / dz, 0f, 0.78f); // höchstens ~51°, sonst steht der Hund fast senkrecht
        sitPitch = (float) Math.asin(sinT);
        // Schulterhöhe im Sitzen; reicht sie nicht für senkrechte Vorderbeine, stehen die Pfoten etwas nach vorn
        float bodyY = bodyBone == null ? 24 - data.hindLeg() : bodyBone.offset()[1];
        float yRot = flY * Mth.cos(sitPitch) + flZ * Mth.sin(sitPitch);
        float shoulder = 24 - (bodyY + sitDrop + yRot);
        frontTilt = (float) Math.acos(Mth.clamp(shoulder / Math.max(1, data.frontLeg()), 0f, 1f));
        // Hinterbeine liegen gefaltet am Boden – lange Beine würden sonst weit nach vorn ragen
        hindFold = Mth.clamp(5.5f / Math.max(1, data.hindLeg()), 0.45f, 1f);
        sizeFactor = sizeFactor(data);
        java.util.ArrayDeque<ModelPart> chain = new java.util.ArrayDeque<>();
        for (DogModelData.Bone b = data.bone("head"); b != null; b = b.parent() == null ? null : data.bone(b.parent())) {
            chain.addFirst(parts.get(b.name()));
        }
        headChain.addAll(chain);
    }

    /**
     * Bringt das Modell auf eine gemeinsame Mittelgröße aus Kopfhöhe und Körperlänge (ohne Schnauze);
     * die eigentliche Rassengröße kommt danach wie gehabt aus Breed.scale.
     */
    private static float sizeFactor(DogModelData d) {
        if (d.height() > 0 && d.length() > 0) {
            return Mth.clamp(17.4f / Mth.sqrt(d.height() * d.length()), 0.5f, 1.5f);
        }
        return legacySizeFactor(d);
    }

    /** Für Modelle ohne Maßangabe im Export: Knochen ohne Drehung aufsummieren. */
    private static float legacySizeFactor(DogModelData d) {
        Map<String, float[]> abs = new HashMap<>();
        float top = 24, zMin = Float.MAX_VALUE, zMax = -Float.MAX_VALUE;
        for (DogModelData.Bone b : d.bones()) {
            float[] p = b.parent() == null ? new float[3] : abs.getOrDefault(b.parent(), new float[3]);
            float[] a = {p[0] + b.offset()[0], p[1] + b.offset()[1], p[2] + b.offset()[2]};
            abs.put(b.name(), a);
            if (!b.name().equals("body") && !b.name().equals("head")) continue;
            for (DogModelData.Cube c : b.cubes()) {
                if (b.name().equals("head") && !c.kind().equals("HEAD")) continue;
                top = Math.min(top, a[1] + c.origin()[1]);
                zMin = Math.min(zMin, a[2] + c.origin()[2]);
                zMax = Math.max(zMax, a[2] + c.origin()[2] + c.size()[2]);
            }
        }
        float height = 24 - top, length = zMax - zMin;
        if (height <= 0 || length <= 0) return 1f;
        return Mth.clamp(16.4f / Mth.sqrt(height * length), 0.5f, 1.5f);
    }

    public float sizeFactor() {
        return sizeFactor;
    }

    public DogModelData data() {
        return data;
    }

    private static LayerDefinition build(DogModelData d) {
        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> defs = new HashMap<>();
        defs.put(null, mesh.getRoot());
        // Eltern stehen im Export immer vor ihren Kindern
        for (DogModelData.Bone b : d.bones()) {
            CubeListBuilder cubes = CubeListBuilder.create();
            for (DogModelData.Cube c : b.cubes()) {
                cubes.texOffs(c.uv()[0], c.uv()[1]).addBox(c.origin()[0], c.origin()[1], c.origin()[2],
                        c.size()[0], c.size()[1], c.size()[2], new CubeDeformation(c.inflate()));
            }
            PartDefinition parent = defs.getOrDefault(b.parent(), mesh.getRoot());
            float[] o = b.offset(), r = b.rotation();
            defs.put(b.name(), parent.addOrReplaceChild(b.name(), cubes, PartPose.offsetAndRotation(o[0], o[1], o[2], r[0], r[1], r[2])));
        }
        return LayerDefinition.create(mesh, d.texW(), d.texH());
    }

    private void collect(DogModelData d) {
        Map<String, ModelPart> byName = new HashMap<>();
        for (DogModelData.Bone b : d.bones()) {
            ModelPart parent = b.parent() == null ? root : byName.get(b.parent());
            if (parent == null) continue;
            ModelPart p = parent.getChild(b.name());
            byName.put(b.name(), p);
        }
        parts.putAll(byName);
    }

    public void setShade(float shade) {
        this.shade = shade;
    }

    @Override
    public void prepareMobModel(DogEntity dog, float limbSwing, float limbSwingAmount, float partialTick) {
        this.partialTick = partialTick;
    }

    @Override
    public void setupAnim(DogEntity dog, float limbSwing, float amount, float age, float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (rightHind != null) rightHind.yScale = 1f;
        if (leftHind != null) leftHind.yScale = 1f;
        boolean sitting = dog.isInSittingPose();
        boolean baby = dog.isBaby();
        String forced = forcedPose;
        if ("run".equals(forced) && !sitting) {
            limbSwing = 0.75f;
            amount = 1f;
        }
        float sniff = sitting ? 0f : sniffAmount(dog, amount, age, "sniff".equals(forced));

        // Laufen
        float swing = limbSwing * 0.6662f;
        float amp = Math.min(1.4f * amount, 1.2f);
        if (!sitting) {
            if (rightHind != null) rightHind.xRot = Mth.cos(swing) * amp;
            if (leftHind != null) leftHind.xRot = Mth.cos(swing + Mth.PI) * amp;
            if (rightFront != null) rightFront.xRot = Mth.cos(swing + Mth.PI) * amp;
            if (leftFront != null) leftFront.xRot = Mth.cos(swing) * amp;
        }

        // Kopf: Blickrichtung, neugieriges Kopfschief-Legen
        if (head != null) {
            float pitch = headPitch * Mth.DEG_TO_RAD;
            float yaw = netHeadYaw * Mth.DEG_TO_RAD * (1f - 0.6f * sniff);
            if (tune != null) {
                // nach unten nur so weit, wie Kinn und Ohren frei bleiben; der Hals beugt sich zur Hälfte mit
                pitch = Math.min(pitch, sitting ? tune.headDownSit() : tune.headDown()) * (1f - sniff);
                if (pitch > 0 && neck != null) {
                    neck.xRot += pitch * 0.5f;
                    head.xRot += pitch * 0.5f;
                } else {
                    head.xRot += pitch;
                }
                head.y -= tune.yawLift() * Math.abs(yaw);
                if (leftEar != null) leftEar.zRot += tune.earSwing()[0] * Math.abs(yaw);
                if (rightEar != null) rightEar.zRot += tune.earSwing()[1] * Math.abs(yaw);
            } else {
                head.xRot += pitch;
            }
            head.yRot += yaw;
            if (sniff > 0 && neck != null) {
                float[] s = tune != null ? tune.sniff() : new float[]{0.5f, 0.3f};
                neck.xRot += s[0] * sniff;
                head.xRot += s[1] * sniff + Mth.sin(age * 1.9f) * 0.05f * sniff;   // Nase zuckt
            }
            head.zRot += dog.getHeadRollAngle(partialTick) + dog.getBodyRollAngle(partialTick, 0f);
            float s = baby ? 1.45f : 1f;
            head.xScale = head.yScale = head.zScale = s;
        }
        if (body != null) body.zRot += dog.getBodyRollAngle(partialTick, -0.16f);

        // Schwanz: hängt bei wenig Leben/ungezähmt tiefer, wedelt beim Laufen und wenn er sich freut
        if (tail != null) {
            float lower = (dog.getTailAngle() - DEFAULT_TAIL) * 0.5f;
            tail.xRot += lower;
            float wag = dog.isAngry() ? 0 : Mth.cos(swing) * 1.4f * amount;
            float wagAmp = dog.isAngry() ? 0 : 1.4f * amount;
            if (dog.isTame() && !dog.isAngry() && (dog.isInterested() || sitting || amount < 0.05f)) {
                wag += Mth.sin(age * (dog.isInterested() ? 0.9f : 0.35f)) * (dog.isInterested() ? 0.45f : 0.18f);
                wagAmp += dog.isInterested() ? 0.45f : 0.18f;
            }
            tail.yRot += wag;
            // wedelnde Rute hebt sich (nach Ausschlag, nicht je Schwung – sonst wippt sie), statt durch die Keulen zu schlagen
            if (tune != null) tail.xRot += tune.wagLift() * Math.min(1f, wagAmp / 0.45f);
        }

        if (sitting) sit();
    }

    /**
     * Schnüffeln im Stehen: etwa alle 15 Sekunden senkt ein ruhig stehender Hund für 2,5 Sekunden die Nase zum
     * Boden (sanft ein- und ausgeblendet, je Hund versetzt). 0 = gar nicht, 1 = Nase unten.
     */
    private float sniffAmount(DogEntity dog, float amount, float age, boolean forced) {
        if (neck == null) return 0f;
        if (forced) return 1f;
        if (amount > 0.05f || dog.isAngry() || dog.isInterested() || !dog.onGround() || dog.isInWater() || dog.isVehicle()) return 0f;
        float t = (age + dog.getId() * 53f) % 300f;
        if (t >= 50f) return 0f;
        float k = t < 10f ? t / 10f : t > 40f ? (50f - t) / 10f : 1f;
        return k * k * (3f - 2f * k);
    }

    private void sit() {
        if (body != null) {
            body.y += sitDrop;
            body.xRot -= sitPitch;
        }
        float[] lift = tune != null ? tune.sitLift() : new float[]{0f, 0f};
        for (ModelPart leg : new ModelPart[]{rightHind, leftHind}) {
            if (leg == null) continue;
            leg.y += sitDrop - lift[1];
            leg.xRot = -1.45f;
            leg.z -= 1f;
            leg.yScale = hindFold;
        }
        for (ModelPart leg : new ModelPart[]{rightFront, leftFront}) {
            if (leg == null) continue;
            leg.xRot = sitPitch - frontTilt;
            leg.y -= lift[0];
        }
        if (head != null) head.xRot += sitPitch * 0.85f;
        if (tune != null && neck != null && head != null) {
            neck.xRot += tune.sitNeck();
            head.xRot -= tune.sitNeck();
        }
        if (tail != null) tail.xRot += tune != null ? tune.sitTail() : sitPitch * 0.4f - 0.25f;
    }

    // ------------------------------------------------------------------ Zeichnen

    /** Welpen: halb so groß, Füße bleiben auf dem Boden (Modell-Ursprung liegt 24 px über dem Boden). */
    private void babyTransform(PoseStack pose) {
        if (!young) return;
        pose.translate(0, 0.75f, 0);
        pose.scale(0.5f, 0.5f, 0.5f);
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer vc, int light, int overlay, float r, float g, float b, float a) {
        pose.pushPose();
        babyTransform(pose);
        if (collar != null) collar.visible = false;
        root.render(pose, vc, light, overlay, r * shade, g * shade, b * shade, a);
        if (collar != null) collar.visible = true;
        pose.popPose();
    }

    /** Nur das Halsband zeichnen (eigene, eingefärbte Textur). */
    public void renderCollar(PoseStack pose, VertexConsumer vc, int light, int overlay, float r, float g, float b) {
        if (collar == null) return;
        List<ModelPart> all = root.getAllParts().toList();
        for (ModelPart p : all) p.skipDraw = true;
        collar.getAllParts().forEach(p -> p.skipDraw = false);
        pose.pushPose();
        babyTransform(pose);
        root.render(pose, vc, light, overlay, r * shade, g * shade, b * shade, 1f);
        pose.popPose();
        for (ModelPart p : all) p.skipDraw = false;
    }

    /** Zum Maul des Hundes verschieben (für Ball/Beute). */
    public void translateToMouth(PoseStack pose) {
        babyTransform(pose);
        root.translateAndRotate(pose);
        for (ModelPart p : headChain) p.translateAndRotate(pose);
        float[] m = data.mouth();
        pose.translate(m[0] / 16f, m[1] / 16f, m[2] / 16f);
    }
}
