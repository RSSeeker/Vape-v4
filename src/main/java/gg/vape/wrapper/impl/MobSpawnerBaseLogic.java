package gg.vape.wrapper.impl;

import gg.vape.wrapper.Wrapper;

public class MobSpawnerBaseLogic
extends Wrapper {
    public MobSpawnerBaseLogic(Object wrappedObject) {
        super(wrappedObject);
    }


    public String getEntityName() {
        return this.getEntityName(null);
    }

    public String getEntityName(BlockPos position) {
        if (ForgeVersion.MC_1_12_2.d()) {
            Entity entity = new Entity(MobSpawnerBaseLogic.vapeInstance.getMappings().mobSpawnerBaseLogic.getCachedEntity(
                    this.I, ForgeVersion.MC_1_17.d() ? Minecraft.theWorld().getObject() : null,
                    position == null ? null : position.getObject()));
            if (entity.isNotNull()) {
                return entity.getName();
            }
            return "";
        }
        return MobSpawnerBaseLogic.vapeInstance.getMappings().mobSpawnerBaseLogic.getEntityNameToSpawn(this.I);
    }
}

