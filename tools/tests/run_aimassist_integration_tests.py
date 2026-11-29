#!/usr/bin/env python3
"""Exercise the real AimAssist parent and Simple controller with modeled wrappers."""
import argparse
from pathlib import Path
import subprocess
import tempfile
from run_rotation_controller_tests import STUBS as ROTATION_STUBS

ROOT = Path(__file__).resolve().parents[2]
STUBS = dict(ROTATION_STUBS)
STUBS.update({
    "gg/vape/module/Category.java": "package gg.vape.module; public enum Category { COMBAT }",
    "gg/vape/module/Mod.java": """package gg.vape.module; import java.util.*; import gg.vape.value.Value; public class Mod { private final List<Value<?,?>> values=new ArrayList<Value<?,?>>(); public Mod(){} public Mod(String n,int id,Category c,String d){} public void addValue(Value<?,?>... v){values.addAll(Arrays.asList(v));} public List<Value<?,?>> getValues(){return values;} public String getDetailedSuffix(){return "";} public void onEnable(){} public void onDisable(){} }""",
    "gg/vape/module/SubModule.java": """package gg.vape.module; import gg.vape.unmap.ModeOption; public class SubModule<T extends Mod> extends Mod { private T parent; private ModeOption selection; @SuppressWarnings("unchecked") public SubModule(Mod p,String n){parent=(T)p;selection=new ModeOption(n);} public T getParent(){return parent;} public ModeOption getSelectionValue(){return selection;} public boolean isSelectedSubModule(){return true;} }""",
    "gg/vape/value/Value.java": "package gg.vape.value; public class Value<A,B> {}",
    "gg/vape/value/BooleanValue.java": """package gg.vape.value; public class BooleanValue extends Value<Object,Object> { public boolean value; public BooleanValue(boolean v){value=v;} public Boolean getEffectiveValue(){return value;} public static BooleanValue create(Object o,String n,boolean v,String... d){return new BooleanValue(v);} public void addDependentValues(Value<?,?>... v){} public void setCompactListValue(LimitValue v){} }""",
    "gg/vape/value/NumberValue.java": """package gg.vape.value; public class NumberValue extends Value<Object,Object> { public double value; public NumberValue(double v){value=v;} public Double getValue(){return value;} public String getDisplayValue(){return Double.toString(value);} public void setMaximumFractionDigits(int n){} public static NumberValue create(Object o,String n,String f,String u,double min,double v,double max){return new NumberValue(v);} public static NumberValue create(Object o,String n,String f,String u,double min,double v,double max,double step,String... d){return new NumberValue(v);} }""",
    "gg/vape/value/ModeValue.java": """package gg.vape.value; import gg.vape.unmap.*; public class ModeValue extends Value<Object,Object> { public ModeSelection value; public ModeValue(ModeSelection v){value=v;} public ModeSelection getValue(){return value;} public static ModeValue create(Object o,String n,String d,ModeSelection v,ModeSelection... options){return new ModeValue(v);} public void addModeDependentValues(ModeOption m,Value<?,?>... v){} }""",
    "gg/vape/value/EntityTargetFilterValue.java": """package gg.vape.value; import gg.vape.wrapper.impl.*; public class EntityTargetFilterValue extends Value<Object,Object> { public static EntityTargetFilterValue createForModule(Object o){return new EntityTargetFilterValue();} public boolean isValidTarget(EntityLivingBase e){return ((Entity)e.getObject()).valid;} }""",
    "gg/vape/value/LimitValue.java": """package gg.vape.value; import java.util.*; import gg.vape.unmap.ItemLimitData; import gg.vape.wrapper.impl.ItemStack; public class LimitValue extends Value<Object,Object> { public static final Object ALLOW_LIST_COLOR=new Object(); public static LimitValue create(Object o,String id,String n,Object c,List<ItemLimitData> d){return new LimitValue();} public static LimitValue create(Object o,String id,String n,Object c,ItemLimitData d){return new LimitValue();} public boolean isValid(ItemStack s,boolean b){return true;} public boolean matches(ItemStack s){return true;} }""",
    "gg/vape/unmap/ItemLimitData.java": "package gg.vape.unmap; public class ItemLimitData { public ItemLimitData(String n){} }",
    "gg/vape/module/control/SharedModuleControlClaims.java": "package gg.vape.module.control; public class SharedModuleControlClaims { public static final Claim movementInput=new Claim(); public static class Claim {public boolean isLocked(){return false;}} }",
    "gg/vape/Vape.java": """package gg.vape; import gg.vape.wrapper.impl.*; public class Vape {public static final Vape INSTANCE=new Vape(); public Friends getFriendManager(){return new Friends();} public static class Friends {public boolean isFriend(EntityLivingBase e){return ((Entity)e.getObject()).friend;}} }""",
    "gg/vape/utils/RayTraceUtil.java": "package gg.vape.utils; import gg.vape.wrapper.impl.*; public class RayTraceUtil { public static boolean block; public static RayTraceResult o(){return new RayTraceResult(block);} }", 
    "gg/vape/wrapper/impl/ItemStack.java": "package gg.vape.wrapper.impl; public class ItemStack {}",
    "gg/vape/wrapper/impl/PlayerControllerMP.java": "package gg.vape.wrapper.impl; public class PlayerControllerMP {public boolean isNull(){return false;}}",
    "gg/vape/wrapper/impl/RayTraceResult_type.java": "package gg.vape.wrapper.impl; public class RayTraceResult_type {private static final RayTraceResult_type BLOCK=new RayTraceResult_type(); public static RayTraceResult_type block(){return BLOCK;}}",
    "gg/vape/wrapper/impl/RayTraceResult.java": "package gg.vape.wrapper.impl; public class RayTraceResult {private final boolean block; public RayTraceResult(){this(false);} public RayTraceResult(boolean b){block=b;} public boolean isNotNull(){return block;} public RayTraceResult_type getTypeOfHit(){return block ? RayTraceResult_type.block() : new RayTraceResult_type();}}", 
    "gg/vape/wrapper/impl/Entity.java": """package gg.vape.wrapper.impl; public class Entity { protected Object object; public double x,y,z; public float yaw,pitch,prevYaw,prevPitch,renderYaw,health=20; public boolean friend,valid=true,dead; public Entity(){object=this;} public Entity(Object o){object=o;} protected Entity data(){return object instanceof Entity && object!=this?(Entity)object:this;} public Object getObject(){return object;} public boolean isNull(){return object==null;} public boolean isNotNull(){return object!=null;} public boolean isInstance(Class<?> c){return object!=null && c.isInstance(object);} public boolean equals(Object o){return o instanceof Entity && object==((Entity)o).object;} public double c(){return data().x;} public double A(){return data().y;} public double Z(){return data().z;} public double z(){return data().x;} public double N(){return data().y;} public double h(){return data().z;} public double f(){return data().x;} public double R(){return data().z;} public float X(){return 1.62f;} public float Y(){return 1.8f;} public float J(){return data().yaw;} public float V(){return data().pitch;} public float j(){return data().prevYaw;} public float D(){return data().prevPitch;} public float s(){return data().renderYaw;} public void H(float v){data().yaw=v;} public void C(float v){data().pitch=v;} public void D(float v){data().prevYaw=v;} public void l(float v){data().prevPitch=v;} public void z(float v){data().renderYaw=v;} public AxisAlignedBB R$src$Lgg_vape_wrapper_impl_AxisAlignedBB_$r19dfl(){return new AxisAlignedBB(data().x,data().y,data().z);} public float getDistanceToEntity(Entity e){double dx=z()-e.z(),dy=N()-e.N(),dz=h()-e.h();return (float)Math.sqrt(dx*dx+dy*dy+dz*dz);} }""",
    "gg/vape/wrapper/impl/EntityLivingBase.java": """package gg.vape.wrapper.impl; public class EntityLivingBase extends Entity {public EntityLivingBase(){super();} public EntityLivingBase(Object o){super(o);} public float w$src$F$15l9epb(){return data().health;} public boolean M$src$Z$ff28xj(){return data().dead;} }""",
    "gg/vape/wrapper/impl/EntityPlayerSP.java": """package gg.vape.wrapper.impl; public class EntityPlayerSP extends EntityPlayer {public MovementInput movementInput(){return new MovementInput();} public ItemStack getHeldItemHand(){return new ItemStack();} public Entity S$src$Lgg_vape_wrapper_impl_Entity_$dgzs12(){return new Entity(null);} }""",
    "gg/vape/wrapper/impl/WorldClient.java": "package gg.vape.wrapper.impl; public class WorldClient extends World {}",
    "gg/vape/wrapper/impl/Minecraft.java": """package gg.vape.wrapper.impl; public class Minecraft {public static final EntityPlayerSP player=new EntityPlayerSP(); public static final GuiScreen screen=new GuiScreen(); public static final WorldClient world=new WorldClient(); public static final Settings settings=new Settings(); public static EntityPlayerSP thePlayer(){return player;} public static WorldClient theWorld(){return world;} public static GuiScreen currentScreen(){return screen;} public static Settings gameSettings(){return settings;} public static PlayerControllerMP playerController(){return new PlayerControllerMP();} public static class Settings {public float y(){return .5f;}} }""",
    "gg/vape/module/combat/aimassist/AimAssistTargetingSubModule.java": "package gg.vape.module.combat.aimassist; import gg.vape.module.*; import gg.vape.module.combat.AimAssist; import gg.vape.wrapper.impl.*; public class AimAssistTargetingSubModule extends SubModule<AimAssist> {public AimAssistTargetingSubModule(Mod p,String n){super(p,n);} public EntityLivingBase getTarget(){return null;}}",
    "gg/vape/module/combat/aimassist/AimAssistKissSubModule.java": "package gg.vape.module.combat.aimassist; import gg.vape.module.*; import gg.vape.module.combat.AimAssist; import gg.vape.wrapper.impl.*; public class AimAssistKissSubModule extends SubModule<AimAssist> {public AimAssistKissSubModule(Mod p,String n){super(p,n);} public EntityLivingBase getTarget(){return null;}}",
})
# These baseline stubs are needed by other controllers, not the parent/controller test.
for name in ("gg/vape/utils/RotationUtil.java", "gg/vape/utils/RotationVectorMath.java"):
    STUBS.pop(name)
