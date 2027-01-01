package workshop.cds6150b;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;



final class ShopParts {
    static CompoundTag tag(ItemStack item){
        return item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
    }
    static int blade(ItemStack item){
        for(int i=0;i<Parts.TOOLS.size();i++)if(item.is(Parts.tool(i)))return i;
        return -1;
    }
    static int edge(ItemStack item){
        return Math.clamp(tag(item).getCompound("Craft12").getInt("Edge"),0,100);
    }
    static String detail(CompoundTag m){
        var parts=new java.util.ArrayList<String>();
        if(m.contains("GearTeeth"))parts.add(m.getInt("GearTeeth")+" 齿 · m"+Billet.fmt(m.getInt("GearModule")*.01)+" · β "+Billet.fmt(m.getInt("GearHelix")*.1)+"°");
        if(m.contains("Hardness"))parts.add(m.getInt("Hardness")+" HRC");
        if(m.contains("Finish"))parts.add("Ra "+Billet.fmt(m.getInt("Finish")*.001)+" μm");
        if(m.contains("Edge"))parts.add("锋利度 "+m.getInt("Edge"));
        if(m.contains("HeatStage"))parts.add(m.getString("HeatStage")+" "+m.getInt("HeatTemp")+" ℃");
        if(m.getBoolean("Marked"))parts.add("划线 "+Billet.fmt(m.getDouble("MarkX"))+" / "+Billet.fmt(m.getDouble("MarkY")));
        if(!m.getString("Thread").isEmpty())parts.add(m.getString("Thread"));
        return String.join(" · ",parts);
    }
}
