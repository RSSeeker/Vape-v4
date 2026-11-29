import gg.vape.mapping.MappingMethod;
import gg.vape.mapping.mappings.MMobSpawnerBaseLogic;
import gg.vape.wrapper.Wrapper;
import gg.vape.wrapper.impl.BlockPos;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.MobSpawnerBaseLogic;

/** Records the exact mapping call without requiring a running game. */
public final class SpawnerMappingTest {
    private static int checks;
    private static void check(boolean value, String message) { ++checks; if(!value) throw new AssertionError(message); }
    public static void main(String[] args) {
        Object logic=new Object(), position=new Object();
        ForgeVersion.version=110;
        Wrapper.vapeInstance.mappings.mobSpawnerBaseLogic=new MMobSpawnerBaseLogic();
        check(MappingMethod.registeredName.equals("getOrCreateDisplayEntity") && MappingMethod.registeredArity==2,
                "modern display mapping is level and position");
        MappingMethod.result="Zombie";
        MobSpawnerBaseLogic wrapper=new MobSpawnerBaseLogic(logic);
        check(wrapper.getEntityName(new BlockPos(position)).equals("Zombie"), "modern wrapper returns display name");
        check(MappingMethod.instance==logic && MappingMethod.args.length==2
                && MappingMethod.args[0]==Minecraft.world && MappingMethod.args[1]==position,
                "modern wrapper forwards actual world and block position");
        MappingMethod.result=null;
        check(wrapper.getEntityName(new BlockPos(position)).equals(""), "unavailable display entity is unknown");
        ForgeVersion.version=37;
        Wrapper.vapeInstance.mappings.mobSpawnerBaseLogic=new MMobSpawnerBaseLogic();
        MappingMethod.result="Skeleton";
        check(MappingMethod.registeredArity==1 && wrapper.getEntityName().equals("Skeleton"), "1.17 uses one-argument lookup");
        check(MappingMethod.args.length==1 && MappingMethod.args[0]==Minecraft.world, "1.17 forwards world");
        ForgeVersion.version=23;
        Wrapper.vapeInstance.mappings.mobSpawnerBaseLogic=new MMobSpawnerBaseLogic();
        MappingMethod.result="Spider";
        check(MappingMethod.registeredName.equals("getCachedEntity") && MappingMethod.registeredArity==0
                && wrapper.getEntityName().equals("Spider") && MappingMethod.args.length==0,
                "1.12 uses no-argument cached lookup");
        ForgeVersion.version=13;
        Wrapper.vapeInstance.mappings.mobSpawnerBaseLogic=new MMobSpawnerBaseLogic();
        MappingMethod.result="Creeper";
        check(MappingMethod.registeredName.equals("getEntityNameToSpawn") && MappingMethod.registeredArity==0
                && wrapper.getEntityName().equals("Creeper") && MappingMethod.args.length==0,
                "1.7 retains legacy name lookup");
        System.out.println("Spawner mapping: " + checks + " recording-stub assertions passed");
    }
}
