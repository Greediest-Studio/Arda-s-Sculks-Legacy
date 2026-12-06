package sculk.of.ixra.client.entity;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;

public final class LegacyArmorModels {
    private static final Map<EntityEquipmentSlot, WardenArmorModel> MODELS=new EnumMap<>(EntityEquipmentSlot.class);
    private LegacyArmorModels(){ }
    public static ModelBiped getArmorModel(EntityLivingBase entity,ItemStack stack,EntityEquipmentSlot slot,ModelBiped original){
        if(stack.isEmpty()||stack.getItem().getRegistryName()==null||!stack.getItem().getRegistryName().toString().startsWith("sculks_of_arda:warden_armor_"))return original;
        WardenArmorModel model=MODELS.computeIfAbsent(slot,key->new WardenArmorModel());
        model.setModelAttributes(original);model.isSneak=entity.isSneaking();model.isChild=entity.isChild();model.isRiding=entity.isRiding();
        model.setVisible(false);
        switch(slot){
            case HEAD:model.bipedHead.showModel=true;break;
            case CHEST:model.bipedBody.showModel=true;model.bipedRightArm.showModel=true;model.bipedLeftArm.showModel=true;break;
            case LEGS:case FEET:model.bipedRightLeg.showModel=true;model.bipedLeftLeg.showModel=true;break;
            default:break;
        }
        return model;
    }
}
