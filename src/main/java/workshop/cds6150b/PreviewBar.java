package workshop.cds6150b;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.fml.loading.FMLPaths;

/** Local display option. Never changes the machine or sends an action to the server. */
final class PreviewBar {
    static final int GOLD=0xffffbd52, MINT=0xff56d5ba, STOCK=0xff577587;
    private static final Path FILE=FMLPaths.CONFIGDIR.get().resolve("cds6150b-preview.txt");
    static boolean enabled=read();
    private static boolean saved=true;
    static boolean read(){
        try{return !Files.exists(FILE)||!"off".equals(Files.readString(FILE).trim());}
        catch(IOException e){return true;}
    }
    static void toggle(){
        enabled=!enabled;
        try{Files.writeString(FILE,enabled?"on\n":"off\n");saved=true;}
        catch(IOException e){saved=false;}
    }
    static boolean hit(double x,double y,int h){return x>=9&&x<102&&y>=h-20&&y<h-3;}
    static boolean click(double x,double y,int h){
        if(!hit(x,y,h))return false;
        toggle();return true;
    }
    static void draw(GuiGraphics g,Font f,int w,int h,int mx,int my,String info){
        int y=h-20;
        g.fill(9,y,w-9,y+17,0xff09171e);
        g.fill(9,y,102,y+17,hit(mx,my,h)?0xff267f7c:enabled?0xff176859:0xff304957);
        g.drawCenteredString(f,"加工预览 "+(enabled?"开":"关")+" [P]",55,y+5,0xffefffff);
        int left=110;
        if(enabled){
            g.fill(left,y+5,left+6,y+12,GOLD);
            g.drawString(f,"预计",left+10,y+5,GOLD,false);
            left+=39;
        }
        String note=!saved?"设置未保存":enabled?info:"预览已关闭  ·  再按 P 开启";
        g.drawString(f,f.plainSubstrByWidth(note,w-left-12),left,y+5,saved?0xffb1cdd7:GOLD,false);
    }
}
