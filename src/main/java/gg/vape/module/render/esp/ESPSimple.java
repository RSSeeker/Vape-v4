package gg.vape.module.render.esp;

import gg.vape.Vape;
import gg.vape.event.EventHandler;
import gg.vape.event.impl.EventRender3D;
import gg.vape.mapping.MappedClasses;
import gg.vape.module.Mod;
import gg.vape.module.SubModule;
import gg.vape.module.render.ESP;
import gg.vape.module.render.entity.RenderEntityContext;
import gg.vape.module.render.entity.RenderEntityContextCache;
import gg.vape.runtime.NativeBridge;
import gg.vape.utils.MutableColor;
import gg.vape.utils.render.OpenGlBackendHolder;
import gg.vape.utils.render.RenderUtil;
import gg.vape.wrapper.impl.AxisAlignedBB;
import gg.vape.wrapper.impl.Entity;
import gg.vape.wrapper.impl.EntityLivingBase;
import gg.vape.wrapper.impl.EntityPlayerSP;
import gg.vape.wrapper.impl.RenderManager;
import java.awt.Color;
import java.util.Random;
import org.lwjgl.opengl.GL11;

/**
 * 简单框体 ESP：按四类生物分别配色，只画包围盒（不画名字/血条/骨架），
 * 支持距离渐隐、填充、透明度抖动、假人过滤与框数上限。
 *
 * 算法移植自外部 ESP 源码包（其他挂/ESP），数值与绘制状态机保持一致，
 * 但类别判定、配色与开关全部走本模块的值系统。
 */
