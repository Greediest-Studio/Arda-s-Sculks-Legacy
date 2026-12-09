package sculk.of.ixra.world;

import com.google.gson.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;
import sculk.core.api.SculkWorldgenRegistry;
import sculk.core.world.*;

/** AS's underground contribution; never paints a cave owned by another addon. */
final class SculkCaverns {
    static SculkBiome BIOME;
    static SculkBiome create() {
        JsonObject definition=new JsonParser().parse(WorldData.group("biome")
                .getAsJsonObject("sculks_of_arda:mushroom_sculk_forest").toString()).getAsJsonObject();
        definition.addProperty("has_precipitation",false);
        JsonArray features=new JsonArray();
        for(int i=0;i<11;i++) features.add(new JsonArray());
        definition.add("features",features);
        return BIOME=new SculkBiome("sculks_of_arda:sculk_caverns",definition);
    }
    static void register() {
        BIOME.resolve();
        BIOME.topBlock=WorldData.state("sculks_of_arda:mycelium_sculk_grass");
        BIOME.fillerBlock=WorldData.state("sculks_of_arda:deep_granulite_stone");
        JsonObject climate=new JsonObject();
        for(String axis:new String[]{"temperature","humidity","continentalness","erosion","depth","weirdness","offset"}) climate.addProperty(axis,0);
        SculkWorldgenRegistry.registerBiome(new ResourceLocation("sculks_of_arda:world"),BIOME,climate,SculkWorldgenRegistry.Layer.UNDERGROUND);
    }
    static void generate(SculkTerrainBuffer terrain,SculkBiomeProvider provider,SculkModernNoise noise) {
        IBlockState base=WorldData.state("minecraft:deepslate");
        IBlockState mushroom=WorldData.state("sculks_of_arda:deep_mushroom");
        IBlockState crystal=WorldData.state("sculks_of_arda:sculked_crystal_block");
        for(int x=0;x<16;x++) for(int z=0;z<16;z++) {
            int globalX=terrain.chunkX*16+x,globalZ=terrain.chunkZ*16+z;
            int ceiling=provider.undergroundCeiling(globalX,globalZ);
            for(int y=-59;y<ceiling && SculkHeight.caveSurfaceAllowed(y);y++) {
                if(terrain.get(x,y,z).getBlock()!=base.getBlock() || provider.undergroundMaterialBiome(globalX,y,globalZ)!=BIOME) continue;
                IBlockState above=terrain.get(x,y+1,z),below=terrain.get(x,y-1,z);
                boolean floor=above.getBlock()==Blocks.AIR;
                boolean exposed=floor || below.getBlock()==Blocks.AIR
                        || x>0 && terrain.get(x-1,y,z).getBlock()==Blocks.AIR
                        || x<15 && terrain.get(x+1,y,z).getBlock()==Blocks.AIR
                        || z>0 && terrain.get(x,y,z-1).getBlock()==Blocks.AIR
                        || z<15 && terrain.get(x,y,z+1).getBlock()==Blocks.AIR;
                if(!exposed) continue;
                double choice=noise.surfaceRandom("sculks_of_arda:cavern_floor",globalX,y,globalZ);
                terrain.set(x,y,z,floor?BIOME.topBlock:choice<.025?crystal:BIOME.fillerBlock);
                // One plant on a solid floor; no scans based on a mutable heightmap.
                if(floor && choice<.08 && SculkHeight.caveSurfaceAllowed(y+1) && y+2<ceiling && terrain.get(x,y+2,z).getBlock()==Blocks.AIR) {
                    // Deep mushrooms specifically require granulite, not mycelium.
                    terrain.set(x,y,z,BIOME.fillerBlock);
                    terrain.set(x,y+1,z,mushroom);
                }
            }
        }
    }
}
