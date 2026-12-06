package sculk.of.ixra.world;

import java.util.*;
import net.minecraft.util.ResourceLocation;
import sculk.core.world.SculkBiomeProvider;
import sculk.core.world.SculkHeight;

/** Local upper slide for tall balsa mountains in the 256-block compatibility world. */
final class LegacyMountainCeiling {
    private static final ResourceLocation BALSA=new ResourceLocation("sculks_of_arda:radioactive_balsa_forest");
    private static final List<int[]> OFFSETS=new ArrayList<>();
    static {
        for(int x=-8;x<=8;x++)for(int z=-8;z<=8;z++)if(x*x+z*z<=64)OFFSETS.add(new int[]{x*4,z*4,x*x+z*z});
        OFFSETS.sort(Comparator.comparingInt(v->v[2]));
    }
    private final SculkBiomeProvider biomes;
    private final ThreadLocal<Map<Long,Double>> nodes=ThreadLocal.withInitial(()->new LinkedHashMap<Long,Double>(1024,.75F,true){
        @Override protected boolean removeEldestEntry(Map.Entry<Long,Double> e){return size()>8192;}
    });
    LegacyMountainCeiling(SculkBiomeProvider biomes){this.biomes=biomes;}
    double ceiling(int x,int z){
        if(!SculkHeight.legacyMode())return 320D;
        int qx=x>>2<<2,qz=z>>2<<2;
        double fx=smooth((x-qx)/4D),fz=smooth((z-qz)/4D);
        double a=lerp(fx,node(qx,qz),node(qx+4,qz));
        double b=lerp(fx,node(qx,qz+4),node(qx+4,qz+4));
        return lerp(fz,a,b);
    }
    private double node(int x,int z){
        long key=(x&0xffffffffL)|((long)z<<32);
        Map<Long,Double> cache=nodes.get();Double cached=cache.get(key);if(cached!=null)return cached;
        double ceiling=320D;
        for(int[] offset:OFFSETS)if(BALSA.equals(biomes.surfaceBiome(x+offset[0],z+offset[1]).getRegistryName())){
            // Full influence extends 8 blocks beyond the biome, so quart-cell
            // interpolation never raises a forest column into the tree headroom.
            double distance=Math.sqrt(offset[2])*4D;
            double blend=smooth(Math.max(0D,Math.min(1D,(distance-8D)/24D)));
            ceiling=152D+(320D-152D)*blend;
            break;
        }
        cache.put(key,ceiling);return ceiling;
    }
    private static double smooth(double t){return t*t*(3D-2D*t);}
    private static double lerp(double t,double a,double b){return a+(b-a)*t;}
}
