package workshop.cds6150b;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.*;
import static workshop.cds6150b.Lathe.*;

final class Parts extends CustomRecipe {
    static final DeferredRegister<RecipeSerializer<?>> RECIPES=DeferredRegister.create(Registries.RECIPE_SERIALIZER,ID);
    static final DeferredHolder<RecipeSerializer<?>,SimpleCraftingRecipeSerializer<Parts>> ASSEMBLE=
        RECIPES.register("prosthesis",()->new SimpleCraftingRecipeSerializer<>(Parts::new));
    static DeferredItem<Item> item(String id){return ITEMS.registerSimpleItem(id,new Item.Properties().stacksTo(1));}
    static final DeferredItem<Item> ARM=item("arm"), METAL=item("prosthesis"), BROKEN=item("broken_arm"),
        T1=item("turning"), T2=item("parting"), T3=item("threading"), T4=item("finishing"), DRILL=item("drill");
    static final java.util.List<DeferredItem<Item>> TOOLS=java.util.List.of(T1,T2,T3,T4,DRILL);
    static Item tool(int i){return TOOLS.get(i).get();}
    static Cut profile(ItemStack stack){
        if(!stack.is(SHAFT.get()))return null;
        Cut s=new Cut();
        return s.readPart(stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag())?s:null;
    }
    static boolean sleeve(Cut s){
        for(int r:s.in)if(r<=0)return false;
        return true;
    }
    static boolean stepped(Cut s){
        int a=-1;
        for(int i=0;i+16<s.out.length;i++){
            int r=s.out[i];boolean flat=true;
            for(int j=1;j<=16;j++)if(s.out[i+j]!=r){flat=false;break;}
            if(!flat)continue;
            if(a<0)a=r;else if(a!=r)return true;
        }
        return false;
    }
    Parts(CraftingBookCategory category){super(category);}
    @Override public boolean matches(CraftingInput input,Level level){
        Cut a=null,b=null;Billet plate=null,second=null;
        for(int j=0;j<input.size();j++){
            ItemStack stack=input.getItem(j);
            if(stack.isEmpty())continue;
            if(stack.is(Mill.PART.get())){
                Billet part=Mill.part(stack);
                if(part==null||part.steps!=null||a!=null||second!=null)return false;
                if(plate==null)plate=part;else second=part;
                continue;
            }
            if(plate!=null)return false;
            Cut s=profile(stack);
            if(s==null||b!=null)return false;
            if(a==null)a=s;else b=s;
        }
        if(second!=null)return plate.slotted()&&second.perforated()||second.slotted()&&plate.perforated();
        return b!=null&&((sleeve(a)&&stepped(b))||(sleeve(b)&&stepped(a)));
    }
    @Override public ItemStack assemble(CraftingInput input,HolderLookup.Provider regs){return METAL.get().getDefaultInstance();}
    @Override public boolean canCraftInDimensions(int w,int h){return w*h>=2;}
    @Override public RecipeSerializer<?> getSerializer(){return ASSEMBLE.get();}
}