public class ESPSimple
extends SubModule<ESP> {
    public static final int TYPE_NONE = -1;
    public static final int TYPE_PLAYER = 0;
    public static final int TYPE_PASSIVE = 1;
    public static final int TYPE_NEUTRAL = 2;
    public static final int TYPE_HOSTILE = 3;

    // 映射字段在 ESP 构造期可能还没就绪，这里全部改成首次使用时解析并缓存，
    // 避免模块注册顺序影响类加载。
    private static Class<?> waterClass;
    private static boolean waterResolved;

    private final ESP parent = (ESP)this.getParent();
    private final Random random = new Random();

    public ESPSimple(Mod parent, String name) {
        super(parent, name);
    }

    /**
     * 1.21.9+ 把水生生物挪到了 animal/water 与 animal/fish 包下，
     * 老版本的 animal/WaterAnimal 在这些版本上解析不到，需要逐个兜底。
     */
    private static Class<?> resolveWaterCreature() {
        String[] candidates = {
                "net/minecraft/world/entity/animal/WaterAnimal",
                "net/minecraft/world/entity/animal/water/WaterAnimal",
                "net/minecraft/world/entity/animal/fish/AbstractFish"
        };
        for (String name : candidates) {
            try {
                Class<?> clazz = NativeBridge.gvc(name);
                if (clazz != null) {
                    return clazz;
                }
            }
            catch (Throwable throwable) {
                // 单个候选类解析失败继续试下一个
            }
        }
        return null;
    }

    @EventHandler
    public void onRender3D(EventRender3D event) {
        if (event.getWorld() == null || event.getThePlayer() == null) {
            return;
        }
        EntityPlayerSP viewer = event.getThePlayer();
        double cameraX = RenderManager.getInterpolatedRenderPosX();
        double cameraY = RenderManager.getInterpolatedRenderPosY();
        double cameraZ = RenderManager.getInterpolatedRenderPosZ();
        float ticks = event.getTicks();
        double maxDistance = ((Double)this.parent.simpleRange.getValue()).doubleValue();
        int limit = ((Double)this.parent.simpleMaxBoxes.getValue()).intValue();
        boolean fill = this.parent.simpleFill.getEffectiveValue().booleanValue();
        boolean jitter = this.parent.simpleJitter.getEffectiveValue().booleanValue();
        boolean showInvisibles = this.parent.showInvisibles.getEffectiveValue().booleanValue();
        boolean hideBots = this.parent.hideBots.getEffectiveValue().booleanValue();
        int drawn = 0;

        event.getEntityRenderer().B(1.0);
        RenderUtil.d();
        boolean blendWasOn = OpenGlBackendHolder.backend.isCapabilityEnabled(3042);
        if (!blendWasOn) {
            OpenGlBackendHolder.backend.enableCapability(3042);
        }
        GL11.glBlendFunc(770, 771);
        OpenGlBackendHolder.backend.setLineWidth(1.5f);
        OpenGlBackendHolder.backend.disableCapability(3553);
        OpenGlBackendHolder.backend.enableCapability(2848);
        OpenGlBackendHolder.backend.disableCapability(2929);
        OpenGlBackendHolder.backend.setDepthMask(false);
        try {
            for (Object handle : event.getWorld().z()) {
                if (drawn >= limit) {
                    break;
                }
                try {
                    int type = this.classify(handle, viewer, showInvisibles, hideBots);
                    if (type == TYPE_NONE) {
                        continue;
                    }
                    Entity entity = new Entity(handle);
                    double previousX = entity.M();
                    double previousY = entity.W();
                    double previousZ = entity.m$src$D$fwnne5();
                    double renderX = previousX + (entity.z() - previousX) * (double)ticks;
                    double renderY = previousY + (entity.N() - previousY) * (double)ticks;
                    double renderZ = previousZ + (entity.h() - previousZ) * (double)ticks;
                    double dx = renderX - cameraX;
                    double dy = renderY - cameraY;
                    double dz = renderZ - cameraZ;
                    double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (distance > maxDistance) {
                        continue;
                    }
                    double width = 0.6;
                    double height = 1.8;
                    double depth = 0.6;
                    double feetOffset = 0.0;
                    try {
                        AxisAlignedBB bounds = entity.R$src$Lgg_vape_wrapper_impl_AxisAlignedBB_$r19dfl();
                        width = bounds.getMaxX() - bounds.getMinX();
                        height = bounds.getMaxY() - bounds.getMinY();
                        depth = bounds.getMaxZ() - bounds.getMinZ();
                        feetOffset = bounds.getMinY() - entity.N();
                    }
                    catch (Throwable throwable) {
                        // 拿不到包围盒的实体用默认体积兜底，不影响其它实体
                    }
                    if (width <= 0.0 || width > 8.0) {
                        width = 0.6;
                    }
                    if (depth <= 0.0 || depth > 8.0) {
                        depth = 0.6;
                    }
                    if (height <= 0.0 || height > 16.0) {
                        height = Math.max(0.5, entity.Y());
                        feetOffset = 0.0;
                    }
                    double minX = renderX - width / 2.0;
                    double minY = renderY + feetOffset;
                    double minZ = renderZ - depth / 2.0;
                    int alpha = (int)Math.max(80.0, Math.min(255.0, 255.0 - distance * 2.6));
                    if (jitter) {
                        alpha = Math.max(60, Math.min(255, alpha + this.random.nextInt(9) - 4));
                    }
                    Color outline = this.color(type, handle, viewer, alpha);
                    Color fillColor = fill
                            ? new Color(outline.getRed(), outline.getGreen(), outline.getBlue(), Math.max(18, alpha / 8))
                            : null;
                    if (this.parent.simpleHitbox.getEffectiveValue().booleanValue()) {
                        this.parent.renderHitbox(entity, renderX, renderY, renderZ, cameraX, cameraY, cameraZ, outline, true,
                                this.parent.simpleNormalHitbox.getEffectiveValue().booleanValue());
                    } else {
                        RenderUtil.u(minX, minY, minZ, width, height, depth, 0.1, outline, fillColor, cameraX, cameraY, cameraZ);
                    }
                    ++drawn;
                }
                catch (Throwable throwable) {
                    // 单个实体异常不能拖垮整帧 ESP
                }
            }
        }
        finally {
            OpenGlBackendHolder.backend.setDepthMask(true);
            OpenGlBackendHolder.backend.enableCapability(2929);
            OpenGlBackendHolder.backend.enableCapability(3553);
            OpenGlBackendHolder.backend.disableCapability(2848);
            OpenGlBackendHolder.backend.setLineWidth(1.5f);
            if (!blendWasOn) {
                OpenGlBackendHolder.backend.disableCapability(3042);
            }
            RenderUtil.Y();
            event.getEntityRenderer().O(1.0);
        }
    }

    /**
     * 返回该实体应使用的类型；返回 TYPE_NONE 表示不渲染。
     * 玩家类实体在这里完成假人/隐身过滤，并排除观察者自己。
     */
    private int classify(Object handle, EntityPlayerSP viewer, boolean showInvisibles, boolean hideBots) {
        if (!isLiving(handle)) {
            return TYPE_NONE;
        }
        try {
            if (viewer != null && !viewer.isNull() && handle.equals(viewer.getObject())) {
                return TYPE_NONE;
            }
        }
        catch (Throwable throwable) {
            // 观察者对象暂时不可用时继续，靠 isInstance 判定
        }
        int type = this.classifyBase(handle);
        if (type == TYPE_PLAYER) {
            if (!this.parent.players.getEffectiveValue().booleanValue()) {
                return TYPE_NONE;
            }
            RenderEntityContext context = this.context(handle, viewer);
            if (context != null) {
                boolean synthetic = false;
                boolean bot = false;
                boolean hidden = false;
                try {
                    synthetic = context.isSyntheticEntity();
                    bot = context.isBot();
                    hidden = context.isInvisibleWithoutEquipment();
                }
                catch (Throwable throwable) {
                    // 判定失败按“不隐藏”处理，避免整帧消失
                }
                if (synthetic) {
                    return TYPE_NONE;
                }
                if (hideBots && bot) {
                    return TYPE_NONE;
                }
                if (!showInvisibles && hidden) {
                    return TYPE_NONE;
                }
            }
            return TYPE_PLAYER;
        }
        if (type == TYPE_HOSTILE) {
            return this.parent.hostile.getEffectiveValue().booleanValue() ? TYPE_HOSTILE : TYPE_NONE;
        }
        if (type == TYPE_PASSIVE) {
            return this.parent.passive.getEffectiveValue().booleanValue() ? TYPE_PASSIVE : TYPE_NONE;
        }
        return this.parent.neutral.getEffectiveValue().booleanValue() ? TYPE_NEUTRAL : TYPE_NONE;
    }

    private RenderEntityContext context(Object handle, EntityPlayerSP viewer) {
        try {
            return RenderEntityContextCache.getOrCreate(new EntityLivingBase(handle), viewer);
        }
        catch (Throwable throwable) {
            return null;
        }
    }

    private static Class<?> livingClass() {
        return MappedClasses.zm;
    }

    private static boolean isLiving(Object handle) {
        Class<?> living = livingClass();
        if (living == null) {
            return true;
        }
        try {
            return living.isInstance(handle);
        }
        catch (Throwable throwable) {
            return false;
        }
    }

    private static boolean isA(Object handle, Class<?> candidate) {
        if (candidate == null) {
            return false;
        }
        try {
            return candidate.isInstance(handle);
        }
        catch (Throwable throwable) {
            return false;
        }
    }

    /**
     * 只按语义精确的基类分类：旧版本的 Enemy/Monster 字段在一些版本上会被
     * 折叠到过宽的父类，拿它们判敌对会把牛羊也算进去，所以这里逐类实例判定。
     */
    private int classifyBase(Object handle) {
        if (isA(handle, MappedClasses.lG) || isA(handle, MappedClasses.Yl)) {
            return TYPE_PLAYER;
        }
        if (isA(handle, MappedClasses.Y3) || isA(handle, MappedClasses.Yw) || isA(handle, MappedClasses.Zo)) {
            return TYPE_HOSTILE;
        }
        if (isA(handle, MappedClasses.ZP) || isA(handle, MappedClasses.zS) || isA(handle, waterClass())) {
            return TYPE_PASSIVE;
        }
        return TYPE_NEUTRAL;
    }

    private static Class<?> waterClass() {
        if (!waterResolved) {
            waterClass = resolveWaterCreature();
            waterResolved = true;
        }
        return waterClass;
    }

    private Color color(int type, Object handle, EntityPlayerSP viewer, int alpha) {
        Color base = null;
        try {
            switch (type) {
                case TYPE_PLAYER: {
                    base = this.playerColor(handle, viewer);
                    break;
                }
                case TYPE_HOSTILE: {
                    base = this.parent.hostileColor.getMutableColor();
                    break;
                }
                case TYPE_PASSIVE: {
                    base = this.parent.passiveColor.getMutableColor();
                    break;
                }
                case TYPE_NEUTRAL: {
                    base = this.parent.neutralColor.getMutableColor();
                    break;
                }
                default: {
                    return null;
                }
            }
        }
        catch (Throwable throwable) {
            base = null;
        }
        if (base == null) {
            base = Color.WHITE;
        }
        return new Color(base.getRed(), base.getGreen(), base.getBlue(), alpha);
    }

    private Color playerColor(Object handle, EntityPlayerSP viewer) {
        try {
            RenderEntityContext context = this.context(handle, viewer);
            MutableColor color = Vape.INSTANCE.getClientSettings().resolveEntityColor(context);
            if (color != null) {
                return (Color)color;
            }
        }
        catch (Throwable throwable) {
            // 好友/敌人颜色不可用时退回模块自带颜色
        }
        return this.parent.playerColor.getMutableColor();
    }
}
