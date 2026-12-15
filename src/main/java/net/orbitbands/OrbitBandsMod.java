package net.orbitbands;

import net.fabricmc.api.ModInitializer;
import net.minecraft.util.Identifier;
import net.orbitbands.logic.BandsLogic;
import net.orbitbands.network.ModPackets;
import net.orbitbands.registry.ModEntities;
import net.orbitbands.registry.ModItems;
import net.orbitbands.registry.ModSounds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class OrbitBandsMod implements ModInitializer {
    public static final String MOD_ID = "hero_arsenal"; // 영웅 무기고 (방패와 궤도 고리가 한 모드)
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ModSounds.init();
        ModItems.init();
        ModEntities.init();
        ModPackets.registerServer();
        BandsLogic.init();
        LOGGER.info("Orbit Bands loaded");
    }
}
