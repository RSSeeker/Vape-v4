import gg.vape.Vape;
import gg.vape.event.impl.EventPreRenderLiving;
import gg.vape.event.impl.EventPreRenderEntity;
import gg.vape.event.impl.EventRender2D;
import gg.vape.event.impl.EventRender3D;
import gg.vape.event.impl.EventRenderPlayerPost;
import gg.vape.module.render.ESP;
import gg.vape.module.render.esp.ESP2D;
import gg.vape.module.render.esp.ESP3D;
import gg.vape.module.render.esp.ESPOutline;
import gg.vape.module.render.esp.ESPSkeleton;
import gg.vape.render.OffscreenRenderContext;
import gg.vape.utils.MutableColor;
import gg.vape.utils.render.BufferedGuiRenderPrimitives;
import gg.vape.utils.render.GuiRenderPrimitives;
import gg.vape.utils.render.RenderUtil;
import gg.vape.utils.render.RenderUtils;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.Entity;
import gg.vape.wrapper.impl.EntityPlayer;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.RenderLivingBase;
import org.lwjgl.opengl.GL11;
import java.awt.Color;
import java.lang.reflect.Field;

/** Real ESP handlers, with entity, font and GL doubles rather than Minecraft. */
public final class EspOpacityTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message);
    }
    private static NumberValue opacity(ESP esp) throws Exception {
        Field field = ESP.class.getDeclaredField("opacity");
        field.setAccessible(true);
        return (NumberValue)field.get(esp);
    }
    private static boolean hasAlpha(int alpha) {
        for (Color c : BufferedGuiRenderPrimitives.colors) if (c.getAlpha() == alpha) return true;
        return false;
    }
    public static void main(String[] args) throws Exception {
        ESP esp = new ESP();
        ESP3D three = new ESP3D(esp, "3D");
        ESP2D two = new ESP2D(esp, "2D");
        Entity.PlayerHandle target = new Entity.PlayerHandle();
        Minecraft.world.entities.add(Minecraft.player.getObject());
        Minecraft.world.entities.add(target);
        Minecraft.world.entities.add(new Entity.Handle()); // not a player
        Vape.INSTANCE.settings.color = new MutableColor(new Color(10, 20, 30, 200));
        EventRender3D render = new EventRender3D();

        check(esp.resolveEntityColor(Minecraft.player, Minecraft.player.getObject()) == null, "the local player is excluded");
        check(esp.resolveEntityColor(Minecraft.player, target).getAlpha() == 200, "default preserves configured alpha");
        opacity(esp).setValue(50);
        MutableColor faded = esp.resolveEntityColor(Minecraft.player, target);
        check(faded.getAlpha() == 100 && new Color(faded.getRGB(), true).getAlpha() == 100, "resolved alpha also reaches packed buffered colors");
        check(Vape.INSTANCE.settings.color.getAlpha() == 200, "priority color is not mutated");
        three.onRender3D(render);
        check(RenderUtil.outlines.size() == 1 && RenderUtil.outlines.get(0).getAlpha() == 100, "3D box uses scaled target color");
        esp.showExpandedHitbox.setValue(true); esp.showNormalHitbox.setValue(true);
        RenderUtil.outlines.clear(); three.onRender3D(render);
        check(RenderUtil.outlines.size() == 2 && RenderUtil.outlines.get(1).getAlpha() == 35, "3D normal-hitbox contrast also scales");

        target.friend = true;
        esp.healthBar.setValue(true); esp.showName.setValue(true); esp.showNameBackground.setValue(true);
        BufferedGuiRenderPrimitives.colors.clear(); Vape.INSTANCE.fonts.font.colors.clear();
        two.onRender3D(render);
        check(hasAlpha(100), "2D box and priority name background use scaled target color");
        check(hasAlpha(51), "2D health background and name border scale");
        check(hasAlpha(127), "2D health bar scales");
        check(Vape.INSTANCE.fonts.font.colors.size() == 1
                && new Color(Vape.INSTANCE.fonts.font.colors.get(0), true).getAlpha() == 128, "2D priority name scales");
        EventPreRenderLiving event = new EventPreRenderLiving(new Entity(target));
        two.onPreRenderLiving(event); check(event.cancelled, "visible replacement name cancels vanilla name");
        target.friend = false;
        Vape.INSTANCE.fonts.font.colors.clear(); two.onRender3D(render);
        check(new Color(Vape.INSTANCE.fonts.font.colors.get(0), true).getAlpha() == 100, "ordinary name uses scaled entity alpha");

        ESPSkeleton skeleton = new ESPSkeleton(esp, "Skeleton");
        target.attackable = true; RenderUtils.usedColors.clear();
        skeleton.onRenderPlayerPost(new EventRenderPlayerPost(new EntityPlayer(target)));
        check(RenderUtils.usedColors.size() == 1 && RenderUtils.usedColors.get(0).equals(new Color(0, 0, 255, 128)),
                "legacy skeleton attackable-blue override still scales opacity");
        target.attackable = false; RenderUtils.usedColors.clear();
        skeleton.onRenderPlayerPost(new EventRenderPlayerPost(new EntityPlayer(target)));
        check(RenderUtils.usedColors.get(0).getAlpha() == 100, "legacy skeleton uses scaled player color");

        ESPOutline outline = new ESPOutline(esp, "Outline");
        Field rendering = ESPOutline.class.getDeclaredField("renderingOutline"); rendering.setAccessible(true); rendering.setBoolean(outline, true);
        RenderUtils.usedColors.clear(); outline.onPreRenderEntity(new EventPreRenderEntity(new Entity(target)));
        check(RenderUtils.usedColors.size() == 1 && RenderUtils.usedColors.get(0).getAlpha() == 100,
                "legacy outline's pre-render override keeps the resolved opacity");
        rendering.setBoolean(outline, false);
        GL11.glDisable(3042); GL11.glEnable(3008); RenderLivingBase.renders = 0;
        outline.onRender3D(render);
        check(RenderLivingBase.renders == 1 && RenderLivingBase.blended && !RenderLivingBase.alphaTest,
                "legacy outline prepares blending and bypasses alpha test for model drawing");
        check(Math.abs(RenderLivingBase.alpha - 100.0 / 255.0) < 0.001, "legacy outline sends scaled alpha to the model");
        check(!GL11.glIsEnabled(3042) && GL11.glIsEnabled(3008), "legacy outline restores blend and alpha capabilities in the test backend");

        opacity(esp).setValue(0);
        check(esp.resolveEntityColor(Minecraft.player, target) == null, "zero opacity produces no mutable-color sliver");
        RenderUtil.outlines.clear(); three.onRender3D(render);
        check(RenderUtil.outlines.isEmpty(), "zero opacity hides 3D boxes");
        BufferedGuiRenderPrimitives.colors.clear(); Vape.INSTANCE.fonts.font.colors.clear();
        two.onRender3D(render);
        check(BufferedGuiRenderPrimitives.colors.isEmpty() && Vape.INSTANCE.fonts.font.colors.isEmpty(), "zero opacity hides 2D overlays");
        event = new EventPreRenderLiving(new Entity(target)); two.onPreRenderLiving(event);
        check(!event.cancelled, "zero opacity leaves the vanilla name visible");
        GuiRenderPrimitives.buffered = false;
        two.onRender3D(render); two.onRender2D(new EventRender2D());
        check(Vape.INSTANCE.fonts.font.colors.isEmpty(), "legacy 2D path does not draw opaque zero-alpha names");
        RenderUtils.usedColors.clear(); skeleton.onRenderPlayerPost(new EventRenderPlayerPost(new EntityPlayer(target)));
        RenderLivingBase.renders = 0; outline.onRender3D(render);
        check(RenderUtils.usedColors.isEmpty() && RenderLivingBase.renders == 0, "zero opacity hides legacy skeleton and outline models");
        opacity(esp).setValue(100); OffscreenRenderContext.off = true;
        check(esp.resolveEntityColor(Minecraft.player, target) == null, "offscreen rendering still excludes ESP");
        System.out.println("ESP opacity: " + checks + " headless handler assertions passed");
    }
}
