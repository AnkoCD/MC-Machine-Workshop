package workshop.cds6150b;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;
import static workshop.cds6150b.Cut.Act.*;

final class Panel extends Screen {
    final MotionPlan motion=new MotionPlan();
    static final int W=454,H=280, BG=0xff10202a,PANEL=0xff1c323e,FG=0xffe6f2f5,
        DIM=0xff9eb9c9,ACC=0xff67e0c2,GOLD=0xffffc16a,ACTIVE=0xff186756;
    final Lathe.Motor motor;
    final Cut s;
    final List<Key> keys=new ArrayList<>();
    final int[] steps={10,50,100,250,500,1000,5000,10000};
    int step=5,selected,drag=-1,mouseX,mouseY;
    boolean mini,typing;
    String input="";
    double last,rest;
    float scale;
    int ox,oy;
    record Key(int x,int y,int w,Cut.Act act,int v){}
    Panel(Lathe.Motor m){
        super(Component.literal("CDS6150B"));motor=m;s=m.sim;
    }
    static void open(Lathe.Motor m){Minecraft.getInstance().setScreen(new Panel(m));}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void tick(){
        if(motor.isRemoved()||minecraft.player==null||!motor.getBlockPos().closerToCenterThan(minecraft.player.position(),7))onClose();
    }
    void send(Cut.Act a,int v){PacketDistributor.sendToServer(new Control(motor.getBlockPos(),a.ordinal(),v));}
    void move(int i,int v){selected=i;if(v!=0)send(Cut.Act.values()[i],v);}
    String fmt(double d){return String.format(Locale.ROOT,"%.2f",d);}
    int px(double x){return (int)((x-ox)/scale);}
    int py(double y){return (int)((y-oy)/scale);}
    void text(GuiGraphics g,String t,int x,int y,int color){g.drawString(font,t,x,y,color,false);}
    void center(GuiGraphics g,String t,int x,int y,int color){text(g,t,x-font.width(t)/2,y,color);}
    void key(GuiGraphics g,int x,int y,int w,String label,Cut.Act act,int v,boolean active){
        keys.add(new Key(x,y,w,act,v));
        boolean over=mouseX>=x&&mouseX<x+w&&mouseY>=y&&mouseY<y+16;
        g.fill(x,y,x+w,y+16,over?0xff416073:act==ESTOP?0xffa33838:active?ACTIVE:PANEL);
        center(g,label,x+w/2,y+4,active?0xffffffff:FG);
    }
    void predict(){
        int a=s.drill?3:selected;
        double delta=(a==3?1:-1)*steps[step]*.001;
        boolean demo=s.demo!=0;
        if(typing&&s.demo==0){
            a=selected;
            double goal=MotionPlan.number(input);
            delta=a==0?goal-s.tip():a==1?goal*.5-s.radius():goal-s.axis(a);
        }else if(s.feed!=0){
            a=Math.abs(s.feed)-1;
            delta=s.bounded?s.target-s.axis(a):Math.signum(s.feed)*steps[step]*.001;
        }else if(mouseY>=191&&mouseY<207&&mouseX>=10&&mouseX<274){
            int x=(mouseX-10)%66;
            if(x>=1&&x<19||x>=42&&x<60){a=(mouseX-10)/66;delta=(x<19?-1:1)*steps[step]*.001;}
        }else if(mouseY>=140&&mouseY<156&&(mouseX>=280&&mouseX<332||mouseX>=394&&mouseX<446)){
            a=s.drill?3:selected==3?0:selected;delta=(mouseX<332?-1:1)*steps[step]*.001;
        }else if(mouseX>=394&&mouseX<446&&mouseY>=178&&mouseY<194)demo=true;
        else if(!s.drill&&!s.run&&s.clear()&&s.radius()>=48&&s.tool==0&&s.length()>s.minPark()+2)demo=true;
        motion.turn(s,a,delta,demo);
    }
    void graph(GuiGraphics g){
        if(PreviewBar.enabled)predict();
        Cut t=PreviewBar.enabled?motion.turned:null;
        g.fill(8,26,273,109,0xff08161d);
        for(int i=0;i<11;i++)g.fill(16+i*24,27,17+i*24,108,0xff19333f);
        for(int i=0;i<5;i++)g.fill(9,35+i*16,272,36+i*16,0xff19333f);
        if(s.loaded()){
            for(int x=0;x<=234;x++){
                int i=(int)Math.round(x*(s.out.length-1)/234.);
                if(s.solid!=null){
                    var b=s.solid;
                    int[] col=b.at((x/234.-.5)*b.length,0);
                    for(int k=0;k<col.length;k+=2){
                        int hi=(int)Math.round((col[k+1]-b.zMax*.5)*.00078),lo=(int)Math.round((col[k]-b.zMax*.5)*.00078);
                        g.fill(16+x,67-hi,17+x,Math.max(68-hi,67-lo),ACC);
                    }
                    if(t!=null&&t.solid!=null){
                        double at=x/234.*b.length;
                        final int px=16+x;
                        if(at<=t.solid.length)ProcessPlan.removed(col,t.solid.at(at-t.solid.length*.5,0),(lo,hi)->{
                            int top=67-(int)Math.round((hi-b.zMax*.5)*.00078);
                            g.fill(px,top,px+1,Math.max(top+1,67-(int)Math.round((lo-b.zMax*.5)*.00078)),PreviewBar.GOLD);
                        });
                        else if(t.parted!=null&&at<b.length-t.parted.length())g.fill(px,36,px+1,99,PreviewBar.GOLD);
                    }
                    continue;
                }
                int r=(int)Math.ceil(s.surface(i,0)*.00078),h=(int)Math.round(s.in[i]*.00078);
                int col=s.out[i]<40000?ACC:0xff91aabc;
                g.fill(16+x,67-r,17+x,67-h,col);g.fill(16+x,67+h,17+x,67+r,col);
                if(t!=null&&r>h){
                    int px=16+x;
                    if(i<t.out.length){
                        int nr=(int)Math.ceil(t.surface(i,0)*.00078),nh=(int)Math.round(t.in[i]*.00078);
                        if(t.root(i)<s.root(i)||t.out[i]<s.out[i]){
                            nr=Math.max(h,Math.min(r-1,nr));
                            g.fill(px,67-r,px+1,67-nr,PreviewBar.GOLD);g.fill(px,67+nr,px+1,67+r,PreviewBar.GOLD);
                        }
                        if(t.in[i]>s.in[i]){
                            nh=Math.min(r,Math.max(h+1,nh));
                            g.fill(px,67-nh,px+1,67-h,PreviewBar.GOLD);g.fill(px,67+h,px+1,67+nh,PreviewBar.GOLD);
                        }
                    }else if(t.parted!=null){
                        int tint=i<s.out.length-t.parted.out.length?PreviewBar.GOLD:PreviewBar.MINT;
                        g.fill(px,67-r,px+1,67-h,tint);g.fill(px,67+h,px+1,67+r,tint);
                    }
                }
            }
            double location=s.drill?s.tail-s.q:s.tip();
            int tx=Math.clamp(16+(int)(location*234/s.length()),10,269);
            g.fill(tx,27,tx+1,108,GOLD);
            int ty=s.drill?67:Math.clamp(67-(int)(s.radius()*.78),30,103);
            g.fill(tx-2,ty-2,tx+3,ty+3,GOLD);
            int ax=mouseX>=16&&mouseX<=250&&mouseY>=26&&mouseY<109?mouseX:tx;
            int i=Math.clamp((int)Math.round((ax-16)*(s.out.length-1)/234.),0,s.out.length-1);
            if(ax!=tx)g.fill(ax,28,ax+1,106,0xffffffff);
            text(g,"Z "+fmt(i*Cut.DZ)+"   Ø "+fmt(s.surface(i,0)*.002)+"   孔 Ø "+fmt(s.in[i]*.002)+"   L "+fmt(s.length()),10,113,FG);
        }else center(g,"空卡盘  /  手持铁锭或工件右键装夹",140,64,DIM);
        for(int x=10;x<272;x+=6)g.fill(x,67,x+3,68,0xff537483);
    }
    static final String[] LABEL={"Z  大拖板","X  横滑板","C  小拖板","Q  尾座"};
    void dial(GuiGraphics g,int i){
        int x=10+i*66,y=126,cx=x+30,cy=y+32;
        double turns=(s.axis(i)-s.zero[i])/Cut.PITCH[i];
        g.fill(x,y,x+61,y+83,i==selected?0xff254959:PANEL);
        center(g,LABEL[i],cx,y+4,i==selected?ACC:FG);
        for(int j=0;j<32;j++){
            double a=j*Math.PI/16;int dx=(int)Math.round(15*Math.sin(a)),dy=(int)Math.round(-15*Math.cos(a));
            g.fill(cx+dx,cy+dy,cx+dx+1,cy+dy+1,j%4==0?FG:DIM);
        }
        double rad=turns*Math.PI*2;
        for(int j=0;j<14;j++){
            int dx=(int)Math.round(j*Math.sin(rad)),dy=(int)Math.round(-j*Math.cos(rad));
            g.fill(cx+dx,cy+dy,cx+dx+2,cy+dy+2,GOLD);
        }
        center(g,fmt(s.axis(i)-s.zero[i]),cx,y+51,FG);
        key(g,x+1,y+65,18,"−",Cut.Act.values()[i],-steps[step],false);
        key(g,x+21,y+65,19,"零",ZERO,i,false);
        key(g,x+42,y+65,18,"+",Cut.Act.values()[i],steps[step],false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        scale=Math.min(1.25f,Math.min((width-6f)/W,(height-6f)/H)*.80f);
        ox=(width-(int)(W*scale))/2;oy=mini?height-(int)(41*scale):(height-(int)(H*scale))/2;
        mouseX=px(mx);mouseY=py(my);keys.clear();
        var p=g.pose();p.pushPose();p.translate(ox,oy,0);p.scale(scale,scale,1);
        if(!mini){
            g.fill(0,0,W,H,BG);g.fill(0,0,W,2,ACC);
            text(g,"CDS6150B",10,9,ACC);
            text(g,"Z "+fmt(s.tip())+"   X Ø "+fmt(2*s.radius())+"   孔深 "+fmt(s.depth()),76,9,FG);
            text(g,(s.run?(s.reverse?"反转":"正转"):"停车")+"  "+Cut.RPM[s.speed]+" rpm",280,9,s.run?ACC:GOLD);
            key(g,388,6,58,"实景 TAB",null,0,false);
            if(s.door)key(g,337,45,109,"关闭挂轮门",DOOR,1,true);
            graph(g);
            for(int i=0;i<4;i++)dial(g,i);
            key(g,280,26,52,s.power?"电源 ON":"电源 OFF",POWER,1,s.power);
            key(g,337,26,52,s.run?"停车":"启动",SPINDLE,1,s.run);
            key(g,394,26,52,s.emergency?"复位":"急停",ESTOP,1,s.emergency);
            key(g,280,45,52,s.reverse?"反转":"正转",REVERSE,1,s.reverse);
            if(!s.door){key(g,337,45,52,"转速 −",RPM,-1,false);key(g,394,45,52,"转速 +",RPM,1,false);}
            key(g,280,64,109,"T"+(s.tool+1)+"  "+Cut.TOOL[s.tool],TOOL,1,false);
            key(g,394,64,52,"退刀归位",HOME,1,false);
            key(g,280,83,52,"角度 −",ANGLE,-1,false);
            center(g,(int)s.deg+"°",363,87,GOLD);
            key(g,394,83,52,"角度 +",ANGLE,1,false);
            key(g,280,102,52,s.drill?"卸钻":"装钻",DRILL,1,s.drill);
            key(g,337,102,52,"Ø "+Cut.DIA[s.bit],BIT,1,false);
            key(g,394,102,52,Cut.POINT[s.point]+"°",POINT,1,false);
            key(g,280,121,52,"尾座 ←",TAIL,-1,false);
            key(g,337,121,52,"尾座 →",TAIL,1,false);
            key(g,394,121,52,s.locked?"解锁 Q":"锁紧 Q",LOCK,1,s.locked);
            int axis=s.drill?4:selected==3?1:selected+1;
            boolean threading=s.screw()&&axis==1;
            key(g,280,140,52,"进给 −",FEED,-axis,s.feed<0);
            key(g,337,140,52,"停止进给",FEED,0,false);
            key(g,394,140,52,"进给 +",FEED,axis,s.feed>0);
            key(g,280,159,109,(threading?"P "+fmt(s.lead()):"f "+Cut.RATE[s.rate]*(axis==2?.5:1))+" mm/r  ·  "+"ZXCQ".charAt(axis-1),RATE,axis,s.feed!=0);
            key(g,394,159,52,"冷却",COOLANT,1,s.coolant);
            key(g,280,178,52,"调头",FLIP,1,false);
            key(g,337,178,52,"取件",UNLOAD,1,false);
            key(g,394,178,52,s.demo==0?"外圆示范":"停止示范",DEMO,1,s.demo!=0);
            key(g,280,196,42,s.saddle?"鞍锁定":"鞍自由",SADDLE,1,s.saddle);
            key(g,325,196,76,Cut.FIX[s.fixture],FIXTURE,1,false);
            key(g,404,196,42,"切屑",CHIPS,1,s.showChips);
        }
        int y=mini?0:213;
        g.fill(0,y,W,y+41,BG);
        key(g,10,y,21,"−",null,-1,false);key(g,33,y,69,fmt(steps[step]*.001)+" mm",null,1,false);
        key(g,104,y,21,"+",null,1,false);
        if(mini){
            for(int i=0;i<4;i++)key(g,132+i*57,y,54,LABEL[i],null,10+i,i==selected);
            key(g,362,y,42,s.run?"停机":"启动",SPINDLE,1,s.run);key(g,406,y,40,"面板",null,0,false);
        }else {
            key(g,130,y,36,s.feedAxis==1?"杆 Z":"杆 X",SELECT,1,false);
            key(g,168,y,32,s.rate%2==0?"组 A":"组 B",GROUP,1,false);
            key(g,202,y,30,"档 "+(s.rate%5+1),STEP,1,false);
            key(g,234,y,51,Cut.ROMAN[s.shaft]+(s.screw()?" 丝杠":" 光杠"),TRANSMISSION,1,s.screw());
            key(g,287,y,35,s.expanded?"8/1":"1/1",RATIO,1,s.expanded);
            key(g,324,y,57,s.nut()?"松螺母":"合螺母",NUT,1,s.nut());
            key(g,385,y,61,"定点 G",null,5,false);
        }
        String msg=s.feed!=0?"进给 "+"ZXCQ".charAt(Math.abs(s.feed)-1)+(s.feed>0?" +":" −")+"   Z "+fmt(s.tip())+"   X Ø "+fmt(2*s.radius())+"   Q "+fmt(s.q):s.note.isEmpty()?(s.drill?"Q "+fmt(s.q)+"   孔深 "+fmt(s.depth()):"Z "+fmt(s.tip())+"   X Ø "+fmt(2*s.radius())):s.note;
        if(s.heat>0)msg="过载 "+(int)s.heat+"% · 降低进给或退刀";
        if(s.repair)msg=s.missing>=0?"急停 · 手持"+(s.missing==4?"钻头":Cut.TOOL[s.missing])+"右键补装":s.loaded()?"已装夹 · 按复位":"补刀完成 · 请装夹工件";
        text(g,msg,10,y+24,GOLD);key(g,321,y+19,42,s.left?"左旋":"右旋",HAND,1,s.left);
        key(g,365,y+19,81,Cut.SYSTEMS[s.system]+" "+Cut.THREADS[s.system][s.pitch],SYSTEM,1,s.screw());
        if(typing){
            g.fill(2,y-1,W-2,y+39,PANEL);
            text(g,"定点进给   "+new String[]{"Z 距卡盘","X 目标直径","C 小拖板","Q 套筒行程"}[selected]+"  (mm)",12,y+5,ACC);
            text(g,input+"_",210,y+5,GOLD);
            text(g,"输入绝对目标值  ·  Enter 执行  ·  ESC 取消  ·  正转时有效",12,y+23,FG);
        }
        if(!mini)PreviewBar.draw(g,font,W,H,mouseX,mouseY,motion.note);
        p.popPose();
    }
    int dialAt(int x,int y){return !mini&&x>=10&&x<274&&y>=126&&y<191?(x-10)/66:-1;}
    double angle(int x,int y){return Math.atan2(y-158,x-(40+drag*66));}
    @Override public boolean mouseClicked(double x,double y,int button){
        if(!mini&&button==0&&PreviewBar.click((x-ox)/scale,(y-oy)/scale,H))return true;
        if(typing)return true;
        int a=px(x),b=py(y);
        for(var k:keys)if(a>=k.x&&a<k.x+k.w&&b>=k.y&&b<k.y+16){
            if(k.act==null){
                if(k.v==5)startInput();
                else if(k.v==0)mini=!mini;
                else if(k.v>=10)selected=k.v-10;
                else step=Math.floorMod(step+k.v,steps.length);
            }else if(k.act.ordinal()<4)move(k.act.ordinal(),k.v);
            else {if(k.act==DRILL)selected=s.drill?0:3;send(k.act,button==1&&(k.act==FIXTURE||k.act==BIT||k.act==POINT||k.act==TOOL||k.act==RATE||k.act==STEP||k.act==TRANSMISSION||k.act==NUT)?-k.v:k.v);}
            return true;
        }
        drag=dialAt(a,b);
        if(drag>=0){selected=drag;last=angle(a,b);rest=0;return true;}
        return false;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
        if(drag<0)return false;
        double now=angle(px(x),py(y));
        rest+=Math.IEEEremainder(now-last,2*Math.PI)*Cut.PITCH[drag]*1000/(2*Math.PI);
        int delta=(int)rest;rest-=delta;last=now;move(drag,delta);return true;
    }
    @Override public boolean mouseReleased(double x,double y,int b){drag=-1;return true;}
    @Override public boolean mouseScrolled(double x,double y,double sx,double sy){
        if(typing)return true;
        int i=dialAt(px(x),py(y));if(i<0)i=selected;
        move(i,(sy>0?1:-1)*(hasShiftDown()?10:steps[step]));return true;
    }
    void startInput(){
        drag=-1;if(s.drill)selected=3;else if(selected==3)selected=0;
        typing=true;input="";
    }
    @Override public boolean charTyped(char c,int mods){
        if(!typing)return false;
        if(input.length()<9&&(c>='0'&&c<='9'||c=='-'&&input.isEmpty()||c=='.'&&!input.contains(".")))input+=c;
        return true;
    }
    @Override public boolean keyPressed(int k,int scan,int mods){
        if(k==80){PreviewBar.toggle();return true;}
        if(typing){
            if(k==256)typing=false;
            if(k==259&&!input.isEmpty())input=input.substring(0,input.length()-1);
            if(k==257||k==335){
                try{
                    double value=Double.parseDouble(input);
                    if(Math.abs(value)<=1000){
                        send(Cut.Act.values()[GZ.ordinal()+selected],(int)Math.round(value*1000));
                        typing=false;
                    }
                }catch(NumberFormatException ignored){}
            }
            return true;
        }
        switch(k){
            case 71 -> startInput();
            case 258 -> mini=!mini;
            case 32 -> send(SPINDLE,1);
            case 65,68,87,83,81,69,82,70 -> {
                int i="ADWSQERF".indexOf(k);
                move(i/2,(i%2==0?-1:1)*(hasShiftDown()?10:steps[step]));
            }
            default -> {return super.keyPressed(k,scan,mods);}
        }
        return true;
    }
}

