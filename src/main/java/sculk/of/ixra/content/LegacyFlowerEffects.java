package sculk.of.ixra.content;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.Potion;
import org.apache.logging.log4j.LogManager;
import xy177.farmersfuturedelight.common.FFDConfig;

/** Preserves source flower effects while respecting FFD module and empty-list opt-outs. */
public final class LegacyFlowerEffects {
    private LegacyFlowerEffects(){ }
    public static void init(){
        boolean enabled=FFDConfig.flowersMode!=FFDConfig.FeatureMode.DISABLED
                &&FFDConfig.suspiciousStewMode!=FFDConfig.FeatureMode.DISABLED
                &&FFDConfig.suspiciousStewIngredients!=null&&FFDConfig.suspiciousStewIngredients.length>0;
        try{
            Class<?> api=Class.forName("xy177.farmersfuturedelight.common.registry.FFDSuspiciousStewIngredients");
            synchronized(api){
                List<?> current=(List<?>)api.getMethod("getRules").invoke(null);
                List<ItemStack> flowers=new ArrayList<>();
                for(JsonElement element:LegacyContent.read("content.json").getAsJsonObject().getAsJsonArray("blocks")){
                    JsonObject definition=element.getAsJsonObject();
                    if(LegacyContent.text(definition,"base","").equals("FlowerBlock"))
                        flowers.add(new ItemStack(LegacyContent.item(definition.get("id").getAsString())));
                }
                if(enabled){
                    List<Object> combined=new ArrayList<>(current);
                    Method find=api.getMethod("find",ItemStack.class);
                    Constructor<?> constructor=Class.forName(api.getName()+"$Rule").getDeclaredConstructor(Item.class,int.class,Potion.class,int.class);
                    constructor.setAccessible(true);
                    for(ItemStack flower:flowers){
                        if(flower.isEmpty())throw new IllegalStateException("Missing source flower item");
                        // Exact and wildcard user entries keep their configured effect and duration.
                        if(find.invoke(null,flower)==null)combined.add(constructor.newInstance(flower.getItem(),0,MobEffects.SPEED,2000));
                    }
                    if(combined.size()!=current.size()){
                        Field rules=api.getDeclaredField("rules");rules.setAccessible(true);
                        rules.set(null,Collections.unmodifiableList(combined));
                    }
                    LogManager.getLogger("ArdaFlowers").info("AS flower compatibility: {} default Speed/2000-tick rules added; configured rules retained",combined.size()-current.size());
                    return;
                }
                List<Object> retained=new ArrayList<>();
                Method ingredient=Class.forName(api.getName()+"$Rule").getMethod("ingredient");
                for(Object rule:current){
                    Ingredient matcher=(Ingredient)ingredient.invoke(rule);boolean ownFlower=false;
                    for(ItemStack flower:flowers)if(!flower.isEmpty()&&matcher.apply(flower)){ownFlower=true;break;}
                    if(!ownFlower)retained.add(rule);
                }
                if(retained.size()!=current.size()){
                    Field rules=api.getDeclaredField("rules");rules.setAccessible(true);
                    rules.set(null,Collections.unmodifiableList(retained));
                }
                LogManager.getLogger("ArdaFlowers").info("AS flower stew compatibility disabled by FFD configuration; removed {} AS ingredient rules",current.size()-retained.size());
            }
        }catch(ReflectiveOperationException error){throw new IllegalStateException("FFD suspicious stew ingredient rules are required",error);}
    }
}
