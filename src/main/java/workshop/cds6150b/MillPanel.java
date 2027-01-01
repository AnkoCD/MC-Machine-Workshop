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
import static workshop.cds6150b.Milling.Key.*;
import static workshop.cds6150b.Panel.*;
import workshop.cds6150b.Milling.Key;
import java.util.*;

@EventBusSubscriber(modid=Lathe.ID,value=Dist.CLIENT)
final class MillPanel extends Screen {
    final MotionPlan motion=new MotionPlan();
    static Mill.Drive active;static Key focus;static long quiet;
    static final int W=416,H=271;
    static final int[] steps={10,50,100,250,500,1000,2500,5000,10000};
    static final String[] names={"X 纵向","Y 横向","Z 升降","Q 主轴","电源","启停","停车","急停 / 复位","主轴转速","进给速度","旋向","冷却","换刀","换夹具","翻面","归位","取件",
        "锁 X","锁 Y","锁 Z","锁 Q","铣头角度","X 机动","快速移动","停止进给","定点 X","Y 机动","Z 机动","定点 Q","双槽示范","清零","切屑","旋转刀具 · 勿触碰","转速手柄","进给手柄","润滑"};
    final Mill.Drive drive;final Milling s;
    int ox,oy,mx,my,selected,step=5,drag=-1;double angle,rest;
    float scale;boolean mini,typing;String input="";
    record Button(int x,int y,int w,Key k,int val){}
    final List<Button> keys=new ArrayList<>();
    MillPanel(Mill.Drive d){super(Component.literal("X5032"));drive=d;s=d.s;}
    static void send(Mill.Drive d,Key key,int val){PacketDistributor.sendToServer(new Mill.Move(d.getBlockPos(),key.ordinal(),val));}
    static Key pick(Mill.Drive d){
        var p=Minecraft.getInstance().player;
        return Rig.pick(d,p.getEyePosition(),p.getLookAngle(),p.blockInteractionRange());
    }
    static Mill.Drive target(){
        var mc=Minecraft.getInstance();
        if(mc.screen!=null||mc.player==null||mc.level==null||mc.player.isSpectator()||!mc.player.getMainHandItem().isEmpty())return null;
        if(mc.hitResult instanceof BlockHitResult h&&h.getType()==HitResult.Type.BLOCK)return Mill.find(mc.level,h.getBlockPos());
        return null;
    }
    static String fmt(double x){return String.format(Locale.ROOT,"%.3f",x).replaceFirst("0$","");}
    static String hint(Milling s,Key k){
        if(k==null)return "X5032  ·  瞄准手轮或手柄  /  潜行右键面板";
        if(k.ordinal()<4)return names[k.ordinal()]+"  "+fmt(s.p[k.ordinal()])+" mm   滚轮调节";
        if(k==STEP_A)return "分度头  A "+fmt(s.head.angle)+"°   "+s.head.get(DIVIDE)+" 等分 · 右键 / 滚轮";
        if(k==HEAD)return "分度头 · 右键换回 V 形支承";
        return names[k.ordinal()]+switch(k){
            case RPM->"  "+Milling.RPM[s.rpm]+" rpm";
            case RATE->"  "+Milling.FEEDS[s.rate]+" mm/min";
            case TILT->"  "+s.tilt+"°";
            case TOOL->"  "+Milling.TOOLS[s.tool];
            case VISE,UNLOAD->"  "+Milling.FIX[s.fixture];
            case FEED,GY,GZ->"  右键接合 / 回中，滚轮换向";
            default->"";
        };
    }
    @SubscribeEvent public static void tickHover(ClientTickEvent.Post e){
        active=target();if(active==null){focus=null;return;}
        var p=Minecraft.getInstance().player;var k=pick(active);
        if(System.nanoTime()>quiet&&(focus!=k||p.tickCount%10==0))
            Body.tell(p,p.isShiftKeyDown()?"潜行右键 · 铣床面板":hint(active.s,k));
        focus=k;
    }
    static void use(Mill.Drive d,boolean sneak){
        if(sneak)Minecraft.getInstance().setScreen(new MillPanel(d));
        else act(d,pick(d),1,false);
    }
    static boolean act(Mill.Drive d,Key k,int dir,boolean scroll){
        if(k==null)return false;
        if(scroll&&k.ordinal()>=4&&switch(k){case RPM,RATE,TILT,TOOL,VISE,STEP_A,FEED,GY,GZ,FAST->false;default->true;})return false;
        if(k==RPM&&!d.s.shift||k==RATE&&!d.s.select){
            Body.tell(Minecraft.getInstance().player,"先拉出对应的变速手柄，再转盘选档并推回");quiet=System.nanoTime()+1400000000;return true;
        }
        int v=dir;
        if(k.ordinal()<4)v*=hasShiftDown()?10:hasControlDown()?5000:1000;
        if(k==GY||k==GZ){v*=k==GY?2:3;k=FEED;}
        send(d,k,v);quiet=System.nanoTime()+800000000;return true;
    }
    @SubscribeEvent public static void wheel(InputEvent.MouseScrollingEvent e){
        var d=target();if(d!=null&&e.getScrollDeltaY()!=0&&act(d,pick(d),e.getScrollDeltaY()>0?1:-1,true))e.setCanceled(true);
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void tick(){
        if(drive.isRemoved()||minecraft.player==null||!drive.getBlockPos().closerToCenterThan(minecraft.player.position(),7))onClose();
    }
    void text(GuiGraphics g,String str,int x,int y,int color){g.drawString(font,str,x,y,color,false);}
    void key(GuiGraphics g,int x,int y,int w,String title,Key k,int v,boolean on){
        keys.add(new Button(x,y,w,k,v));
        boolean hover=mx>=x&&mx<x+w&&my>=y&&my<y+16;
        g.fill(x,y,x+w,y+16,hover?0xff406478:k==ESTOP?0xffa13a34:on?ACTIVE:PANEL);
        text(g,title,x+(w-font.width(title))/2,y+4,on?0xffffffff:FG);
    }
    boolean dividing;
    int tab;
    Key editing;
    static final Key[][] fields={{SLOT_X,SLOT_L,SLOT_W,SLOT_D,SLOT_N},{HOLE_X,HOLE_Y,HOLE_N},
        {HEX_X,HEX_L,FLATS},{GEAR_X,GEAR_L,TEETH}};
    static final Key[] jobs={SLOTS,HOLES,HEX,GEAR};
    void openHead(){
        if(!s.shaft())return;
        dividing=!dividing;mini=false;drag=-1;
        if(dividing&&!s.head.mounted())send(drive,HEAD,1);
    }
    void field(GuiGraphics g,int x,int y,int width,Key k){
        String value=IndexHead.count(k)?""+s.head.get(k):Billet.fmt(s.head.mm(k));
        key(g,x,y,width,IndexHead.name(k)+" "+(typing&&editing==k?input+"_":value),null,20+k.ordinal(),typing&&editing==k);
    }
    void indexPage(GuiGraphics g){
        IndexHead a=s.head;Billet b=s.stock;
        key(g,8,26,94,"返回 I",null,8,false);
        key(g,106,26,98,a.mounted()?"换回 V 形支承":"安装分度头",HEAD,1,a.mounted());
        field(g,214,26,94,ANGLE);field(g,311,26,97,DIVIDE);
        key(g,214,45,94,"−  "+fmt(360./a.get(DIVIDE))+"°",STEP_A,-1,false);
        key(g,311,45,97,"+  "+fmt(360./a.get(DIVIDE))+"°",STEP_A,1,false);
        for(int i=0;i<4;i++)key(g,214+i*49,68,47,IndexHead.JOB[i+1],null,10+i,tab==i);
        for(int i=0;i<fields[tab].length;i++)field(g,214+i%2*98,89+i/2*19,96,fields[tab][i]);
        double x=a.mm(fields[tab][0]),diam=a.diameter(x);
        if(tab==3)text(g,"模数  "+fmt(diam/(a.get(TEETH)+2)),313,112,GOLD);
        if(tab==2)text(g,"最大  "+fmt(diam*Math.sqrt(3)/2),313,112,GOLD);
        if(tab==1)text(g,"Ø12  贯通",313,112,GOLD);
        text(g,s.run&&a.mode!=0?"第 "+(a.pass+1)+" / "+a.total+" 刀   A "+fmt(a.angle)+"°":
            switch(tab){case 0->"含圆头总长 · 槽宽 2–24";case 1->a.get(HOLE_Y)==0?"中心通孔 · 半周等分":"偏心通孔 · 整周等分";case 2->"六次分度 · 60° / 面";default->"20° 直齿 · 8–48 齿";},215,150,DIM);
        key(g,214,166,194,"加工  /  "+IndexHead.name(jobs[tab]),jobs[tab],1,a.mode==tab+1);
        key(g,214,186,62,"停车",STOP,1,false);
        key(g,279,186,62,"归位",HOME,1,false);
        key(g,344,186,64,s.estop?"复位":"急停",ESTOP,1,s.estop);
        key(g,214,206,94,"取件",UNLOAD,1,false);
        key(g,311,206,97,s.power?"已通电":"电源",POWER,1,s.power);
        g.fill(8,46,204,222,0xff08161e);
        text(g,"X "+fmt(x)+"    Ø "+fmt(diam),16,53,DIM);
        int cx=106,cy=137;
        for(int i=0;i<72;i++){
            double u=i*Math.PI/36;
            int r=i%6==0?72:70;
            int px=cx+(int)Math.round(Math.sin(u)*r),py=cy-(int)Math.round(Math.cos(u)*r);
            g.fill(px,py,px+1,py+2,i%6==0?GOLD:0xff50717c);
        }
        g.fill(cx-68,cy,cx+69,cy+1,0xff23404b);g.fill(cx,cy-68,cx+1,cy+69,0xff23404b);
        if(PreviewBar.enabled)motion.indexed(s,jobs[tab],x);
        double scale=125/Math.max(1,diam);
        for(int i=-63;i<63;i++){
            int[] spans=s.section(x,(i+.5)/scale);
            for(int k=0;k<spans.length;k+=2){
                int y1=cy-(int)Math.round((spans[k+1]*.001-b.height*.5)*scale);
                int y2=cy-(int)Math.round((spans[k]*.001-b.height*.5)*scale);
                if(y2>y1)g.fill(cx+i,y1,cx+i+1,y2,ACC);
            }
            if(PreviewBar.enabled&&motion.milled!=null){
                final int col=cx+i;
                ProcessPlan.removed(spans,motion.milled.section(0,(i+.5)/scale),(lo,hi)->{
                    int top=cy-(int)Math.round((hi*.001-b.height*.5)*scale);
                    g.fill(col,top,col+1,Math.max(top+1,cy-(int)Math.round((lo*.001-b.height*.5)*scale)),PreviewBar.GOLD);
                });
            }
        }
        int divisions=switch(tab){case 0->a.get(SLOT_N);case 1->a.get(HOLE_N);case 2->6;default->a.get(TEETH);};
        if(PreviewBar.enabled)for(int j=0;j<divisions;j++){
            double u=Math.toRadians(a.span(tab==1)*j/divisions+(a.mode==0?0:a.origin-a.angle));
            int px=cx+(int)Math.round(Math.sin(u)*66),py=cy-(int)Math.round(Math.cos(u)*66);
            g.fill(px-1,py-1,px+2,py+2,j==0?GOLD:0xfff2f5f5);
        }
        text(g,"A "+fmt(a.angle)+"°",14,208,GOLD);
        text(g,"端面  /  mm",139,208,DIM);
        String prompt=typing?IndexHead.name(editing)+"  "+input+"_   Enter 确认  ·  Esc 取消":
            s.note.isEmpty()?"点数值输入 · Enter 确认 · 按 I 返回手轮":s.note;
        text(g,prompt,9,232,typing||s.estop?GOLD:DIM);
    }
    // Cache the projected height grid until a new packet changes the workpiece or angle.
    Billet projected,lastPlan;
    int projectionRev;
    final boolean[][] pending=new boolean[108][196];
    int profileTab;
    void predict(){
        profileTab=s.head.mode-1;
        if(s.head.mounted()&&profileTab<0&&!typing&&s.feed==0){
            if(mx>=344&&mx<408&&my>=159&&my<175)profileTab=0;
            if(mx>=214&&mx<308&&my>=178&&my<194)profileTab=1;
        }
        if(profileTab>=0){
            motion.indexed(s,jobs[profileTab],s.head.mm(fields[profileTab][0]));
            return;
        }
        int a=selected;
        double delta=steps[step]*.001;
        Key example=null;
        if(typing)delta=MotionPlan.number(input)-s.p[a];
        else if(s.feed!=0){
            a=Math.abs(s.feed)-1;
            delta=s.bounded?s.goal-s.p[a]:Math.signum(s.feed)*delta;
        }else if(my>=218&&my<234&&mx>=10&&mx<410){
            int x=(mx-10)%100;
            if(x>=23&&x<45||x>=48&&x<70){a=(mx-10)/100;if(x<45)delta=-delta;}
        }else if(my>=121&&my<137&&(mx>=214&&mx<276||mx>=344&&mx<408)){
            if(mx<276)delta=-delta;
        }else if(!s.head.mounted()&&mx>=344&&mx<408&&my>=159&&my<175)example=DEMO;
        else if(!s.head.mounted()&&s.shaft()&&mx>=214&&mx<308&&my>=178&&my<194)example=CROSS;
        else if(!s.head.mounted()&&!s.run&&s.p[2]<=-30&&s.p[3]==0&&s.tilt==0)example=DEMO;
        motion.mill(s,a,delta,example);
    }
    double displayedAngle;
    final double[][] map=new double[108][196];
    void graph(GuiGraphics g){
        g.fill(8,26,208,138,0xff07151e);
        for(int i=0;i<10;i++)g.fill(12+20*i,27,13+20*i,138,0xff1a343e);
        for(int i=0;i<6;i++)g.fill(9,32+20*i,208,33+20*i,0xff1a343e);
        var b=s.stock;
        if(PreviewBar.enabled)predict();
        Milling trial=PreviewBar.enabled&&profileTab<0?motion.milled:null;
        Billet next=trial==null?null:trial.stock;
        if(b==null){text(g,"手持铁锭或工件装夹",56,77,DIM);return;}
        double scale=Math.min(192/b.length,104/b.width);
        int x=108+(int)Math.round(s.cx()*scale),y=82+(int)Math.round(s.p[1]*scale);
        int halfX=(int)Math.ceil(b.length*.5*scale),halfY=(int)Math.ceil(b.width*.5*scale);
        if(projected!=b||projectionRev!=b.version||displayedAngle!=s.head.angle||lastPlan!=next){
            lastPlan=next;projectionRev=b.version;
            projected=b;displayedAngle=s.head.angle;
            for(int row=-halfY;row<halfY;row++)for(int i=-halfX;i<halfX;i++){
                double xx=(i+.5)/scale,yy=(row+.5)/scale;
                var now=s.section(xx,yy);
                map[row+halfY][i+halfX]=Billet.top(now)*.001;
                pending[row+halfY][i+halfX]=trial!=null&&now.length!=0&&!java.util.Arrays.equals(now,trial.section(xx,yy));
            }
        }
        int[] turned=b.round&&b.profile!=null?b.profile.getIntArray("Outer"):new int[0];
        for(int j=-halfY;j<halfY;j++){
            double py=(j+.5)/scale;
            int prev=0,a=-halfX;
            for(int i=-halfX;i<=halfX;i++){
                int k=i==halfX?0:(int)Math.ceil(map[j+halfY][i+halfX]*30/b.height);
                if(k>0&&turned.length>0){
                    double px=(i+.5)/scale;
                    int ix=Math.clamp((int)Math.round((px+b.length*.5)/Cut.DZ),0,turned.length-1);
                    double r=turned[ix]*.001;
                    double nominal=b.height*.5+Math.sqrt(Math.max(0,r*r-py*py));
                    if(map[j+halfY][i+halfX]<nominal-1)k=31;
                }
                if(i<halfX&&pending[j+halfY][i+halfX])k=32;
                if(k==prev)continue;
                if(prev>0)g.fill(108+a,82+j,108+i,83+j,prev==32?PreviewBar.GOLD:prev==31?PreviewBar.MINT:prev==30?0xffa0b6c2:0xff134a52+0x020404*prev);
                a=i;prev=k;
            }
        }
        if(PreviewBar.enabled&&profileTab>=0&&motion.milled!=null){
            // The end profile for the selected cut, even on the handwheel page.
            double at=s.head.mm(fields[profileTab][0]);
            int px=108+(int)Math.round(at*scale);
            g.fill(px,29,px+1,136,PreviewBar.GOLD);
            g.fill(8,142,208,178,0xff07151e);
            double k=32/Math.max(b.width,b.height);
            for(int i=-16;i<16;i++){
                double y0=(i+.5)/k;
                int[] now=s.section(at,y0),after=motion.milled.section(0,y0);
                final int col=33+i;
                for(int j=0;j<now.length;j+=2){
                    int top=160+(int)Math.round((b.height*.5-now[j+1]*.001)*k);
                    g.fill(col,top,col+1,Math.max(top+1,160+(int)Math.round((b.height*.5-now[j]*.001)*k)),ACC);
                }
                ProcessPlan.removed(now,after,(lo,hi)->{
                    int top=160+(int)Math.round((b.height*.5-hi*.001)*k);
                    g.fill(col,top,col+1,Math.max(top+1,160+(int)Math.round((b.height*.5-lo*.001)*k)),PreviewBar.GOLD);
                });
            }
            text(g,IndexHead.name(jobs[profileTab])+"  X "+fmt(at),57,149,FG);
            text(g,"按 I 查看分度端面",57,164,DIM);
            return;
        }
        boolean hover=Math.abs(mx-108)<halfX&&Math.abs(my-82)<halfY;
        int slice=hover?my:Math.clamp(y,82-halfY,81+halfY);
        g.fill(12,slice,204,slice+1,0x99ffffff);
        g.fill(8,142,208,178,0xff07151e);
        for(int i=-halfX;i<halfX;i++){
            int[] spans=s.section((i+.5)/scale,(slice-82)/scale);
            for(int k=0;k<spans.length;k+=2){
                int lo=176-(int)Math.round(spans[k]*32./b.zMax),hi=176-(int)Math.round(spans[k+1]*32./b.zMax);
                g.fill(i+108,hi,i+109,Math.max(hi+1,lo),ACC);
            }
            if(trial!=null){
                final int col=108+i;
                ProcessPlan.removed(spans,trial.section((i+.5)/scale,(slice-82)/scale),(lo,hi)->{
                    int top=176-(int)Math.round(hi*32./b.zMax);
                    g.fill(col,top,col+1,Math.max(top+1,176-(int)Math.round(lo*32./b.zMax)),PreviewBar.GOLD);
                });
            }
        }
        if(x>=12&&x<204&&y>=30&&y<134){
            for(int i=0;i<72;i++){
                int u=x+(int)(scale*s.rad()*Math.cos(i*Math.PI/36)),v=y+(int)(scale*s.rad()*Math.sin(i*Math.PI/36));
                if(u>=8&&u<207&&v>=26&&v<137)g.fill(u,v,u+2,v+2,GOLD);
            }
            g.fill(x-3,y,x+4,y+1,GOLD);g.fill(x,y-3,x+1,y+4,GOLD);
        }
        double u=(mx-108)/scale,v=(my-82)/scale;
        String line=hover?"X "+fmt(u)+" Y "+fmt(v)+"  顶高 "+fmt(s.high(u,v)):
            "切深 "+fmt(s.depth())+"   "+(s.shaft()?s.high(s.cx(),s.p[1])==0?"无材料":"接触深度 "+fmt(s.zeroDepth()):"刀心 X "+fmt(s.cx()));
        text(g,line,10,181,GOLD);
    }
    void controls(GuiGraphics g){
        int x=214;
        key(g,x,26,62,s.power?"已通电":"电源",POWER,1,s.power);
        key(g,279,26,62,s.run?"停车":"启动",START,1,s.run);
        key(g,344,26,64,s.estop?"复位":"急停",ESTOP,1,s.estop);
        key(g,x,45,62,s.reverse?"反转":"正转",REVERSE,1,false);
        key(g,279,45,62,Milling.RPM[s.rpm]+" rpm",RPM,1,s.shift);
        key(g,344,45,64,"冷却",COOLANT,1,s.wet);
        key(g,x,64,94,s.missing>=0?"缺刀":s.head.mode==4?"成形齿刀":s.head.mode==1?"键槽 Ø"+Billet.fmt(s.rad()*2):Milling.TOOLS[s.tool],TOOL,1,false);
        if(s.shaft())key(g,311,64,97,s.head.mounted()?"A "+fmt(s.head.angle)+"°  I":"分度头  I",null,8,s.head.mounted());
        else key(g,311,64,97,Milling.FIX[s.fixture],VISE,1,false);
        key(g,x,83,62,"倾角 "+s.tilt+"°",TILT,1,s.tilt!=0);
        key(g,279,83,62,"翻面",FLIP,1,false);
        key(g,344,83,64,"退刀归位",HOME,1,false);
        key(g,x,102,94,"f "+fmt(s.speed(selected)),RATE,1,s.select);
        key(g,311,102,97,"步长 "+fmt(steps[step]*.001),null,5,false);
        key(g,x,121,62,"进给 −",FEED,-1-selected,s.feed==-1-selected);
        key(g,279,121,62,"回中",BRAKE,1,false);
        key(g,344,121,64,"进给 +",FEED,1+selected,s.feed==1+selected);
        key(g,x,140,62,"快移 −",FAST,-1-selected,false);
        key(g,279,140,62,"定点 G",null,6,false);
        key(g,344,140,64,"快移 +",FAST,1+selected,false);
        key(g,x,159,62,"切屑",CHIPS,1,s.show);
        key(g,279,159,62,"取件",UNLOAD,1,false);
        key(g,344,159,64,s.shaft()?"键槽 K":"双槽示范",DEMO,1,s.demo!=0);
        if(s.shaft()){
            key(g,214,178,94,"钻横孔 H",CROSS,1,s.demo>=21);
            key(g,311,178,47,s.shift?"推回":"转速柄",SHIFT,1,s.shift);
            key(g,361,178,47,s.select?"推回":"进给柄",SELECT,1,s.select);
        }
        else{
        key(g,x,178,94,"转速柄 "+(s.shift?"推回":"拉出"),SHIFT,1,s.shift);
        key(g,311,178,97,"进给柄 "+(s.select?"推回":"拉出"),SELECT,1,s.select);
        }
    }
    @Override public void render(GuiGraphics g,int x,int y,float tick){
        keys.clear();int h=mini?54:H;scale=Math.min(1,Math.min((width-6f)/W,(height-6f)/h));
        ox=(int)(width-W*scale)/2;oy=mini?height-58:(int)(height-h*scale)/2;
        mx=px(x);my=py(y);
        var p=g.pose();p.pushPose();p.translate(ox,oy,0);p.scale(scale,scale,1);
        g.fill(0,0,W,h,BG);g.fill(0,0,W,2,ACC);
        text(g,"X5032",9,9,ACC);text(g,s.estop?"急停":s.run?"运转":"停止",59,9,s.estop?GOLD:FG);
        text(g,s.stock==null?"空夹具":s.stock.size()+" mm",100,9,DIM);
        text(g,"负载",222,9,DIM);g.fill(253,10,303,16,PANEL);g.fill(253,10,253+(int)(s.heat/2),16,s.heat>=60?0xffef5245:GOLD);
        key(g,330,5,78,mini?"展开 TAB":"实景 TAB",null,7,false);
        if(!s.shaft()&&dividing){typing=dividing=false;editing=null;}
        if(dividing&&!mini){
            indexPage(g);PreviewBar.draw(g,font,W,H,mx,my,motion.note);
            p.popPose();return;
        }
        if(!mini){graph(g);controls(g);}
        int row=mini?25:198;
        for(int i=0;i<4;i++){
            int u=i*100+10;
            key(g,u,row,76,"XYZQ".charAt(i)+" "+fmt(s.p[i]-s.zero[i]),null,i,i==selected);
            key(g,u+78,row,19,s.locked(i)?"锁":"开",Key.values()[LOCK_X.ordinal()+i],1,s.locked(i));
            if(!mini){
                double t=s.p[i]*Math.PI*2/Milling.TURN[i];
                for(int j=0;j<28;j++){
                    double a=Math.PI*j/14;
                    int q=u+10+(int)(9*Math.cos(a)),r=row+29+(int)(9*Math.sin(a));g.fill(q,r,q+1,r+1,DIM);
                }
                for(int j=0;j<8;j++){
                    int q=u+10+(int)(j*Math.cos(t)),r=row+29+(int)(j*Math.sin(t));g.fill(q,r,q+2,r+2,GOLD);
                }
                key(g,u+23,row+20,22,"−",Key.values()[i],-steps[step],false);
                key(g,u+48,row+20,22,"+",Key.values()[i],steps[step],false);
                key(g,u+73,row+20,24,"零",ZERO,i,false);
            }
        }
        String msg=s.repair?(s.missing>=0?"急停 · 手持 "+Milling.TOOLS[s.missing]+" 右键补装":s.stock==null?"重新装料":"按急停复位"):s.heat>15?"过载！回中，退刀降温":s.note;
        if(typing)msg="绝对定点 "+"XYZQ".charAt(selected)+"   "+input+"_ mm   Enter 执行";
        if(!mini)text(g,msg.isEmpty()?"滚轮进给 · 右键反选 · G 定点 · 空格启停":msg,9,237,s.estop||typing||s.heat>0?GOLD:DIM);
        if(!mini)PreviewBar.draw(g,font,W,H,mx,my,motion.note);
        p.popPose();
    }
    int px(double x){return (int)((x-ox)/scale);}
    int py(double y){return (int)((y-oy)/scale);}
    void jog(int axis,int v){selected=axis;send(drive,Key.values()[axis],v);}
    @Override public boolean mouseClicked(double x,double y,int b){
        if(!mini&&b==0&&PreviewBar.click((x-ox)/scale,(y-oy)/scale,H))return true;
        if(typing)return true;
        int a=px(x),c=py(y);
        for(Button k:keys)if(a>=k.x&&a<k.x+k.w&&c>=k.y&&c<k.y+16){
            if(k.k==null){
                if(k.val<4)selected=k.val;
                if(k.val==5)step=Math.floorMod(step+(b==1?-1:1),steps.length);
                if(k.val==6){editing=null;typing=true;input="";}
                if(k.val==7)mini=!mini;
                if(k.val==8)openHead();
                if(k.val>=10&&k.val<14)tab=k.val-10;
                if(k.val>=20){editing=Key.values()[k.val-20];typing=true;input="";}
            }else if(k.k.ordinal()<4)jog(k.k.ordinal(),k.val);
            else send(drive,k.k,b==1&&switch(k.k){case RPM,RATE,TOOL,VISE,TILT->true;default->false;}?-k.val:k.val);
            return true;
        }
        if(!dividing&&!mini&&c>=216&&c<236&&a>=10&&a<410&&(a-10)%100<22){
            drag=selected=(a-10)/100;rest=0;angle=Math.atan2(c-227,a-20-drag*100);return true;
        }
        return false;
    }
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){
        if(drag<0)return false;
        double now=Math.atan2(py(y)-227,px(x)-20-drag*100);
        rest+=Math.IEEEremainder(now-angle,Math.PI*2)*Milling.TURN[drag]*1000/(Math.PI*2);angle=now;
        int v=(int)rest;rest-=v;if(v!=0)jog(drag,v);return true;
    }
    @Override public boolean mouseReleased(double x,double y,int b){drag=-1;return true;}
    @Override public boolean mouseScrolled(double x,double y,double sx,double sy){
        if(typing)return true;
        if(dividing&&!mini){send(drive,STEP_A,sy<0?-1:1);return true;}
        int i=!mini&&py(y)>=198&&px(x)>=10&&px(x)<410?(px(x)-10)/100:selected;
        jog(i,(sy<0?-1:1)*(hasShiftDown()?10:steps[step]));return true;
    }
    @Override public boolean charTyped(char c,int mods){
        if(!typing)return false;
        if(input.length()<9&&(Character.isDigit(c)||c=='-'&&input.isEmpty()||c=='.'&&!input.contains(".")))input+=c;
        return true;
    }
    @Override public boolean keyPressed(int k,int scan,int mods){
        if(k==80){PreviewBar.toggle();return true;}
        if(typing){
            if(k==256){typing=false;editing=null;}
            if(k==259&&!input.isEmpty())input=input.substring(0,input.length()-1);
            if(k==257||k==335)try{
                double v=Double.parseDouble(input);
                if(editing!=null){
                    boolean integral=IndexHead.count(editing);
                    if(integral&&Math.rint(v)!=v)return true;
                    if(editing==ANGLE)v%=360;
                    if(Math.abs(v)<=1000){
                        send(drive,editing,(int)Math.round(v*(integral?1:1000)));editing=null;typing=false;
                    }
                }else if(Math.abs(v)<=1000){send(drive,Key.values()[GX.ordinal()+selected],(int)Math.round(v*1000));typing=false;}
            }catch(NumberFormatException ignored){}
            return true;
        }
        if(k==73&&s.shaft()){openHead();return true;}
        if(dividing&&!mini){
            if(k==258)mini=true;
            else if(k==263||k==262)send(drive,STEP_A,k==263?-1:1);
            else if(k==32)send(drive,STOP,1);
            else if(k==75||k==72){tab=k==75?0:1;send(drive,jobs[tab],1);}
            else return super.keyPressed(k,scan,mods);
            return true;
        }
        int i="ADWSQERF".indexOf(k);
        if(i>=0)jog(i/2,(i%2==0?-1:1)*(hasShiftDown()?10:steps[step]));
        else if(k==75&&s.shaft())send(drive,DEMO,1);
        else if(k==72&&s.shaft())send(drive,CROSS,1);
        else if(k==71){editing=null;typing=true;input="";}
        else if(k==258)mini=!mini;
        else if(k==32)send(drive,START,1);
        else return super.keyPressed(k,scan,mods);
        return true;
    }
}
