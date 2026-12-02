import gg.vape.event.impl.EventRender3D;
import gg.vape.module.render.SpawnerFinder;
import gg.vape.module.render.BaseFinder;
import gg.vape.module.render.basefinder.BaseEvidenceScorer;
import gg.vape.module.render.basefinder.BaseEvidenceScorer.Evidence;
import gg.vape.module.render.basefinder.BaseEvidenceScorer.Kind;
import gg.vape.module.render.basefinder.BaseEvidenceScorer.Potential;
import gg.vape.wrapper.impl.LoadedBlockEntitySnapshot;
import java.util.concurrent.atomic.AtomicReferenceArray;
import gg.vape.module.render.StorageESP;
import gg.vape.module.render.spawnerfinder.SpawnerNameMatcher;
import gg.vape.module.render.storage.StorageClusterFilter;
import gg.vape.utils.datas.HSBAData;
import gg.vape.utils.datas.HSBData;
import gg.vape.utils.render.BufferedGuiRenderPrimitives;
import gg.vape.utils.render.GuiRenderPrimitives;
import gg.vape.utils.render.OpenGlBackendHolder;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import gg.vape.utils.render.RenderUtil;
import gg.vape.value.BooleanValue;
import gg.vape.value.NumberValue;
import gg.vape.value.OptionalLimitValue;
import gg.vape.wrapper.impl.*;
import java.awt.Color;
import java.lang.reflect.Field;
import java.util.*;