for comparator in ("EntityArmorValueComparator", "EntityDistanceComparator", "EntityEquipmentValueComparator", "EntityHealthComparator"):
    STUBS["gg/vape/utils/" + comparator + ".java"] = "package gg.vape.utils; import java.util.Comparator; import gg.vape.wrapper.impl.Entity; public class " + comparator + " implements Comparator<Entity> {public int compare(Entity a,Entity b){return 0;}}"
STUBS.pop("gg/vape/module/combat/AimAssist.java")
SOURCES = ["src/main/java/gg/vape/rotation/RotationMath.java", "src/main/java/gg/vape/utils/SensitivityUtil.java",
           "src/main/java/gg/vape/module/combat/aimassist/SimpleAimMath.java",
           "src/main/java/gg/vape/module/combat/aimassist/AimAssistRotationSubModule.java",
           "src/main/java/gg/vape/module/combat/AimAssist.java", "tools/tests/AimAssistIntegrationTest.java"]

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java",default="java")
    parser.add_argument("--javac",default="javac")
    args=parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="vape-aim-parent-test-") as temp:
        root=Path(temp); classes=root/"classes"; classes.mkdir(); sources=[]
        for name,text in STUBS.items():
            path=root/"stubs"/name; path.parent.mkdir(parents=True,exist_ok=True)
            path.write_text(text,encoding="utf-8"); sources.append(str(path))
        subprocess.run([args.javac,"--release","8","-encoding","UTF-8","-d",str(classes)]
                       +sources+[str(ROOT/name) for name in SOURCES],cwd=ROOT,check=True)
        subprocess.run([args.java,"-cp",str(classes),"AimAssistIntegrationTest"],cwd=ROOT,check=True)
if __name__=="__main__":
    main()
