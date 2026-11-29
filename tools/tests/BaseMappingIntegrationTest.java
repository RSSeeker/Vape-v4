import gg.vape.Vape;
import gg.vape.mapping.MappedClasses;
import gg.vape.mapping.MappingField;
import gg.vape.mapping.mappings.MAtomicReferenceArrayBridge;
import gg.vape.mapping.mappings.MBlock;
import gg.vape.mapping.mappings.MChunk;
import gg.vape.mapping.mappings.MIBlockState;
import gg.vape.mapping.mappings.MItemBlock;
import gg.vape.mapping.mappings.MTileEntity;
import gg.vape.mapping.mappings.MVec3I;
import gg.vape.mapping.mappings.MWorld;
import gg.vape.mapping.runtime.MemberLookupSignature;
import gg.vape.mapping.runtime.RuntimeNameMappingRegistry;
import gg.vape.module.render.basefinder.BaseEvidenceScorer;
import gg.vape.module.render.basefinder.BaseEvidenceScorer.Evidence;
import gg.vape.module.render.basefinder.BaseEvidenceScorer.Kind;
import gg.vape.module.render.basefinder.BaseEvidenceScorer.Potential;
import gg.vape.reflect.Fabric12111Mappings;
import gg.vape.reflect.ParameterResolver;
import gg.vape.reflect.Reflections;
import gg.vape.reflect.Vanilla12111Mappings;
import gg.vape.wrapper.impl.LoadedBlockEntitySnapshot;
import gg.vape.wrapper.impl.TileEntity;
import gg.vape.wrapper.impl.World;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Production mapping/lookup/snapshot code with small, runtime-shaped classes. */
public final class BaseMappingIntegrationTest {
    private static int checks;
    private static void check(boolean value, String message) {
        ++checks;
        if (!value) throw new AssertionError(message);
    }
    private static Class<?> type(String name) throws Exception { return Class.forName(name); }
    private static MappingField mapped(Class<?> owner, String name, Class<?> fieldType, String expectedName) {
        MappingField field = new MappingField(null, owner, name, true, false, false, fieldType, 0).register();
        check(!field.hasResolutionFailed(), owner.getName() + "#" + name + " registered");
        check(expectedName.equals(field.getResolvedName()), owner.getName() + "#" + name + " resolved to " + expectedName);
        return field;
    }

