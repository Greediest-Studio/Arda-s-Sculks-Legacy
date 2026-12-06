package sculk.of.ixra.content;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.*;

/** Copper-bulb ingredient required by AS and absent from FFD 1.6.1/1.7.2. */
public final class CompatCopperBulb extends Block {
    public static final PropertyBool LIT = PropertyBool.create("lit"), POWERED = PropertyBool.create("powered");
    public CompatCopperBulb() { super(Material.IRON); setDefaultState(blockState.getBaseState().withProperty(LIT, false).withProperty(POWERED, false)); }
    @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, LIT, POWERED); }
    @Override public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(LIT, (meta & 1) != 0).withProperty(POWERED, (meta & 2) != 0); }
    @Override public int getMetaFromState(IBlockState state) { return (state.getValue(LIT) ? 1 : 0) | (state.getValue(POWERED) ? 2 : 0); }
    @Override public int damageDropped(IBlockState state) { return 0; }
    @Override public void onBlockAdded(World world, BlockPos pos, IBlockState state) { update(world, pos, state); }
    @Override public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) { update(world, pos, state); }
    private void update(World world, BlockPos pos, IBlockState state) {
        if (world.isRemote) return;
        boolean powered = world.isBlockPowered(pos);
        if (powered == state.getValue(POWERED)) return;
        world.setBlockState(pos, state.withProperty(POWERED, powered).withProperty(LIT, powered ? !state.getValue(LIT) : state.getValue(LIT)), 3);
        world.updateComparatorOutputLevel(pos, this);
    }
    @Override public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) { return state.getValue(LIT) ? 15 : 0; }
    @Override public boolean hasComparatorInputOverride(IBlockState state) { return true; }
    @Override public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) { return state.getValue(LIT) ? 15 : 0; }
}
