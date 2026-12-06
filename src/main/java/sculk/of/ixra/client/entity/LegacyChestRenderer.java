package sculk.of.ixra.client.entity;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import sculk.of.ixra.content.LegacyContent;
import sculk.of.ixra.content.LegacyMachines;

/** Original chest geometry, moving lid and inventory renderer. */
public final class LegacyChestRenderer extends TileEntitySpecialRenderer<LegacyMachines.ChestTile> {
    private static final ResourceLocation TEXTURE=new ResourceLocation("sculks_of_arda","textures/block/remakesculkchest.png");
    private LegacyGeoModel model;
    private LegacyGeoModel model(){if(model==null)model=new LegacyGeoModel("sculkchest_-_converted");return model;}
    public static void register(){
        LegacyChestRenderer renderer=new LegacyChestRenderer();ClientRegistry.bindTileEntitySpecialRenderer(LegacyMachines.ChestTile.class,renderer);
        LegacyContent.item("sculk_chest").setTileEntityItemStackRenderer(new TileEntityItemStackRenderer(){
            @Override public void renderByItem(ItemStack stack,float partialTicks){
                net.minecraft.client.Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURE);
                GlStateManager.pushMatrix();GlStateManager.translate(.5,0,.5);GlStateManager.rotate(180,0,1,0);renderer.model().renderAnimation("1",0,.0625F);GlStateManager.popMatrix();
            }
        });
    }
    @Override public void render(LegacyMachines.ChestTile tile,double x,double y,double z,float partial,int destroyStage,float alpha){
        float facing=180;
        if(tile.hasWorld()){
            IBlockState state=tile.getWorld().getBlockState(tile.getPos());
            for(IProperty<?> property:state.getPropertyKeys())if(property.getName().equals("facing")){
                String value=state.getValue(property).toString();facing=value.equals("north")?180:value.equals("south")?0:value.equals("west")?90:270;
            }
        }
        bindTexture(TEXTURE);GlStateManager.pushMatrix();GlStateManager.translate(x+.5,y,z+.5);GlStateManager.rotate(facing,0,1,0);
        GlStateManager.enableBlend();GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);GlStateManager.color(1,1,1,alpha);
        float open=tile.prevLidAngle+(tile.lidAngle-tile.prevLidAngle)*partial;
        boolean closing=tile.lidAngle<tile.prevLidAngle;
        model().renderAnimation(closing?"2":"1",closing?(1-open)*1.25:open,.0625F);
        GlStateManager.disableBlend();GlStateManager.color(1,1,1,1);GlStateManager.popMatrix();
    }
}