    private static void exercise(String[] names, String[] fields) throws Exception {
        Class<?> behavior=type(names[0]), block=type(names[1]), source=type(names[2]), cache=type(names[3]);
        Class<?> storage=type(names[3] + "$" + names[4]), access=type(names[5]), chunk=type(names[6]);
        Class<?> vector=type(names[7]), position=type(names[8]), entity=type(names[9]);
        Class<?> level=type(names[10]), worldClass=type(names[11]), state=type(names[14]);
        MappingField description=mapped(behavior, "translationKey", String.class, fields[0]);
        MappingField cacheStorage=mapped(cache, "storage", storage, fields[1]);
        MappingField chunks=mapped(storage, "chunks", AtomicReferenceArray.class, fields[2]);
        MappingField entities=mapped(access, "blockEntities", Map.class, fields[3]);
        MappingField x=mapped(vector, "x", Integer.TYPE, fields[4]);
        MappingField y=mapped(vector, "y", Integer.TYPE, fields[5]);
        MappingField z=mapped(vector, "z", Integer.TYPE, fields[6]);
        MappingField entityPosition=mapped(entity, "pos", position, fields[7]);

        // The real mapping constructors also register many unrelated members;
        // these intentionally tiny fixtures do not implement them. Suppress
        // only those expected registration diagnostics, then assert every
        // member used by the base-finder path below.
        MBlock blockMapping;
        MWorld worldMapping;
        MIBlockState stateMapping;
        MItemBlock cacheMapping;
        MAtomicReferenceArrayBridge storageMapping;
        MChunk chunkMapping;
        MTileEntity entityMapping;
        MVec3I vectorMapping;
        PrintStream previousErr=System.err;
        try (PrintStream sink=new PrintStream(new ByteArrayOutputStream())) {
            System.setErr(sink);
            blockMapping=new MBlock();
            worldMapping=new MWorld();
            stateMapping=new MIBlockState();
            cacheMapping=new MItemBlock();
            storageMapping=new MAtomicReferenceArrayBridge();
            chunkMapping=new MChunk();
            entityMapping=new MTileEntity();
            vectorMapping=new MVec3I();
        } finally {
            System.setErr(previousErr);
        }
        Vape.INSTANCE.mappings.Cy=worldMapping;
        Vape.INSTANCE.mappings.qD=chunkMapping;
        Vape.INSTANCE.mappings.Cw=cacheMapping;
        Vape.INSTANCE.mappings.H=storageMapping;
        Vape.INSTANCE.mappings.tileEntity=entityMapping;
        Vape.INSTANCE.mappings.vec3i=vectorMapping;
        Vape.INSTANCE.mappings.qg=blockMapping;
        Vape.INSTANCE.mappings.DE=stateMapping;
        check(blockMapping.D.getOwnerClass()==behavior && !blockMapping.D.hasResolutionFailed(),
                "MBlock registers the description on BlockBehaviour, not its Block subclass");
        Object chest=block.getConstructor(String.class).newInstance("block.minecraft.chest");
        check("block.minecraft.chest".equals(description.getObject(chest)),
                "description field is read from a Block subclass using its actual declaring owner");
        check("block.minecraft.chest".equals(MBlock.l(blockMapping,chest)), "MBlock reads the description key");
        Map<Integer,Object> contents=new LinkedHashMap<Integer,Object>();
        for (int i=0; i<4; i++) {
            Object p=position.getConstructor(int.class,int.class,int.class).newInstance(-2+i,64,-33);
            contents.put(i, entity.getConstructor(position).newInstance(p));
        }
        Object chunkObject=chunk.getConstructor(Map.class).newInstance(contents);
        AtomicReferenceArray<Object> slots=new AtomicReferenceArray<Object>(3);
        slots.set(0,chunkObject);
        // Duplicate handles do not inflate the score even if repeated in a slot.
        slots.set(2,chunkObject);
        Object storageObject=storage.getConstructor(AtomicReferenceArray.class).newInstance(slots);
        Class<?> derivedCache=type(names[3]+"$Derived");
        Object cacheObject=derivedCache.getConstructor(storage).newInstance(storageObject);
        Object stateObject=state.getConstructor(block).newInstance(chest);
        Object world=worldClass.getConstructor(source,state).newInstance(cacheObject,stateObject);
        String descriptor=ParameterResolver.methodDescriptor(new Class<?>[0],source);
        Reflections.getMinecraftMethod(900,level,"getChunkSource",descriptor,true);
        check(fields[8].equals(Reflections.METHODS_BY_ID.get(900).getName()), "world chunk-source method mapped");
        Object actualSource=Reflections.invokeMethodObject(900,world);
        check(actualSource==cacheObject && cache.isInstance(actualSource), "world resolves its client chunk cache");
        check(worldMapping.j(world)==cacheObject, "MWorld uses the mapped LevelAccessor method");
        AtomicReferenceArray<?> actualSlots=(AtomicReferenceArray<?>)chunks.getObject(cacheStorage.getObject(actualSource));
        check(storageMapping.getChunks(cacheMapping.getStorage(actualSource))==actualSlots,
                "cache and storage mapping classes reach the same loaded slots");
        List<Object> copied=LoadedBlockEntitySnapshot.collect(actualSlots,
                handle -> (Map<?,?>)chunkMapping.j(handle));
        check(entities.getObject(chunkObject)==contents, "direct ChunkAccess field mapping resolves");
        World wrappedWorld=new World(world);
        check(wrappedWorld.E()!=null, "World accepts a subclassed client chunk cache");
        check(!stateMapping.O.hasResolutionFailed() && fields[10].equals(stateMapping.O.getResolvedName()),
                "MIBlockState resolves the inherited block method");
        check("block.minecraft.chest".equals(wrappedWorld.getBlockByPos(-2,64,-33).U()),
                "world position -> block state -> block -> mapped description key");
        List<Object> loaded=wrappedWorld.R$src$Ljava_util_List_$1ycbpra();
        check(loaded.equals(copied) && loaded.size()==8,
                "World copies loaded chunk slots through its real wrappers and MChunk owner");
        List<Evidence> evidence=new ArrayList<Evidence>();
        for (Object tile : loaded) {
            Object p=entityMapping.getBlockPos(tile);
            check(p!=null && p==entityPosition.getObject(tile), "MTileEntity maps the block-entity position");
            check(vectorMapping.getX(p)==x.getInt(p) && vectorMapping.getY(p)==y.getInt(p)
                    && vectorMapping.getZ(p)==z.getInt(p), "MVec3I maps all three coordinates");
            TileEntity wrappedTile=new TileEntity(tile);
            check(wrappedTile.getX()==x.getInt(p) && wrappedTile.getY()==y.getInt(p)
                    && wrappedTile.getZ()==z.getInt(p), "TileEntity and BlockPos wrappers retain mapped coordinates");
            evidence.add(new Evidence(wrappedTile.getX(),wrappedTile.getY(),wrappedTile.getZ(),Kind.STORAGE));
        }
        List<Potential> found=BaseEvidenceScorer.rank(evidence,16,8,12);
        check(found.size()==1 && found.get(0).score==8 && found.get(0).storage==4,
                "mapped positions feed a deduplicated four-storage potential");
        Potential first=found.get(0);
        check(first.x==-2 && first.y==64 && first.z==-33, "mapped negative coordinates are retained");
    }

