import gg.vape.event.impl.EventPreRenderTick;
import gg.vape.module.combat.AimAssist;
import gg.vape.module.combat.aimassist.AimAssistRotationSubModule;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.EntityLivingBase;
import gg.vape.wrapper.impl.Minecraft;
import java.lang.reflect.Field;

/** Real parent selection and Simple controller with modeled entity/world wrappers. */
public final class AimAssistIntegrationTest {
    private static int checks;
    private static void check(boolean ok, String message) { ++checks; if (!ok) throw new AssertionError(message); }
    private static Field field(Class<?> owner, String name) throws Exception { Field f=owner.getDeclaredField(name);f.setAccessible(true);return f; }
    private static EntityLivingBase entity(double x,double y,double z) {
        EntityLivingBase target=new EntityLivingBase();target.x=x;target.y=y;target.z=z;return target;
    }
    public static void main(String[] args) throws Exception {
        Minecraft.player.x=0;Minecraft.player.y=64;Minecraft.player.z=0;Minecraft.player.yaw=0;
        AimAssist aim=new AimAssist();
        EntityLivingBase north=entity(0,64,-4), south=entity(0,64,3), east=entity(4,64,0);
        Minecraft.world.entities.add(north);Minecraft.world.entities.add(south);Minecraft.world.entities.add(east);
        check(!aim.isValidTarget(north), "FOV rejects an exactly north target behind a south-facing player");
        check(aim.isValidTarget(east), "exact east is accepted at the 90-degree FOV boundary");
        check(aim.findBestTarget().getObject()==south, "yaw priority chooses the centered target");
        Minecraft.player.yaw=180;
        check(aim.isValidTarget(north) && !aim.isValidTarget(south), "cardinal FOV follows the current view yaw");
        Minecraft.player.yaw=0;
        Minecraft.world.entities.clear();Minecraft.world.entities.add(east);
        ((NumberValue)field(AimAssist.class,"distance").get(aim)).value=5.7;
        east.x=5.4;
        check(aim.isValidTarget(east), "fractional distance slider is not truncated to an integer");
        east.x=5.8;
        check(!aim.isValidTarget(east), "target outside fractional distance is rejected");
        east.x=4;
        east.friend=true;
        check(!aim.isValidTarget(east), "friends remain excluded");
        east.friend=false;east.health=0;
        check(!aim.isValidTarget(east), "dead targets remain excluded");
        east.health=20;east.valid=false;
        check(!aim.isValidTarget(east), "entity target filter remains enforced");
        east.valid=true;
        AimAssistRotationSubModule simple=(AimAssistRotationSubModule)field(AimAssist.class,"simpleRotation").get(aim);
        simple.onEnable();
        gg.vape.config.ClientSettings.attackDown=true;
        AimAssistRotationSubModule.runWorkerTick(simple);
        check(simple.getTarget()!=null && simple.getTarget().getObject()==east, "real parent supplies Simple's valid target");
        for(int i=0;i<80;i++) {
            field(AimAssistRotationSubModule.class,"lastRenderNanos").setLong(simple,System.nanoTime()-16666667L);
            simple.onPreRenderTick(new EventPreRenderTick());
        }
        check(Minecraft.player.yaw < -89 && Minecraft.player.yaw > -90.2, "real parent and Simple controller converge toward the target");
        gg.vape.config.ClientSettings.attackDown=false;
        float before=Minecraft.player.yaw;
        simple.onPreRenderTick(new EventPreRenderTick());
        check(Minecraft.player.yaw==before && simple.getTarget()==null, "default mouse-down setting stops tracking when released");
        simple.onDisable();
        System.out.println("AimAssist integration: " + checks + " headless parent/controller assertions passed");
    }
}