/** Real event handlers with deterministic stub mappings, world and GL backend. */
public final class BaseHuntingModuleTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message);
    }
    private static Object field(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }
    private static void flag(Object object, String name, boolean value) throws Exception {
        ((BooleanValue)field(object, name)).setValue(value);
    }
    private static void number(Object object, String name, double value) throws Exception {
        ((NumberValue)field(object, name)).setValue(value);
    }
    private static HSBData boxAt(int x) {
        for (HSBData box : RenderUtil.boxes) if (box.F == x) return box;
        return null;
    }
    private static void resetState() {
        GuiRenderPrimitives.buffered = true;
        OpenGlBackendHolder.backend.states.clear();
        OpenGlBackendHolder.backend.enableCapability(2848);
        OpenGlBackendHolder.backend.disableCapability(3042);
        OpenGlBackendHolder.backend.disableCapability(2929);
        OpenGlBackendHolder.backend.disableCapability(2884);
        OpenGlBackendHolder.backend.disableCapability(3553);
        OpenGlBackendHolder.backend.line = 2.25f;
        BufferedGuiRenderPrimitives.capabilityState.depthWriteEnabled = false;
        GL11.glDepthMask(true);
        GL14.glBlendFuncSeparate(1, 0, 1, 0);
    }
    private static void setDivergentBufferedState() {
        resetState();
        OpenGlBackendHolder.backend.enableCapability(3042);
        OpenGlBackendHolder.backend.enableCapability(2884);
        GL11.glDisable(3042); // actual GL and the next buffered batch can differ
        GL11.glEnable(2929);
        GL11.glDisable(2884);
        GL11.glDepthMask(true);
        GL14.glBlendFuncSeparate(1, 0, 770, 771);
    }
    private static void checkDivergentBufferedState(String name) {
        check(BufferedGuiRenderPrimitives.capabilityState.blendEnabled
                        && !BufferedGuiRenderPrimitives.capabilityState.depthTestEnabled
                        && BufferedGuiRenderPrimitives.capabilityState.cullFaceEnabled
                        && !BufferedGuiRenderPrimitives.capabilityState.depthWriteEnabled,
                name + " restores buffered logical state");
        check(!GL11.glIsEnabled(3042) && GL11.glIsEnabled(2929) && !GL11.glIsEnabled(2884)
                        && GL11.glGetBoolean(2930), name + " restores distinct raw GL state");
        check(GL11.srcRgb==1 && GL11.dstRgb==0 && GL11.srcAlpha==770 && GL11.dstAlpha==771,
                name + " restores separate RGB and alpha blend factors");
        check(OpenGlBackendHolder.backend.line==2.25f && RenderUtil.matrices==0
                        && Minecraft.renderer.starts==Minecraft.renderer.ends,
                name + " balances matrix, lightmap and line width");
    }
    private static void checkState(String name) {
        check(!OpenGlBackendHolder.backend.isCapabilityEnabled(3042)
                && !OpenGlBackendHolder.backend.isCapabilityEnabled(2929)
                && !OpenGlBackendHolder.backend.isCapabilityEnabled(3553)
                && OpenGlBackendHolder.backend.isCapabilityEnabled(2848)
                && !BufferedGuiRenderPrimitives.capabilityState.depthWriteEnabled
                && OpenGlBackendHolder.backend.line == 2.25f && RenderUtil.matrices == 0,
                name + " restores render state and matrix");
        check(Minecraft.renderer.starts == Minecraft.renderer.ends, name + " balances renderer setup");
    }
    private static final class Pos implements StorageClusterFilter.Position {
        final int x, y, z;
        Pos(int x, int y, int z) { this.x=x; this.y=y; this.z=z; }
        public int x(){return x;} public int y(){return y;} public int z(){return z;}
    }
    private static void testClusters() {
        Random random = new Random(42);
        for (int iteration = 0; iteration < 80; ++iteration) {
            List<Pos> positions = new ArrayList<Pos>();
            int size = 1 + random.nextInt(80), radius = 1 + random.nextInt(12), min = 1 + random.nextInt(8);
            for (int i = 0; i < size; ++i) positions.add(new Pos(random.nextInt(61)-30, random.nextInt(21)-10, random.nextInt(61)-30));
            List<Pos> expected = new ArrayList<Pos>();
            for (Pos p : positions) {
                int count = 0;
                for (Pos q : positions) {
                    long dx=(long)p.x-q.x, dy=(long)p.y-q.y, dz=(long)p.z-q.z;
                    if (dx*dx+dy*dy+dz*dz <= radius*radius) ++count;
                }
                if (count >= min) expected.add(p);
            }
            check(StorageClusterFilter.filter(positions, radius, min).equals(expected), "cluster index matches brute force at negative coordinates");
        }
        List<Pos> edge = Arrays.asList(new Pos(-1,0,0), new Pos(2,0,0), new Pos(2,3,0), new Pos(2,4,0));
        check(StorageClusterFilter.filter(edge, 3, 2).equals(edge), "inclusive 3D radius and cross-cell neighbors");
        List<Pos> extremes = Arrays.asList(new Pos(Integer.MIN_VALUE,0,0), new Pos(Integer.MAX_VALUE,0,0));
        check(StorageClusterFilter.filter(extremes, 1, 2).isEmpty(), "extreme coordinate wrap cannot create false clusters");
    }
    private static void testStorage(EventRender3D event) throws Exception {
        ForgeVersion.version = 110;
        Minecraft.world = new WorldClient();
        Minecraft.player = new EntityPlayerSP();
        WorldClient world = Minecraft.world;
        TileObjects.Chest chest = new TileObjects.Chest(0,0,0); chest.openness=0.5f;
        TileObjects.Trapped trapped = new TileObjects.Trapped(3,0,0);
        TileObjects.Generic barrel = new TileObjects.Generic(20,0,0);
        TileObjects.Generic blast = new TileObjects.Generic(24,0,0);
        TileObjects.Generic smoker = new TileObjects.Generic(25,0,0);
        TileObjects.Chest far = new TileObjects.Chest(900,0,0);
        TileObjects.Ender ender = new TileObjects.Ender(10,0,0); ender.openness=0.8f;
        TileObjects.Dropper dropper = new TileObjects.Dropper(12,0,0);
        TileObjects.Dispenser dispenser = new TileObjects.Dispenser(13,0,0);
        TileObjects.Shulker shulker = new TileObjects.Shulker(18,0,0);
        TileObjects.Chest broken = new TileObjects.Chest(1,0,0); broken.failPosition=true;
        Collections.addAll(world.tiles, chest, trapped, barrel, blast, smoker, far, ender, dropper, dispenser, shulker, broken);
        world.put(20,0,0,"barrel"); world.put(24,0,0,"blast_furnace"); world.put(25,0,0,"smoker");
        StorageESP storage = new StorageESP(); storage.onEnable();
        resetState(); RenderUtil.reset(); storage.onRender3D(event);
        check(RenderUtil.boxes.size() == 3, "default targets are regular, trapped and barrel within range");
        check(boxAt(0).U.equals(new Color(1,255,146,100)) && boxAt(0) instanceof HSBAData,
                "regular chest retains its color and open outline");
        check(boxAt(3).U.equals(new Color(255,0,0,100)), "trapped subtype has its own color");
        check(boxAt(20).U.equals(new Color(255,185,80,100)), "barrel identified via block registry");
        check(boxAt(900)==null, "out-of-range and malformed entities are skipped");
        checkState("storage");
        number(storage,"range",Double.NaN); RenderUtil.reset(); storage.onRender3D(event);
        check(boxAt(900)==null, "invalid stored storage range falls back to a bounded default");
        number(storage,"range",512);

        number(storage,"clusterMinimum",2); number(storage,"clusterRadius",3);
        RenderUtil.reset(); storage.onRender3D(event);
        check(RenderUtil.boxes.size()==2 && boxAt(0)!=null && boxAt(3)!=null,
                "cluster threshold counts nearby enabled blocks including the target");
        flag(storage,"renderTrappedChests",false);
        RenderUtil.reset(); storage.onRender3D(event);
        check(RenderUtil.boxes.isEmpty(), "disabled storage does not count toward clusters");
        flag(storage,"renderTrappedChests",true); number(storage,"clusterMinimum",1);
        flag(storage,"renderDispenser",true); flag(storage,"renderDropper",false);
        RenderUtil.reset(); storage.onRender3D(event);
        check(boxAt(13)!=null && boxAt(12)==null, "disabled dropper is not misclassified as its dispenser superclass");
        flag(storage,"renderDropper",true); flag(storage,"renderFurnace",true); flag(storage,"renderShulker",true);
        flag(storage,"renderEnderchests",true); flag(storage,"outlineOpen",false); flag(storage,"showCoordinates",true);
        RenderUtil.reset(); storage.onRender3D(event);
        check(boxAt(12)!=null && boxAt(18)!=null && boxAt(24)!=null && boxAt(25)!=null,
                "dropper, shulker, blast furnace and smoker can be enabled");
        check(!(boxAt(0) instanceof HSBAData) && !(boxAt(10) instanceof HSBAData), "outline setting applies to both chest kinds");
        check(RenderUtil.labels.contains("20, 0, 0") && RenderUtil.labels.size()==RenderUtil.boxes.size(), "coordinates label each visible block");
        number(storage,"opacity",50); RenderUtil.reset(); storage.onRender3D(event);
        check(boxAt(0).U.equals(new Color(1,255,146,50)), "storage opacity multiplies the configured box alpha");
        check(new Color(RenderUtil.labelColors.get(0),true).getAlpha()==128
                && RenderUtil.labelBackgrounds.get(0).getAlpha()==64, "storage opacity scales coordinate text and background");
        number(storage,"opacity",0); RenderUtil.reset(); storage.onRender3D(event);
        check(RenderUtil.boxes.isEmpty() && RenderUtil.labels.isEmpty(), "zero opacity hides boxes and labels instead of drawing opaque text");
        number(storage,"opacity",1); RenderUtil.reset(); storage.onRender3D(event);
        check(new Color(RenderUtil.labelColors.get(0),true).getAlpha()==4, "very faint text avoids Minecraft's opaque RGB fallback");
        number(storage,"opacity",100); RenderUtil.reset(); storage.onRender3D(event);
        check(boxAt(0).U.equals(new Color(1,255,146,100)), "changing opacity never mutates the stored color");
        number(storage,"range",3);
        RenderUtil.reset(); storage.onRender3D(event);
        check(RenderUtil.boxes.size()==1 && boxAt(0)!=null, "storage range uses a 3D distance to the block center");
        checkState("storage coordinates");
        setDivergentBufferedState(); RenderUtil.reset(); storage.onRender3D(event);
        checkDivergentBufferedState("storage labels");
        RenderUtil.reset(); RenderUtil.failLabel=true;
        try { storage.onRender3D(event); throw new AssertionError("expected label exception"); }
        catch (IllegalStateException expected) { checkDivergentBufferedState("storage label failure"); }
        RenderUtil.reset(); RenderUtil.failCamera=true;
        try { storage.onRender3D(event); throw new AssertionError("expected camera exception"); }
        catch (IllegalStateException expected) { checkDivergentBufferedState("storage camera failure"); }
        resetState(); RenderUtil.reset(); RenderUtil.failBox=true;
        try { storage.onRender3D(event); throw new AssertionError("expected renderer exception"); }
        catch (IllegalStateException expected) { checkState("storage exception"); }
        RenderUtil.reset(); Minecraft.world = new WorldClient(); storage.onRender3D(event);
        check(RenderUtil.boxes.isEmpty(), "storage does not retain old-world results");

        // Legacy cached type can be uninitialized or wrong; actual block wins.
        ForgeVersion.version=23; Minecraft.world=new WorldClient();
        TileObjects.Chest legacyChest=new TileObjects.Chest(-2,0,0); legacyChest.chestType=1;
        TileObjects.Chest legacyTrap=new TileObjects.Chest(-3,0,0); legacyTrap.chestType=0;
        Collections.addAll(Minecraft.world.tiles,legacyChest,legacyTrap);
        Minecraft.world.put(-2,0,0,"chest"); Minecraft.world.put(-3,0,0,"trapped_chest");
        storage.onEnable(); number(storage,"range",50); flag(storage,"showCoordinates",false);
        RenderUtil.reset(); storage.onRender3D(event);
        check(boxAt(-2).U.equals(new Color(1,255,146,100)) && boxAt(-3).U.equals(new Color(255,0,0,100)),
                "legacy trapped chest classification uses block type rather than stale cached type");
        GuiRenderPrimitives.buffered=false;
        flag(storage,"showCoordinates",true);
        GL11.glEnable(2884); GL11.glEnable(2896); GL11.glDisable(3553);
        GL11.glEnable(2929); GL11.glDisable(3042); GL11.glDepthMask(false);
        GL14.glBlendFuncSeparate(1,0,770,771);
        RenderUtil.reset(); storage.onRender3D(event);
        check(GL11.glIsEnabled(2884) && GL11.glIsEnabled(2896) && !GL11.glIsEnabled(3553)
                        && GL11.glIsEnabled(2929) && !GL11.glIsEnabled(3042) && !GL11.depthWrite,
                "legacy label restores lighting, texture, cull and depth state");
        check(GL11.srcRgb==1 && GL11.dstRgb==0 && GL11.srcAlpha==770 && GL11.dstAlpha==771,
                "legacy label restores separate blend factors");
        check(RenderUtil.matrices==0 && Minecraft.renderer.starts==Minecraft.renderer.ends,
                "legacy label balances its matrix and lightmap");

        ForgeVersion.version=110; resetState(); flag(storage,"showCoordinates",false);
        Object barrelHandle=Block.registry.get("barrel");
        Minecraft.world=new WorldClient();
        Minecraft.world.tiles.add(new TileObjects.Generic(1,0,0)); Minecraft.world.put(1,0,0,"barrel");
        Block.registry.remove("barrel"); storage.onEnable();
        RenderUtil.reset(); storage.onRender3D(event);
        check(RenderUtil.boxes.isEmpty(), "unavailable registry does not invent a barrel");
        Block.registry.put("barrel",barrelHandle);
        RenderUtil.reset(); storage.onRender3D(event);
        check(RenderUtil.boxes.isEmpty(), "failed registry lookup is rate-limited between retries");
        Field retry=StorageESP.class.getDeclaredField("nextBlockResolveAt"); retry.setAccessible(true); retry.setLong(storage,0L);
        RenderUtil.reset(); storage.onRender3D(event);
        check(boxAt(1)!=null, "barrel is found after a transient registry failure");
        Block.registry.put("barrel",new Object());
        Minecraft.world=new WorldClient();
        Minecraft.world.tiles.add(new TileObjects.Generic(2,0,0)); Minecraft.world.put(2,0,0,"barrel");
        RenderUtil.reset(); storage.onRender3D(event);
        check(boxAt(2)!=null, "block type cache is refreshed when the world changes");
        Block.registry.put("barrel",barrelHandle);
    }
    private static void testSpawners(EventRender3D event) throws Exception {
        ForgeVersion.version=110; Minecraft.world=new WorldClient(); Minecraft.player=new EntityPlayerSP();
        TileObjects.Spawner zombie=new TileObjects.Spawner(1,0,0,"Zombie");
        TileObjects.Spawner unknown=new TileObjects.Spawner(2,0,0,"");
        TileObjects.Spawner missing=new TileObjects.Spawner(3,0,0,null); missing.failName=true;
        TileObjects.Spawner villager=new TileObjects.Spawner(4,0,0,"Aldeano zombi");
        TileObjects.Spawner other=new TileObjects.Spawner(5,0,0,"Cow");
        TileObjects.Spawner far=new TileObjects.Spawner(900,0,0,"Zombie");
        Collections.addAll(Minecraft.world.tiles,zombie,unknown,missing,villager,other,far);
        SpawnerFinder spawner=new SpawnerFinder(); resetState(); RenderUtil.reset(); spawner.onRender3D(event);
        check(RenderUtil.labels.size()==3, "default whitelist plus unknown spawners, with range filtering");
        check(RenderUtil.labels.get(1).contains("Unknown Spawner") && RenderUtil.labels.get(2).contains("Unknown Spawner"),
                "missing names and name-mapping failures are visible as unknown");
        checkState("spawner");
        number(spawner,"range",Double.NaN); RenderUtil.reset(); spawner.onRender3D(event);
        check(RenderUtil.labels.size()==3, "invalid stored spawner range falls back to a bounded default");
        number(spawner,"range",512);
        flag(spawner,"showUnknown",false); flag(spawner,"showCoordinates",true);
        OptionalLimitValue whitelist=(OptionalLimitValue)field(spawner,"spawnerWhitelist");
        whitelist.values.clear(); whitelist.values.add("minecraft:zombie_villager");
        RenderUtil.reset(); spawner.onRender3D(event);
        check(RenderUtil.labels.size()==1 && RenderUtil.labels.get(0).contains("Aldeano zombi Spawner (4, 0, 0)"),
                "namespaced multiword whitelist matches a localized mob name and displays coordinates");
        whitelist.disabled.add("minecraft:zombie_villager"); RenderUtil.reset(); spawner.onRender3D(event);
        check(RenderUtil.labels.isEmpty(), "a nonempty list with all entries disabled matches no known mobs");
        whitelist.values.clear(); RenderUtil.reset(); spawner.onRender3D(event);
        check(RenderUtil.labels.size()==3, "empty whitelist shows all known spawners, not unknown when disabled");
        number(spawner,"range",2); RenderUtil.reset(); spawner.onRender3D(event);
        check(RenderUtil.labels.size()==1 && RenderUtil.labels.get(0).contains("Zombie"), "spawner range updates immediately");
        setDivergentBufferedState(); RenderUtil.reset(); spawner.onRender3D(event);
        checkDivergentBufferedState("spawner label");
        RenderUtil.reset(); RenderUtil.failLabel=true;
        try { spawner.onRender3D(event); throw new AssertionError("expected label exception"); }
        catch (IllegalStateException expected) { checkDivergentBufferedState("spawner label failure"); }
        RenderUtil.reset(); RenderUtil.failCamera=true;
        try { spawner.onRender3D(event); throw new AssertionError("expected camera exception"); }
        catch (IllegalStateException expected) { checkDivergentBufferedState("spawner camera failure"); }
        resetState(); RenderUtil.reset(); RenderUtil.failLabel=true;
        try { spawner.onRender3D(event); throw new AssertionError("expected label exception"); }
        catch (IllegalStateException expected) { checkState("spawner exception"); }
        RenderUtil.reset(); Minecraft.world=new WorldClient(); spawner.onRender3D(event);
        check(RenderUtil.labels.isEmpty(), "spawner finder does not retain old-world results");
        check(SpawnerNameMatcher.matches("entity.minecraft.zombie_villager", false,
                Arrays.asList("Zombie Villager"), key -> key), "description keys and spaced names normalize consistently");
        check(SpawnerNameMatcher.matches("mymod:evil_mob", false, Arrays.asList("evil mob"), key -> key),
                "custom namespace and spaces can match");
        check(SpawnerNameMatcher.matches("Skeleton", false, Arrays.asList("Zombie", "Skeleton"), key -> {throw new IllegalStateException();}),
                "literal whitelist matches remain usable when localization fails");
        check(!SpawnerNameMatcher.matches("Cow", false, Arrays.asList("Zombie"), key -> {throw new IllegalStateException();}),
                "unavailable translations do not crash or invent matches");
        check(!SpawnerNameMatcher.matches("", true, Collections.<String>emptyList(), key -> key), "unknown name is separate from whitelist matching");
    }
    private static void testEvidenceScoring() {
        check(BaseEvidenceScorer.score(2,1,0)==5, "typical dungeon is down-ranked rather than called a base");
        check(BaseEvidenceScorer.score(4,0,0)==8, "storage-dense clusters meet default score");
        check(BaseEvidenceScorer.score(0,2,0)==8, "multiple nearby spawners meet default score");
        check(BaseEvidenceScorer.score(100,100,100)==41, "counts are capped");
        List<Evidence> border=Arrays.asList(new Evidence(-2,64,0,Kind.STORAGE), new Evidence(-1,64,0,Kind.STORAGE),
                new Evidence(0,64,0,Kind.STORAGE), new Evidence(1,64,0,Kind.STORAGE));
        List<Potential> result=BaseEvidenceScorer.rank(border,8,8,12);
        check(result.size()==1 && result.get(0).score==8 && result.get(0).storage==4,
                "storage across negative/positive chunk borders creates one candidate");
        List<Evidence> duplicate=Arrays.asList(new Evidence(0,0,0,Kind.STORAGE), new Evidence(0,0,0,Kind.STORAGE),
                new Evidence(0,0,0,Kind.STORAGE), new Evidence(0,0,0,Kind.SPAWNER));
        check(BaseEvidenceScorer.rank(duplicate,16,8,10).isEmpty(), "duplicate handles never inflate score");
        List<Evidence> vertical=Arrays.asList(new Evidence(0,0,0,Kind.STORAGE),new Evidence(1,40,0,Kind.STORAGE),
                new Evidence(2,80,0,Kind.STORAGE),new Evidence(3,120,0,Kind.STORAGE));
        check(BaseEvidenceScorer.rank(vertical,16,8,10).isEmpty(), "unrelated vertical layers are not grouped");
        List<Evidence> extremes=Arrays.asList(new Evidence(Integer.MIN_VALUE,0,0,Kind.STORAGE),
                new Evidence(Integer.MAX_VALUE,0,0,Kind.STORAGE));
        check(BaseEvidenceScorer.rank(extremes,1,4,10).isEmpty(), "extreme coordinates do not overflow into a cluster");
        Random random=new Random(807);
        for(int iteration=0;iteration<100;++iteration) {
            List<Evidence> points=new ArrayList<Evidence>(); Set<String> positions=new HashSet<String>();
            for(int i=0;i<70;++i) {
                int x=random.nextInt(61)-30,y=random.nextInt(35)-17,z=random.nextInt(61)-30;
                if(positions.add(x+","+y+","+z)) points.add(new Evidence(x,y,z,Kind.values()[random.nextInt(3)]));
            }
            int radius=1+random.nextInt(20), best=0;
            for(Evidence anchor:points) {
                if(anchor.kind==Kind.UTILITY)continue;
                int st=0,sp=0,ut=0;
                for(Evidence other:points) {
                    long dx=(long)anchor.x-other.x,dy=(long)anchor.y-other.y,dz=(long)anchor.z-other.z;
                    if(dx*dx+dy*dy+dz*dz>(long)radius*radius)continue;
                    if(other.kind==Kind.STORAGE)st++; else if(other.kind==Kind.SPAWNER)sp++; else ut++;
                }
                best=Math.max(best,BaseEvidenceScorer.score(st,sp,ut));
            }
            result=BaseEvidenceScorer.rank(points,radius,1,7);
            check(result.size()<=7 && (result.isEmpty()?best==0:result.get(0).score==best),
                    "spatial scoring matches brute-force top score and label cap");
        }
    }
    private static void testLoadedSnapshots() {
        AtomicReferenceArray<Object> chunks=new AtomicReferenceArray<Object>(4);
        Map<String,String> a=new LinkedHashMap<String,String>(); a.put("a","chest");
        Map<String,String> b=new LinkedHashMap<String,String>(); b.put("b","spawner");
        chunks.set(0,a); chunks.set(1,"unloading"); chunks.set(3,b);
        LoadedBlockEntitySnapshot.Snapshot captured=LoadedBlockEntitySnapshot.capture(chunks,chunk -> {
            if(chunk instanceof String)throw new IllegalStateException("unloading");
            return (Map<?,?>)chunk;
        });
        List<Object> snapshot=captured.entities;
        check(snapshot.equals(Arrays.asList("chest","spawner")),"bad chunk does not hide other loaded chunks");
        check(captured.available && captured.slots==4 && captured.loadedChunks==3 && captured.unreadableChunks==1,
                "snapshot reports slot, loaded and unreadable counts separately");
        a.clear(); chunks.set(3,null);
        check(snapshot.size()==2,"snapshot does not retain live map views");
        check(LoadedBlockEntitySnapshot.collect(null,chunk -> null).isEmpty(),"absent chunk storage has no evidence");
        check(!LoadedBlockEntitySnapshot.capture(null,chunk -> null).available,
                "missing chunk storage is unknown rather than zero loaded chunks");
        check(LoadedBlockEntitySnapshot.fromLegacy(Arrays.asList("x")).available
                        && LoadedBlockEntitySnapshot.fromLegacy(Arrays.asList("x")).slots==-1,
                "legacy list has unknown modern slot counts");
        check(!LoadedBlockEntitySnapshot.fromLegacy(null).available,"a missing legacy list is unavailable");
        AtomicReferenceArray<Object> unreadable=new AtomicReferenceArray<Object>(1); unreadable.set(0,"chunk");
        LoadedBlockEntitySnapshot.Snapshot missingMap=LoadedBlockEntitySnapshot.capture(unreadable,chunk -> null);
        check(missingMap.available && missingMap.loadedChunks==1 && missingMap.unreadableChunks==1
                        && missingMap.entities.isEmpty(),"a missing chunk map is tracked as unreadable, not empty evidence");
    }
    private static void expire(BaseFinder finder) throws Exception {
        Field timestamp=BaseFinder.class.getDeclaredField("scannedAt"); timestamp.setAccessible(true); timestamp.setLong(finder,0L);
    }
    private static void testBaseFinder(EventRender3D event) throws Exception {
        ForgeVersion.version=110; Minecraft.world=new WorldClient(); Minecraft.player=new EntityPlayerSP();
        Minecraft.player.y=64;
        WorldClient world=Minecraft.world;
        TileObjects.Chest one=new TileObjects.Chest(-1,64,0), two=new TileObjects.Chest(0,64,0), three=new TileObjects.Chest(1,64,0);
        TileObjects.Spawner spawner=new TileObjects.Spawner(2,64,0,"Zombie");
        TileObjects.Hopper hopper=new TileObjects.Hopper(3,64,0);
        TileObjects.Chest stale=new TileObjects.Chest(4,64,0);
        Collections.addAll(world.tiles,one,two,three,spawner,hopper,stale,one);
        world.put(-1,64,0,"chest"); world.put(0,64,0,"chest"); world.put(1,64,0,"chest");
        world.put(2,64,0,"spawner"); world.put(3,64,0,"hopper"); world.put(4,64,0,"stone");
        BaseFinder finder=new BaseFinder(); finder.onEnable();
        resetState(); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.size()==1 && RenderUtil.boxes.size()==1,"finder renders one marker for dense cross-chunk cluster");
        check(RenderUtil.labels.get(0).contains("Potential 12 [S3 P1 U1]") && RenderUtil.labels.get(0).contains("-1, 64, 0"),
                "label shows ranking, evidence counts and observed coordinates without claiming a confirmed base");
        checkState("base finder");
        world.unloaded.add("-1,0"); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.isEmpty(),"cached marker hides when anchor chunk unloads");
        world.unloaded.clear(); number(finder,"minimumScore",13); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.isEmpty(),"score changes invalidate cached results immediately");
        number(finder,"minimumScore",8);
        flag(finder,"showBoxes",false); flag(finder,"showCoordinates",false); flag(finder,"showDistance",false);
        RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.size()==1 && RenderUtil.boxes.isEmpty() && !RenderUtil.labels.get(0).contains("64"),
                "presentation settings apply immediately");
        setDivergentBufferedState(); RenderUtil.reset(); finder.onRender3D(event);
        checkDivergentBufferedState("base finder label");
        RenderUtil.reset(); RenderUtil.failLabel=true;
        try {finder.onRender3D(event);throw new AssertionError("expected label exception");}
        catch(IllegalStateException expected){checkDivergentBufferedState("base finder label failure");}
        resetState(); RenderUtil.reset(); RenderUtil.failCamera=true;
        try {finder.onRender3D(event);throw new AssertionError("expected camera exception");}
        catch(IllegalStateException expected){checkState("base finder camera failure");}
        world.tiles.remove(two); world.tiles.remove(three); expire(finder); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.isEmpty(),"removed evidence disappears on bounded refresh");
        Minecraft.world=new WorldClient(); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.isEmpty(),"world change discards previously cached results");
        finder.onDisable();
    }
    private static void expireLog(BaseFinder finder) throws Exception {
        Field timestamp=BaseFinder.class.getDeclaredField("lastDiagnosticAt"); timestamp.setAccessible(true); timestamp.setLong(finder,0L);
    }
    private static void testMismatchDiagnostics(EventRender3D event) throws Exception {
        ForgeVersion.version=110; Minecraft.world=new WorldClient(); Minecraft.player=new EntityPlayerSP();
        Minecraft.player.x=123456; Minecraft.player.y=64; Minecraft.player.z=-234567;
        WorldClient world=Minecraft.world;
        Map<String,Object> first=new LinkedHashMap<String,Object>();
        for (int i=0;i<4;++i) {
            int x=123456+i;
            TileObjects.Chest chest=new TileObjects.Chest(x,64,-234567);
            first.put("c"+i,chest); world.put(x,64,-234567,"chest");
        }
        TileObjects.Chest stale=new TileObjects.Chest(123488,64,-234567);
        TileObjects.Chest staleDuplicate=new TileObjects.Chest(123488,64,-234567);
        TileObjects.Spawner crossType=new TileObjects.Spawner(123490,64,-234567,"Zombie");
        first.put("stale",stale); first.put("duplicate",staleDuplicate); first.put("cross",crossType);
        world.put(123488,64,-234567,"deepslate"); world.put(123490,64,-234567,"chest");
        AtomicReferenceArray<Object> chunks=new AtomicReferenceArray<Object>(4);
        chunks.set(0,first); chunks.set(1,"unloading");
        world.snapshotOverride=LoadedBlockEntitySnapshot.capture(chunks,chunk -> {
            if(chunk instanceof String)throw new IllegalStateException("unloading");
            return (Map<?,?>)chunk;
        });
        BaseFinder finder=new BaseFinder(); finder.onEnable();
        flag(finder,"showCoordinates",false); flag(finder,"showDistance",false);
        gg.vape.Vape.logs.clear(); resetState(); RenderUtil.reset(); finder.onRender3D(event);
        check(gg.vape.Vape.logs.isEmpty(),"diagnostics are off by default");
        check(RenderUtil.labels.size()==1 && RenderUtil.labels.get(0).contains("Potential 8 [S4 P0 U0]"),
                "mismatches do not inflate the normal cluster score");
        flag(finder,"showMismatches",true); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.size()==3 && RenderUtil.labels.get(1).equals("Unverified storage mismatch")
                        && RenderUtil.labels.get(2).equals("Unverified spawner mismatch"),
                "opt-in mismatches are separate unverified markers, with duplicate positions suppressed");
        check(RenderUtil.boxes.size()==3 && RenderUtil.boxes.get(1).U.equals(new Color(190,105,255,150)),
                "suspects have a distinct marker color");
        checkState("unverified markers");
        world.unloaded.add((123488>>4)+","+(-234567>>4)); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.size()==1,"unloaded mismatch anchors are hidden even while cached");
        world.unloaded.clear(); number(finder,"maxLabels",1); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.size()==1 && RenderUtil.labels.get(0).startsWith("Potential"),
                "ranked and suspect markers share the configured label limit");
        number(finder,"maxLabels",12);
        Minecraft.renderer.camera.present=true; Minecraft.renderer.camera.pos.x=123520;
        Minecraft.renderer.camera.pos.y=64; Minecraft.renderer.camera.pos.z=-234567;
        world.unloaded.add((123520>>4)+","+(-234567>>4));
        flag(finder,"diagnostics",true); expire(finder); RenderUtil.reset(); finder.onRender3D(event);
        check(gg.vape.Vape.logs.size()==1 && gg.vape.module.render.camera.FreecamTerrainHooks.enabled,
                "opt-in enables one bounded diagnostic report and camera telemetry");
        String log=gg.vape.Vape.logs.get(0);
        check(log.contains("slots=4 loadedChunks=2 unreadableChunks=1 blockEntities=7")
                        && log.contains("typeMismatches=3") && log.contains("candidates=1")
                        && log.contains("cameraDistanceBlocks=64 cameraChunkLoaded=false"),
                "diagnostics distinguish loaded slots, mismatches, results and the camera chunk");
        check(!log.contains("123456") && !log.contains("234567") && !log.contains("Zombie"),
                "aggregate diagnostic line contains neither absolute coordinates nor mob names");
        finder.onRender3D(event);
        check(gg.vape.Vape.logs.size()==1,"diagnostics are rate limited");
        flag(finder,"diagnostics",false); finder.onRender3D(event);
        check(!gg.vape.module.render.camera.FreecamTerrainHooks.enabled && gg.vape.Vape.logs.size()==1,
                "switching diagnostics off stops telemetry and logging");
        world.failSnapshot=true; world.snapshotOverride=null; flag(finder,"diagnostics",true); expire(finder); expireLog(finder);
        RenderUtil.reset(); finder.onRender3D(event);
        log=gg.vape.Vape.logs.get(gg.vape.Vape.logs.size()-1);
        check(RenderUtil.labels.isEmpty() && log.contains("scanError=IllegalStateException")
                        && !log.contains("private details"),
                "scan failure clears cached markers and logs only the exception type");
        finder.onDisable();
        check(!gg.vape.module.render.camera.FreecamTerrainHooks.enabled,"disabling BaseFinder turns diagnostic telemetry off");
        Minecraft.renderer.camera.present=false;
    }
    private static void testStateClassification(EventRender3D event) throws Exception {
        Minecraft.world=new WorldClient(); Minecraft.player=new EntityPlayerSP(); Minecraft.player.y=64;
        WorldClient world=Minecraft.world;
        for (int x=0;x<4;++x) {
            world.tiles.add(new TileObjects.Chest(x,64,0)); world.put(x,64,0,"chest");
        }
        world.tiles.add(new TileObjects.Spawner(10,64,0,"Zombie")); world.put(10,64,0,"stone");
        world.tiles.add(new TileObjects.Hopper(12,64,0)); world.put(12,64,0,"stone");
        world.tiles.add(new TileObjects.Chest(14,64,0)); world.put(14,64,0,"other:chest");
        world.tiles.add(new TileObjects.Chest(16,64,0)); world.blocks.put("16,64,0",new Object());
        world.tiles.add(new TileObjects.Chest(900,64,0)); world.put(900,64,0,"stone");
        TileObjects.Chest broken=new TileObjects.Chest(20,64,0); broken.failPosition=true; world.tiles.add(broken);
        BaseFinder finder=new BaseFinder(); finder.onEnable();
        flag(finder,"showCoordinates",false); flag(finder,"showDistance",false);
        flag(finder,"showMismatches",true); flag(finder,"diagnostics",true);
        gg.vape.Vape.logs.clear(); resetState(); RenderUtil.reset(); finder.onRender3D(event);
        String log=gg.vape.Vape.logs.get(0);
        check(log.contains("blockEntities=10") && log.contains("withinRange=8") && log.contains("badEntities=1")
                        && log.contains("unknownState=1") && log.contains("otherState=1")
                        && log.contains("fallback=1") && log.contains("typeMismatches=2") && log.contains("indicators=5"),
                "unknown, modded, invalid and out-of-range states are distinguished from recognized mismatches");
        check(RenderUtil.labels.size()==2 && RenderUtil.labels.get(0).startsWith("Potential")
                        && RenderUtil.labels.get(1).equals("Unverified spawner mismatch"),
                "utility mismatches are counted but only storage or spawner suspects get labels");
        finder.onDisable();
    }
    private static void testPacketHints(EventRender3D event) throws Exception {
        Minecraft.world=new WorldClient(); Minecraft.player=new EntityPlayerSP(); Minecraft.player.y=-40;
        WorldClient world=Minecraft.world;
        world.put(1,-40,1,"deepslate"); world.put(2,-40,1,"spawner");
        BaseFinder finder=new BaseFinder(); finder.onEnable();
        flag(finder,"showCoordinates",false); flag(finder,"showDistance",false);
        resetState(); RenderUtil.reset();
        finder.onTick(new gg.vape.event.impl.EventPreTick()); // activate before the first 3D render
        net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData packet =
                new net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData()
                    .add(1,-40,1,net.minecraft.world.level.block.entity.BlockEntityTypes.CHEST)
                    .add(2,-40,1,net.minecraft.world.level.block.entity.BlockEntityTypes.MOB_SPAWNER);
        gg.vape.module.render.packet.PacketEvidenceCapture.onChunk(world,0,0,packet);
        check(gg.vape.module.render.packet.PacketEvidenceCapture.snapshot(world).size()==2,
                "a client tick enables capture even before a 3D render");
        expire(finder); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.size()==1 && RenderUtil.labels.get(0).equals("Unverified packet storage mismatch"),
                "packet/state mismatch is shown separately; matching packet data is not a suspect or score");
        check(RenderUtil.boxes.size()==1 && RenderUtil.boxes.get(0).U.equals(new Color(190,105,255,150)),
                "packet hint uses unverified marker color");
        checkState("packet hint");
        world.failSnapshot=true; expire(finder); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.size()==1 && RenderUtil.labels.get(0).startsWith("Unverified packet"),
                "packet hints survive an unavailable loaded-entity snapshot");
        world.failSnapshot=false;
        world.put(1,-40,1,"chest"); expire(finder); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.isEmpty(),"a later matching block state clears the hint");
        world.put(1,-40,1,"deepslate"); world.unloaded.add("0,0");
        expire(finder); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.isEmpty(),"packet hints never render in unloaded chunks");
        world.unloaded.clear(); expire(finder); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.isEmpty(),"observed unload discards hints even if the chunk later returns");
        flag(finder,"packetHints",false);
        RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.isEmpty(),"turning packet hints off clears their capture");
        flag(finder,"packetHints",true); expire(finder); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.isEmpty(),"enabling capture does not invent entries from older chunks");
        gg.vape.module.render.packet.PacketEvidenceCapture.onChunk(world,0,0,packet);
        flag(finder,"diagnostics",true); gg.vape.Vape.logs.clear(); expire(finder); expireLog(finder);
        RenderUtil.reset(); finder.onRender3D(event);
        String log=gg.vape.Vape.logs.get(0);
        check(log.contains("packetWithinRange=2") && log.contains("packetMismatches=1")
                && log.contains("packetVisible=1") && log.contains("packetChunks=1"),
                "diagnostics separate received packet hints from loaded-entity results");
        check(!log.contains("-40") && !log.contains("CompoundTag"), "packet diagnostics omit positions and NBT");
        gg.vape.module.render.packet.PacketEvidenceCapture.onChunk(world,0,0,
                new net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData());
        expire(finder); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.isEmpty(),"a replacement packet removes the prior marker on refresh");
        gg.vape.module.render.packet.PacketEvidenceCapture.onChunk(world,0,0,packet);
        finder.onWorldChange(new gg.vape.event.impl.EventWorldChange(world,null));
        check(gg.vape.module.render.packet.PacketEvidenceCapture.snapshot(world).isEmpty(),
                "disconnect clears packet state even if there is no subsequent 3D render");
        Minecraft.world=new WorldClient(); expire(finder); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.isEmpty(),"world change discards packet hints");
        ForgeVersion.version=61; expire(finder); finder.onRender3D(event);
        gg.vape.module.render.packet.PacketEvidenceCapture.onChunk(Minecraft.world,0,0,packet);
        check(gg.vape.module.render.packet.PacketEvidenceCapture.snapshot(Minecraft.world).isEmpty(),
                "packet observer is disabled on 1.21.11");
        ForgeVersion.version=111; expire(finder); finder.onRender3D(event);
        gg.vape.module.render.packet.PacketEvidenceCapture.onChunk(Minecraft.world,0,0,packet);
        check(gg.vape.module.render.packet.PacketEvidenceCapture.snapshot(Minecraft.world).isEmpty(),
                "packet observer is disabled on unverified future versions");
        ForgeVersion.version=110;
        finder.onDisable();
        finder.onTick(new gg.vape.event.impl.EventPreTick());
        gg.vape.module.render.packet.PacketEvidenceCapture.onChunk(Minecraft.world,0,0,packet);
        check(gg.vape.module.render.packet.PacketEvidenceCapture.snapshot(Minecraft.world).isEmpty(),
                "a late tick cannot reactivate capture after disable");
    }
    private static void testCopperChestVariants(EventRender3D event) throws Exception {
        String[] names={"copper_chest", "exposed_copper_chest", "weathered_copper_chest", "oxidized_copper_chest",
                "waxed_copper_chest", "waxed_exposed_copper_chest", "waxed_weathered_copper_chest", "waxed_oxidized_copper_chest"};
        Minecraft.world=new WorldClient(); Minecraft.player=new EntityPlayerSP(); Minecraft.player.y=64;
        WorldClient world=Minecraft.world;
        net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData packet =
                new net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData();
        for (int x=0;x<names.length;++x) {
            Block.registry.put(names[x],new Object());
            world.put(x,64,0,names[x]);
            world.tiles.add(new TileObjects.Chest(x,64,0));
            packet.add(x,64,0,net.minecraft.world.level.block.entity.BlockEntityTypes.CHEST);
        }
        world.put(8,64,0,"deepslate");
        packet.add(8,64,0,net.minecraft.world.level.block.entity.BlockEntityTypes.CHEST);
        BaseFinder finder=new BaseFinder(); finder.onEnable(); finder.onTick(new gg.vape.event.impl.EventPreTick());
        flag(finder,"showCoordinates",false); flag(finder,"showDistance",false);
        flag(finder,"showMismatches",true); flag(finder,"diagnostics",true);
        gg.vape.module.render.packet.PacketEvidenceCapture.onChunk(world,0,0,packet);
        resetState(); RenderUtil.reset(); gg.vape.Vape.logs.clear(); finder.onRender3D(event);
        String log=gg.vape.Vape.logs.get(0);
        check(log.contains("indicators=8") && log.contains("typeMismatches=0"),
                "all eight copper chest block states count as compatible loaded chest evidence");
        check(log.contains("packetWithinRange=9") && log.contains("packetMismatches=1"),
                "matching copper chest packet types are not false packet mismatches");
        check(RenderUtil.labels.size()==2 && RenderUtil.labels.get(0).startsWith("Potential 16")
                && RenderUtil.labels.get(1).equals("Unverified packet storage mismatch"),
                "the real deepslate mismatch remains separate from the copper chest cluster");
        finder.onDisable();
    }
    private static void testPacketHintPriorities(EventRender3D event) throws Exception {
        Minecraft.world=new WorldClient(); Minecraft.player=new EntityPlayerSP(); Minecraft.player.y=64;
        WorldClient world=Minecraft.world;
        for (int x=0;x<4;++x) {
            world.tiles.add(new TileObjects.Chest(x,64,0)); world.put(x,64,0,"chest");
        }
        world.tiles.add(new TileObjects.Chest(10,64,0)); world.put(10,64,0,"deepslate");
        world.put(11,64,0,"deepslate"); world.put(12,64,0,"other:chest");
        world.put(640,64,0,"deepslate");
        BaseFinder finder=new BaseFinder(); finder.onEnable(); finder.onTick(new gg.vape.event.impl.EventPreTick());
        flag(finder,"showCoordinates",false); flag(finder,"showDistance",false); flag(finder,"showMismatches",true);
        net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData packet =
                new net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData()
                    .add(10,64,0,net.minecraft.world.level.block.entity.BlockEntityTypes.CHEST)
                    .add(10,64,0,net.minecraft.world.level.block.entity.BlockEntityTypes.CHEST)
                    .add(11,64,0,net.minecraft.world.level.block.entity.BlockEntityTypes.MOB_SPAWNER)
                    .add(12,64,0,net.minecraft.world.level.block.entity.BlockEntityTypes.CHEST)
                    .add(13,64,0,net.minecraft.world.level.block.entity.BlockEntityTypes.BARREL);
        gg.vape.module.render.packet.PacketEvidenceCapture.onChunk(world,0,0,packet);
        gg.vape.module.render.packet.PacketEvidenceCapture.onChunk(world,40,0,
                new net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData()
                    .add(640,64,0,net.minecraft.world.level.block.entity.BlockEntityTypes.CHEST));
        resetState(); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.size()==3 && RenderUtil.labels.get(0).startsWith("Potential 8")
                && RenderUtil.labels.get(1).equals("Unverified storage mismatch")
                && RenderUtil.labels.get(2).equals("Unverified packet spawner mismatch"),
                "ranked evidence precedes mismatches, duplicates collapse, and modded/unknown/out-of-range states are skipped");
        number(finder,"maxLabels",1); RenderUtil.reset(); finder.onRender3D(event);
        check(RenderUtil.labels.size()==1 && RenderUtil.labels.get(0).startsWith("Potential"),
                "normal scores and packet hints share the label limit with normal results first");
        finder.onDisable();
    }
    public static void main(String[] args) throws Exception {
        for (String name : Arrays.asList("chest","trapped_chest","barrel","blast_furnace","smoker","spawner","hopper","stone","deepslate","other:chest")) Block.registry.put(name,new Object());
        testClusters(); testEvidenceScoring(); testLoadedSnapshots();
        EventRender3D event=new EventRender3D();
        testStorage(event); testSpawners(event); testBaseFinder(event); testMismatchDiagnostics(event);
        testStateClassification(event); testPacketHints(event); testCopperChestVariants(event); testPacketHintPriorities(event);
        System.out.println("Base hunting modules: " + checks + " headless integration assertions passed");
    }
}
