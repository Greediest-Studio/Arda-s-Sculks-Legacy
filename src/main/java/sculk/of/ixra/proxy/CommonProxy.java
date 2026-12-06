package sculk.of.ixra.proxy;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

public class CommonProxy {
    public void preInit() {}
    public void init() {}
    public void configurationError(String message) { throw new IllegalStateException(message); }
    public Object gui(int id, EntityPlayer player, World world, int x, int y, int z) { return null; }
}
