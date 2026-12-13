package ua.borsh;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.player.PlayerEntity;

/** Накладывает позу из {@link Pose} на модель игрока (вызывается из PoseMixin). */
public class PoseApply {
    private static final Pose POSE = new Pose();

    /** Вернуть все части модели в исходное положение. */
    public static void reset(BipedEntityModel<?> m) {
        m.getRootPart().traverse().forEach(ModelPart::resetTransform);
    }

    /** @return true, если поза наложена (тогда модель потом надо сбросить) */
    public static boolean apply(BipedEntityModel<?> m, BipedEntityRenderState state) {
        if (!(state instanceof PlayerEntityRenderState ps)) return false;
        if (state.isInSneakingPose || state.hasVehicle || state.isSwimming || state.isGliding || ps.spectator) return false;
        var world = MinecraftClient.getInstance().world;
        if (world == null || !(world.getEntityById(ps.id) instanceof PlayerEntity player)) return false;
        Emotes.Anim a = Emotes.animOf(player);
        if (a == null) return false;
        float w = a.weight();
        if (w <= 0f) return false;

        Pose p = POSE;
        p.fill(a.type(), a.time());

        m.head.pitch += p.hp * w;
        m.head.yaw += p.hy * w;
        m.head.roll += p.hr * w;
        rot(m.body, p.bp, p.by, p.br, w);
        rot(m.rightArm, p.rap, p.ray, p.rar, w);
        rot(m.leftArm, p.lap, p.lay, p.lar, w);
        rot(m.rightLeg, p.rlp, p.rly, p.rlr, w);
        rot(m.leftLeg, p.llp, p.lly, p.llr, w);
        for (ModelPart up : new ModelPart[]{m.head, m.body, m.rightArm, m.leftArm}) move(up, p.ux, p.uy, w);
        move(m.rightLeg, p.lx, p.ly, w);
        move(m.leftLeg, p.lx, p.ly, w);

        m.hat.copyTransform(m.head);
        ModelPart root = m.getRootPart();
        copy(root, "left_sleeve", m.leftArm);
        copy(root, "right_sleeve", m.rightArm);
        copy(root, "left_pants", m.leftLeg);
        copy(root, "right_pants", m.rightLeg);
        copy(root, "jacket", m.body);
        return true;
    }

    private static void rot(ModelPart part, float pitch, float yaw, float roll, float w) {
        part.pitch += (pitch - part.pitch) * w;
        part.yaw += (yaw - part.yaw) * w;
        part.roll += (roll - part.roll) * w;
    }

    private static void move(ModelPart part, float dx, float dy, float w) {
        ModelTransform d = part.getDefaultTransform();
        part.pivotX += (d.pivotX() + dx - part.pivotX) * w;
        part.pivotY += (d.pivotY() + dy - part.pivotY) * w;
    }

    private static void copy(ModelPart root, String name, ModelPart from) {
        if (root.hasChild(name)) root.getChild(name).copyTransform(from);
    }
}