    public static void main(String[] args) throws Exception {
        String label=args[0];
        String[] names=args[1].split(","), fields=args[2].split(",");
        MappedClasses.za=type(names[0]); MappedClasses.I=type(names[3]);
        MappedClasses.zd=type(names[3]+"$"+names[4]); MappedClasses.V=type(names[5]);
        MappedClasses.VJ=type(names[6]); MappedClasses.Vr=type(names[7]);
        MappedClasses.ZI=type(names[9]); MappedClasses.uE=type(names[10]); MappedClasses.Vt=type(names[2]);
        MappedClasses.Zk=type(names[1]); MappedClasses.lf=type(names[8]); MappedClasses.YU=type(names[11]);
        MappedClasses.zJ=type(names[12]); MappedClasses.Vv=type(names[0]+"$"+names[13]); MappedClasses.Zl=type(names[14]);
        RuntimeNameMappingRegistry.initializeRegistry();
        MemberLookupSignature description=RuntimeNameMappingRegistry.lookupFieldMapping(MappedClasses.za,"translationKey");
        MemberLookupSignature position=RuntimeNameMappingRegistry.lookupFieldMapping(MappedClasses.ZI,"pos");
        check(description!=null && "descriptionId".equals(description.runtimeName), "member table maps translationKey to descriptionId");
        check(position!=null && "worldPosition".equals(position.runtimeName), "member table maps pos to worldPosition");
        check("net/minecraft/world/level/block/state/BlockBehaviour".equals(
                RuntimeNameMappingRegistry.remapClassName("net/minecraft/block/AbstractBlock")),
                "class table maps the actual BlockBehaviour declaring owner");
        if (label.equals("vanilla12111")) {
            check(!Fabric12111Mappings.isRuntimePresent(), "vanilla is not detected as Fabric");
            check(Vanilla12111Mappings.resolveClass("net/minecraft/world/level/block/state/BlockBehaviour")==MappedClasses.za,
                    "vanilla joined.srg resolves BlockBehaviour class");
        } else if (label.equals("fabric12111")) {
            check(Fabric12111Mappings.isRuntimePresent(), "Fabric anchors select the intermediary member map");
            check(Fabric12111Mappings.resolveClass("net/minecraft/world/level/block/state/BlockBehaviour")==MappedClasses.za,
                    "Fabric joined.srg resolves BlockBehaviour class");
        }
        // Before and after the existing remap pass: 1.21.11 initially uses
        // Reflections and subsequently caches reflected fields; 26.x uses
        // the direct named-field path both times.
        Vape.INSTANCE.remapped=false;
        exercise(names,fields);
        Vape.INSTANCE.remapped=true;
        exercise(names,fields);
        System.out.println(label + ": " + checks + " mapping/snapshot assertions passed (fixtures, not gameplay)");
    }
}
