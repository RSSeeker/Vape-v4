package gg.vape.mapping.mappings;

import gg.vape.mapping.MappedClasses;
import gg.vape.mapping.Mapping;
import gg.vape.mapping.MappingField;
import gg.vape.mapping.MappingMethod;
import gg.vape.mapping.mappings.MEntityRenderer;
import gg.vape.wrapper.impl.ForgeVersion;

public class MActiveRenderInfo
extends Mapping {
    public MappingField s;
    public MappingMethod g;
    public MappingMethod A;
    public MappingField a;
    public MappingField V;
    public MappingField f;
    public MappingField z;
    public MappingField j;
    private MappingMethod getCullFrustum;
    private MappingMethod getCapturedFrustum;
    private MappingMethod prepareFrustum;

    public static Object p(MActiveRenderInfo mActiveRenderInfo, Object object) {
        return mActiveRenderInfo.n(object);
    }

    private Object I(Object object) {
        return this.s.getObject(object);
    }

    private Object T(Object object) {
        return this.V.getObject(object);
    }

    private Object U(Object object) {
        return this.z.getObject(object);
    }

    public static void P(MActiveRenderInfo mActiveRenderInfo, Object object, Object object2) {
        mActiveRenderInfo.W(object, object2);
    }

    private float G(Object object) {
        return this.a.getFloat(object);
    }

    private float F(Object object) {
        return this.j.getFloat(object);
    }

    private void W(Object object, Object object2) {
        this.g.invokeVoid(object, object2);
    }

    /** Reposition the already-oriented 26.2 frustum after Freecam moves the camera. */
    public boolean repositionCullFrustum(Object camera, double x, double y, double z) {
        if (camera == null || this.getCullFrustum == null || this.getCapturedFrustum == null
                || this.prepareFrustum == null || this.getCullFrustum.hasResolutionFailed()
                || this.getCapturedFrustum.hasResolutionFailed() || this.prepareFrustum.hasResolutionFailed()) {
            return false;
        }
        // A captured debug frustum intentionally stays at its original position.
        if (this.getCapturedFrustum.invokeObject(camera) != null) return true;
        Object frustum = this.getCullFrustum.invokeObject(camera);
        if (frustum == null) return false;
        this.prepareFrustum.invokeVoid(frustum, x, y, z);
        return true;
    }

    public static float A(MActiveRenderInfo mActiveRenderInfo, Object object) {
        return mActiveRenderInfo.F(object);
    }


    public static Object Z(MActiveRenderInfo mActiveRenderInfo, Object object) {
        return mActiveRenderInfo.U(object);
    }

    public static Object i(MActiveRenderInfo mActiveRenderInfo, Object object) {
        return mActiveRenderInfo.I(object);
    }

    public MActiveRenderInfo() {
        this(MEntityRenderer.n());
    }

    private MActiveRenderInfo(int n) {
        super(MappedClasses.lt);
        int n2 = n;
        if (ForgeVersion.MC_26_2.d() && MappedClasses.qh != null) {
            this.getCullFrustum = this.Y("getCullFrustum", true, MappedClasses.qh);
            this.getCapturedFrustum = this.Y("getCapturedFrustum", true, MappedClasses.qh);
            this.prepareFrustum = this.registerInstanceMethodForOwner(MappedClasses.qh, "prepare", true,
                    Void.TYPE, Double.TYPE, Double.TYPE, Double.TYPE);
        }
        if (ForgeVersion.MC_1_21_6.d()) {
            Class clazz = MappedClasses.qI;
            boolean bl = true;
            String string = "rotation";
            MActiveRenderInfo mActiveRenderInfo = this;
            this.V = mActiveRenderInfo.J(string, bl, clazz);
        }
        if (ForgeVersion.MC_1_16_5.d()) {
            Class<Float> clazz = Float.TYPE;
            boolean bl = true;
            String string = "pitch";
            MActiveRenderInfo mActiveRenderInfo = this;
            this.a = mActiveRenderInfo.J(string, bl, clazz);
            Class<Float> clazz2 = Float.TYPE;
            boolean bl2 = true;
            String string2 = "yaw";
            MActiveRenderInfo mActiveRenderInfo2 = this;
            this.j = this.J(string2, bl2, clazz2);
            Class clazz3 = MappedClasses.qP;
            boolean bl3 = true;
            String string3 = "pos";
            MActiveRenderInfo mActiveRenderInfo3 = this;
            this.f = this.J(string3, bl3, clazz3);
            Class[] classArray = new Class[]{MappedClasses.qP};
            Class<Void> clazz4 = Void.TYPE;
            boolean bl4 = true;
            String string4 = "setPosition";
            MActiveRenderInfo mActiveRenderInfo4 = this;
            this.g = this.Y(string4, bl4, clazz4, classArray);
            Class clazz5 = MappedClasses.zc;
            boolean bl5 = true;
            String string5 = "renderViewEntity";
            MActiveRenderInfo mActiveRenderInfo5 = this;
            this.z = this.J(string5, bl5, clazz5);
            if (ForgeVersion.MC_1_21_11.d()) {
                Class clazz6 = MappedClasses.YU;
                boolean bl6 = true;
                String string6 = "level";
                MActiveRenderInfo mActiveRenderInfo6 = this;
                this.s = this.J(string6, bl6, clazz6);
            } else {
                Class clazz7 = MappedClasses.zJ;
                boolean bl7 = true;
                String string7 = "world";
                MActiveRenderInfo mActiveRenderInfo7 = this;
                this.s = this.J(string7, bl7, clazz7);
            }
        }
        if (ForgeVersion.MC_1_7_10.L()) {
            Class[] classArray = new Class[]{MappedClasses.YU, MappedClasses.zm, Float.TYPE};
            Class clazz = MappedClasses.Zk;
            boolean bl = true;
            String string = "getBlockAtEntityViewpoint";
            MActiveRenderInfo mActiveRenderInfo = this;
            this.A = mActiveRenderInfo.registerStaticMethod(string, bl, clazz, classArray);
        } else if (ForgeVersion.MC_1_8_9.L()) {
            Class[] classArray = new Class[]{MappedClasses.YU, MappedClasses.zc, Float.TYPE};
            Class clazz = MappedClasses.Zk;
            boolean bl = true;
            String string = "getBlockAtEntityViewpoint";
            MActiveRenderInfo mActiveRenderInfo = this;
            this.A = mActiveRenderInfo.registerStaticMethod(string, bl, clazz, classArray);
        } else if (ForgeVersion.MC_1_12_2.L()) {
            Class[] classArray = new Class[]{MappedClasses.YU, MappedClasses.zc, Float.TYPE};
            Class clazz = MappedClasses.Vv;
            boolean bl = true;
            String string = "getBlockStateAtEntityViewpoint";
            MActiveRenderInfo mActiveRenderInfo = this;
            this.A = mActiveRenderInfo.registerStaticMethod(string, bl, clazz, classArray);
        }
    }

    public static float q(MActiveRenderInfo mActiveRenderInfo, Object object) {
        return mActiveRenderInfo.G(object);
    }

    public static Object d(MActiveRenderInfo mActiveRenderInfo, Object object) {
        return mActiveRenderInfo.T(object);
    }

    private Object n(Object object) {
        return this.f.getObject(object);
    }
}

