package workshop.cds6150b;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import static workshop.cds6150b.SawCut.Key.*;
import static workshop.cds6150b.Panel.*;
import workshop.cds6150b.SawCut.Key;
import java.util.*;

@EventBusSubscriber(modid=Lathe.ID,value=Dist.CLIENT)
final class SawPanel extends Screen {
    static Saw.Drive previewDrive;
    static SawCut preview;
    static String previewProblem;
    static boolean previewBar(){
        return false;
    }
    static Saw.Drive dragging;
    static double lastDrag;
    static double axisAt(Saw.Drive d){
        var p=Minecraft.getInstance().player;
        var eye=d.local(p.getEyePosition().subtract(d.getBlockPos().getBottomCenter()));
        var dir=d.local(p.getLookAngle());
        if(d.s.stock==null||Math.abs(dir.y)<.01)return Double.NaN;
        double t=(Saw.TABLE+d.s.stock.height*Saw.K*.5-eye.y)/dir.y;
        if(t<0||t>p.blockInteractionRange()+1)return Double.NaN;
        var hit=eye.add(dir.scale(t));
        double a=d.s.radians(),z=hit.x*Math.cos(a)+hit.z*Math.sin(a);
        if(Math.abs(z)>d.s.stock.width*Saw.K*.5+5)return Double.NaN;
        return (hit.z*Math.cos(a)-hit.x*Math.sin(a))/Saw.K;
    }
    static Saw.Drive active;static Key focus;static long quiet;
    final Saw.Drive drive;final SawCut s;
    static final int W=350,H=377;
    int ox,oy,mx,my;float scale;
    Key edit;String value="",warning="";
    record Button(int x,int y,int w,Key key,int step){}
    final List<Button> buttons=new ArrayList<>();
    SawPanel(Saw.Drive d){super(Component.literal("HB 260"));drive=d;s=d.s;}
    static void send(Saw.Drive d,Key k,int v){
        if(k==UNLOAD||k==TAKE)v=d.ticket();
        PacketDistributor.sendToServer(new Saw.Move(d.getBlockPos(),k.ordinal(),v));quiet=System.nanoTime()+900000000;
    }
    static Saw.Drive target(){
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.screen!=null||mc.level==null||mc.player.isSpectator()||!mc.player.getMainHandItem().isEmpty())return null;
        if(mc.hitResult instanceof BlockHitResult h&&h.getType()==HitResult.Type.BLOCK)return Saw.find(mc.level,h.getBlockPos());
        return null;
    }
    static Key pick(Saw.Drive d){
        var p=Minecraft.getInstance().player;
        return SawRig.pick(d,p.getEyePosition(),p.getLookAngle(),p.blockInteractionRange());
    }
    static String fmt(double n){return String.format(Locale.ROOT,"%.1f",n);}
    // Vanilla retries use while held. A returned piece can now occupy the same hand.
    static boolean waitingForRelease;
    // useWithoutItem runs inside vanilla's prediction callback, BEFORE the
    // vanilla use-on packet is sent. Delivering now would put an item into
    // the empty hand just in time for that same click to load it again.
    static Saw.Drive pickupDrive;
    static Saw.Move pickup;
    static void queuePickup(Saw.Drive d,Key k){
        pickupPressed();
        pickupDrive=d;
        pickup=new Saw.Move(d.getBlockPos(),k.ordinal(),d.ticket());
    }
    static void pickupPressed(){waitingForRelease=Minecraft.getInstance().options.keyUse.isDown();}
    @SubscribeEvent public static void repeat(InputEvent.InteractionKeyMappingTriggered e){
        if(waitingForRelease&&e.isUseItem()){e.setSwingHand(false);e.setCanceled(true);}
    }
    @SubscribeEvent public static void hover(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        if(pickup!=null){
            if(mc.level!=null&&mc.level==pickupDrive.getLevel()&&!pickupDrive.isRemoved()){
                PacketDistributor.sendToServer(pickup);
                quiet=System.nanoTime()+900000000;
            }
            pickup=null;pickupDrive=null;
        }
        if(!mc.options.keyUse.isDown()||mc.level==null||mc.screen!=null)waitingForRelease=false;
        if(previewBar()){active=null;focus=null;dragging=null;return;}
        active=target();
        if(dragging!=null){
            if(dragging!=active||!Minecraft.getInstance().options.keyUse.isDown())dragging=null;
            else{
                double x=axisAt(dragging);
                if(Double.isFinite(x)){
                    int delta=(int)Math.round((x-lastDrag)*10);
                    if(delta!=0){send(dragging,PUSH,delta);lastDrag=x;}
                }
                return;
            }
        }
        if(active==null){focus=null;return;}
        var p=Minecraft.getInstance().player;var k=pick(active);var s=active.s;
        if(System.nanoTime()>=quiet&&(focus!=k||p.tickCount%10==0)){
            String hint=k==null?"HB 260 · "+s.status()+"   潜行右键开面板":SawCut.NAMES[k.ordinal()]+switch(k){
                case TAKE->s.pending()>0?" · 优先取缓存，剩 "+s.pending()+" 件":s.keepRear?" · 取后段，前段留机":" · 取前段，后段留机";
                case UNLOAD->" · 包括余料和全部缓存";
                case ANGLE->"  "+fmt(s.angle*.1)+"° · 滚轮调节";
                case STOP->"  "+fmt(s.setpoint())+" mm · 滚轮调节";
                case PUSH->" · 滚轮送料 / 按住拖料 "+fmt(s.front())+" mm";
                case VISE->s.clamped?" · 已夹紧":" · 已松开";
                case FEED->"  "+SawCut.FEEDS[s.feed]+" mm/s";
                case SPEED->"  "+SawCut.SPEEDS[s.speed]+" m/min";
                default->"";
            };
            Body.tell(p,p.isShiftKeyDown()?"潜行右键 · 带锯床面板":hint);
        }
        focus=k;
    }
    static void adjust(Saw.Drive d,Key k,int dir){
        int step=hasControlDown()?1:hasShiftDown()?100:10;
        send(d,k,switch(k){
            case STOP->d.s.length+dir*step;
            case ANGLE->d.s.angle+dir*step;
            case ROLL->d.s.roll+dir*step;
            case DEPTH->d.s.depth+dir*step;
            case PUSH,JAW->dir*step;
            case BATCH->d.s.batch+dir;
            default->dir;
        });
    }
    static void use(Saw.Drive d,boolean crouch){
        if(crouch)Minecraft.getInstance().setScreen(new SawPanel(d));
        else{
            if(dragging==d)return;
            var k=pick(d);
            if(k==PUSH&&Double.isFinite(axisAt(d))){dragging=d;lastDrag=axisAt(d);}
            else if(k==TAKE||k==UNLOAD)queuePickup(d,k);
            else if(k!=null)adjust(d,k,1);
        }
    }
    @SubscribeEvent public static void wheel(InputEvent.MouseScrollingEvent e){
        var d=target();if(d==null||e.getScrollDeltaY()==0)return;
        var k=pick(d);if(k==VISE)k=JAW;
        if(k==STOP||k==ANGLE||k==FEED||k==SPEED||k==PUSH||k==JAW){
            adjust(d,k,e.getScrollDeltaY()>0?1:-1);e.setCanceled(true);
        }
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void tick(){
        if(drive.isRemoved()||minecraft.player==null||!drive.getBlockPos().closerToCenterThan(minecraft.player.position(),7))onClose();
    }
    void text(GuiGraphics g,String str,int x,int y,int col){g.drawString(font,str,x,y,col,false);}
    void centered(GuiGraphics g,String str,int x,int y,int col){text(g,str,x-font.width(str)/2,y,col);}
    void key(GuiGraphics g,int x,int y,int w,Key k,int step,String str,boolean on){
        buttons.add(new Button(x,y,w,k,step));
        boolean hover=mx>=x&&my>=y&&mx<x+w&&my<y+18;
        int bg=k==ESTOP?0xffa33635:on?ACTIVE:PANEL;
        g.fill(x,y,x+w,y+18,hover?0xff406478:bg);
        centered(g,str,x+w/2,y+5,on?0xffffffff:FG);
    }
    void field(GuiGraphics g,int x,Key k,String name,String str){
        text(g,name,x,109,DIM);
        key(g,x+42,104,18,k,-1,"−",false);
        key(g,x+62,104,76,k,0,edit==k?value+"_":str,edit==k);
        key(g,x+140,104,18,k,1,"+",false);
    }
    void plan(GuiGraphics g){
        g.fill(10,26,340,96,0xff09171e);
        if(s.stock==null){
            centered(g,"手持铁锭装圆料，铁块装板料",175,48,FG);
            centered(g,"也可装夹车削件、铣削件和锯切余料",175,66,DIM);return;
        }
        var b=s.stock;
        double k=Math.min(294/b.length,42/b.width);
        int x0=(int)Math.round(175-k*b.length/2),y0=(int)Math.round(63-k*b.width/2);
        int kerfColor=PreviewBar.enabled&&s.valid()?GOLD:0xffef5449;
        int w=350-2*x0,h=Math.max(1,126-2*y0);
        for(int y=0;y<h;y++){
            double lateral=(y+.5-h*.5)/k;
            int l=Math.clamp((int)Math.round(175+(s.edge(lateral)-s.kerf()*.5)*k),x0,x0+w-1);
            int r=Math.clamp((int)Math.round(175+(s.edge(lateral)+s.kerf()*.5)*k),l+1,x0+w);
            int row=b.row(lateral);
            int begin=-1,old=0;
            for(int px=0;px<=w;px++){
                int col=0;
                if(px<w){
                    int[] c=b.cells[row*b.w+b.col((x0+px+.5-175)/k)];
                    if(c.length>0)col=!PreviewBar.enabled?PreviewBar.STOCK:x0+px>=l&&x0+px<r?kerfColor:
                        ((x0+px<l)!=s.keepRear?0xff419384:0xff577587);
                }
                if(col!=old){
                    if(old!=0)g.fill(x0+begin,y+y0,x0+px,y+y0+1,old);
                    old=col;begin=px;
                }
            }
        }
        int jaw=(int)Math.round(x0+s.jawStart()*k);
        if(jaw>=x0&&jaw<x0+w)g.fill(jaw,y0-3,jaw+Math.max(2,(int)(12*k)),y0,s.grip().secure()?ACC:GOLD);
        for(int i=0;i<=b.length;i+=10){
            int x=(int)Math.round(x0+i*k);g.fill(x,y0,x+1,y0+(i%50==0?5:2),0xffcbdce2);
        }
        text(g,"俯视   "+b.size()+" mm",16,30,FG);
        String gap="轴向锯缝 "+Billet.fmt(s.kerf())+" mm";text(g,gap,332-font.width(gap),30,GOLD);
        text(g,"前段 "+fmt(Math.max(0,s.front())),16,85,s.keepRear?FG:ACC);
        String back="余料 "+fmt(s.rem())+" mm";text(g,back,332-font.width(back),85,s.keepRear?ACC:FG);
        centered(g,"夹持 "+fmt(s.grip().opening())+" mm",175,85,DIM);
    }
    @Override public void render(GuiGraphics g,int x,int y,float t){
        scale=Math.min(1.15f,Math.min((width-10f)/W,(height-10f)/H));
        ox=(width-(int)(W*scale))/2;oy=(height-(int)(H*scale))/2;
        mx=(int)((x-ox)/scale);my=(int)((y-oy)/scale);buttons.clear();
        var p=g.pose();p.pushPose();p.translate(ox,oy,0);p.scale(scale,scale,1);
        g.fill(0,0,W,H,BG);g.fill(0,0,W,2,GOLD);
        text(g,"HB 260   /   卧式带锯床",11,10,GOLD);
        text(g,s.status(),337-font.width(s.status()),10,s.emergency?0xffff7060:ACC);
        plan(g);
        field(g,11,STOP,"定长 mm",fmt(s.setpoint()));
        field(g,181,ANGLE,"斜切 °",fmt(s.angle*.1));
        key(g,11,127,76,VISE,1,s.clamped?"松夹  V":"夹紧  V",s.clamped);
        key(g,90,127,76,SPEED,1,SawCut.SPEEDS[s.speed]+" m/min",false);
        key(g,169,127,78,FEED,1,SawCut.FEEDS[s.feed]+" mm/s",false);
        key(g,250,127,89,WATER,1,s.water?"冷却开":"冷却关",s.water);
        key(g,11,151,58,START,1,"启动",s.run);
        key(g,72,151,46,PAUSE,1,"暂停",false);
        key(g,121,151,47,LIFT,1,"抬锯",s.raising);
        key(g,171,151,56,TAKE,1,s.pending()==0?(s.keepRear?"取后段":"取前段"):"取1 / "+s.pending(),s.pending()>0||s.done&&s.parked());
        key(g,230,151,45,UNLOAD,1,"全卸",false);
        key(g,278,151,61,ESTOP,1,s.emergency?"复位":"急停",false);
        double top=s.stock==null?SawCut.HOME:s.stock.height;
        double done=Math.clamp(1-s.height/top,0,1);
        if(s.done)done=1;
        g.fill(11,178,339,182,PANEL);g.fill(11,178,11+(int)(328*done),182,ACC);
        text(g,"锯架 "+fmt(s.height)+" mm    进度 "+(int)(100*done)+"%"+(s.stock!=null&&s.stock.round?"    绕轴 "+fmt(s.roll*.1)+"°":""),11,187,FG);
        text(g,"热量 "+s.heat+"%",263,187,s.heat>=50?GOLD:DIM);
        key(g,11,201,54,MODE,1,s.free?"自由送料":"快捷送料",s.free);
        key(g,68,201,36,PUSH,-1,"退料",false);
        key(g,107,201,36,PUSH,1,"进料",false);
        key(g,146,201,36,ALIGN,1,"靠尺",false);
        key(g,185,201,36,REVERSE,1,"调头",false);
        key(g,224,201,36,FLIP,1,"翻面",false);
        if(s.stock!=null&&s.stock.round)key(g,263,201,36,ROLL,0,edit==ROLL?value+"_":Billet.fmt(s.roll*.1)+"°",edit==ROLL);
        else key(g,263,201,36,QUARTER,1,"90°",false);
        key(g,302,201,37,GUIDE,1,"标线",s.guides);
        key(g,11,222,73,KEEP,1,s.keepRear?"留进料侧":"留出料侧",s.keepRear);
        key(g,87,222,55,DATUM,1,new String[]{"中心线","长边","短边"}[s.datum],s.datum!=0);
        key(g,145,222,76,DEPTH,0,edit==DEPTH?value+"_":s.depth==0?"全切 / 限深":"深 "+fmt(s.depth*.1),edit==DEPTH);
        key(g,224,222,54,BATCH,0,edit==BATCH?value+"_":"数量 "+s.batch,edit==BATCH);
        key(g,281,222,58,CYCLE,1,s.completed>0&&s.completed<s.batch?"继续批量":"批量启动",s.automatic);
        g.fill(11,245,339,310,0xff09171e);
        double est=s.valid()?s.estimate():Double.NaN;
        String actual=Double.isFinite(s.measured)?String.format(Locale.ROOT,"实测 %.3f   Δ %+.3f",s.measured,s.measured-s.setpoint()):"实测 —";
        text(g,"目标 "+fmt(s.setpoint())+"   预计 "+(Double.isFinite(est)?Billet.fmt(est):"—")+"   "+actual,16,251,FG);
        if(s.stock!=null){
            String problem=Roller.check(drive,s,true);
            String info="支撑  进 "+Roller.available(drive,false)+"   出 "+Roller.available(drive,true)+"    钳口 "+fmt(s.opening)+"   锯底 "+fmt(s.limit);
            text(g,problem==null?info:problem,16,266,problem==null?ACC:GOLD);
            if(s.angle!=0){
                double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;
                for(int j=0;j<s.stock.h;j++){
                    double end=SawSection.datum(s.stock,j,s.keepRear);if(!Double.isFinite(end))continue;
                    double cut=s.front()+s.stock.y(j)*Math.tan(s.radians());
                    double len=s.keepRear?end-cut-s.kerf():cut-end;
                    lo=Math.min(lo,len);hi=Math.max(hi,len);
                }
                text(g,"斜切   长边 "+fmt(hi)+"   短边 "+fmt(lo)+"    逐刀确认",16,281,FG);
            }else{
                var f=Batch.forecast(s);
                String summary=s.completed==s.batch?"完成 "+s.completed+" 件    累计 "+s.batchCuts+" 刀    损耗 "+(2*s.batchCuts)+" mm    余 "+fmt(s.span()):
                    "批量 "+s.completed+"/"+s.batch+"   预计再出 "+f.count()+"   总损耗 "+(2*(s.batchCuts+f.cuts()))+"   余 "+fmt(f.left());
                text(g,summary,16,281,FG);
            }
            text(g,"出料 "+s.pending()+" / "+drive.slots()+"    连续接触 "+fmt(s.grip().contact())+" mm",16,296,DIM);
        }
        text(g,warning.isEmpty()?s.note:warning,11,317,warning.isEmpty()&&!s.emergency?ACC:GOLD);
        text(g,edit!=null?"输入数值后按 Enter 确认，Esc 取消":"滚轮调节   Ctrl 微调   Shift 粗调   空格启停   R 抬锯   X 急停",11,337,DIM);
        PreviewBar.draw(g,font,W,H,mx,my,"锯缝 · 绿色出料 / 蓝灰余料");
        p.popPose();
    }
    Button hit(double x,double y){
        double a=(x-ox)/scale,b=(y-oy)/scale;
        for(var k:buttons)if(a>=k.x&&a<k.x+k.w&&b>=k.y&&b<k.y+18)return k;
        return null;
    }
    boolean commit(){
        if(edit==null)return true;
        try{
            double n=Double.parseDouble(value);
            if(!Double.isFinite(n)||switch(edit){
                case STOP->n<3||n>s.maxStop()*.1;
                case ROLL->Math.abs(n)>360;
                case DEPTH->n<0||n>80;
                case BATCH->n<1||n>64||n!=Math.rint(n);
                default->Math.abs(n)>45;
            })throw new NumberFormatException();
            send(drive,edit,(int)Math.round(n*(edit==BATCH?1:10)));edit=null;warning="";return true;
        }catch(NumberFormatException ex){
            warning=switch(edit){case ROLL->"绕轴角 -360 至 360°";case ANGLE->"角度范围 -45 至 45°";case BATCH->"件数 1 至 64";case DEPTH->"深度 0 至 80 mm，0 表示全切";default->"定长 3 至 "+fmt(s.maxStop()*.1)+" mm";};return false;
        }
    }
    @Override public boolean mouseClicked(double x,double y,int b){
        if(b==0&&PreviewBar.click((x-ox)/scale,(y-oy)/scale,H))return true;
        Button k=hit(x,y);if(k==null)return false;
        if(k.step==0){edit=k.key;value=warning="";return true;}
        if(k.key==ESTOP||k.key==PAUSE){edit=null;warning="";}
        if(commit())adjust(drive,k.key,k.step);return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double sx,double sy){
        var k=hit(x,y);if(k==null||edit!=null||sy==0)return false;
        if(!EnumSet.of(ANGLE,STOP,FEED,SPEED,VISE,PUSH,DEPTH,BATCH,ROLL).contains(k.key))return false;
        adjust(drive,k.key==VISE?JAW:k.key,sy>0?1:-1);return true;
    }
    @Override public boolean charTyped(char c,int mods){
        if(edit==null)return false;
        if(value.length()<7&&("0123456789".indexOf(c)>=0||c=='-'&&value.isEmpty()||c=='.'&&!value.contains(".")))value+=c;
        return true;
    }
    @Override public boolean keyPressed(int k,int scan,int mods){
        if(k==80){PreviewBar.toggle();return true;}
        if(k==88){edit=null;warning="";send(drive,ESTOP,1);return true;}
        if(edit!=null){
            if(k==256){edit=null;warning="";}
            if(k==259&&!value.isEmpty())value=value.substring(0,value.length()-1);
            if(k==257||k==335)commit();
            return true;
        }
        if(k==86)send(drive,VISE,1);
        else if(k==32)send(drive,s.run?PAUSE:START,1);
        else if(k==82)send(drive,LIFT,1);
        else return super.keyPressed(k,scan,mods);
        return true;
    }
}
