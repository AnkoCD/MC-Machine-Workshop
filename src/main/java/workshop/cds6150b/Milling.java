package workshop.cds6150b;

import net.minecraft.nbt.CompoundTag;
import java.util.*;

final class Milling {
    enum Key { X,Y,Z,Q, POWER,START,STOP,ESTOP,RPM,RATE,REVERSE,COOLANT,TOOL,VISE,FLIP,HOME,UNLOAD,
        LOCK_X,LOCK_Y,LOCK_Z,LOCK_Q, TILT,FEED,FAST,BRAKE,GX,GY,GZ,GQ,DEMO,ZERO,CHIPS,TOUCH,SHIFT,SELECT,LUBE,CROSS,HEAD,ANGLE,DIVIDE,STEP_A,SLOT_X,SLOT_L,SLOT_W,SLOT_D,SLOT_N,HOLE_X,HOLE_Y,HOLE_N,HEX_X,HEX_L,FLATS,GEAR_X,GEAR_L,TEETH,SLOTS,HOLES,HEX,GEAR }
    static final int[] RPM={30,37,47,60,75,95,118,150,190,235,300,375,475,600,750,950,1180,1500};
    static final int[] FEEDS={15,19,23,30,37,47,60,75,95,118,150,190,235,300,375,475,600,750};
    static final int[] RAPID={2300,1540,770,160}, DIA={20,10,50,12,16};
    static final String[] TOOLS={"立铣 Ø20","键槽 Ø10","面铣 Ø50","钻 Ø12","球头 Ø16"};
    static final String[] FIX={"平口钳","双压板","垫铁钳","V 形支承","分度头"};
    static final double[] MIN={-350,-127.5,-225,0},MAX={350,127.5,145,70},PAD={10,7.5,10,0};
    static final double[] TURN={6,6,2,2};
    final IndexHead head=new IndexHead(this);
    final double[] p={0,0,-30,0},zero=new double[4];
    int[] index=new int[0];int[][] erase=new int[0][];
    double slotStart,slotEnd,slotDepth,crossX;
    boolean shaft(){return stock!=null&&stock.round;}
    double thickness(){return stock==null?32:stock.height;}
    double support(){return stock==null?90:Math.max(0,stock.length*.5-15);}
    double extra(){return shaft()&&tool==3?34:0;}
    int[] section(double x,double y){
        return head.mounted()?head.transform.section(stock,x,y):stock.at(x,y);
    }
    double high(double x,double y){return Billet.top(section(x,y))*.001;}
    double zeroDepth(){return stock==null?0:thickness()-high(cx(),p[1]);}
    void scratch(){
        int n=stock.cells.length;
        if(index.length<n){index=new int[n];erase=new int[n][];}
    }
    final ArrayList<Billet> loose=new ArrayList<>();
    Billet stock;
    int tool,fixture,tilt,rpm=12,rate=12,locks,feed,demo,chip,missing=-1;
    boolean power=true,run,reverse,wet,estop,repair,fast,bounded,crash,checkSplit,show=true,shift,select;
    double goal,heat,stress;
    String note="手持铁锭装夹";
    double rad(){
        if(head.mode==1)return head.mm(Key.SLOT_W)*.5;
        if(head.mode==4)return head.radius*2/(head.total+2);
        return DIA[tool]/2.;
    }
    double flute(){return tool==2?14:tool==3?64+extra():48;}
    double sin(){return Math.sin(Math.toRadians(tilt));}
    double cos(){return Math.cos(Math.toRadians(tilt));}
    double cx(){return p[0]+(305+extra()+p[3])*sin();}
    double depth(){return p[2]+(305+extra()+p[3])*cos()-305-extra();}
    double table(){return 1012+p[2]-thickness()-extra();}
    double speed(int a){return fast?RAPID[a]:FEEDS[rate]*(a==2?.375:a==3?.25:1);}
    boolean locked(int a){return (locks&(1<<a))!=0;}
    void halt(){head.cancel();feed=demo=0;bounded=fast=false;}
    void stop(){halt();run=false;heat=stress=0;}
    void park(){stop();p[3]=0;p[2]=-60;p[0]=p[1]=0;Arrays.fill(zero,0);}
    void refuse(String why){halt();note=why;}
    void fail(String why){
        if(!run||stock==null){refuse(why);return;}
        stop();power=wet=false;estop=crash=repair=true;missing=tool;note=why+" · 急停，补刀后装料";
    }
    boolean clear(){return depth()+rad()*Math.abs(sin())<=-5;}
    // Fixture boxes in stock coordinates. Z zero is the top of the blank.
    double[][] jaws(){
        if(head.mounted()){
            double l=stock.length*.5,r=thickness()*.5;
            return new double[][]{{-l-51,0,-r-48,94,124,96},{-l+3,0,-2*r-8,18,2*r+16,2*r+16},
                {l+37,0,-r-22,44,48,44},{l+8,0,-r-6,16,12,12}};
        }
        if(shaft()){
            double a=support(),r=thickness()*.5;
            return new double[][]{{-a,0,-2*r-26,18,110,26},{a,0,-2*r-26,18,110,26},
                {-a,-r-8,-2*r,18,16,r+5},{a,-r-8,-2*r,18,16,r+5},
                {-a,r+8,-2*r,18,16,r+5},{a,r+8,-2*r,18,16,r+5}};
        }
        if(fixture==1)return new double[][]{{-91,-70,-39,22,46,44},{91,70,-39,22,46,44}};
        int h=fixture==0?24:11;
        return new double[][]{{0,-66,-32,212,28,h},{0,66,-32,212,28,h}};
    }
    boolean hitsFixture(){
        double lowest=depth()+rad()*Math.abs(sin());
        if(lowest>thickness()+48)return true;
        if(!shaft()&&lowest>32){
            if(fixture==0&&Math.abs(cx())<120+rad()&&Math.abs(p[1])<91+rad())return true;
            if(fixture!=0&&Math.abs(Math.abs(cx())-79)<14+rad()&&Math.abs(p[1])<68.5+rad())return true;
        }
        if(lowest<(head.mounted()?-50:-14))return false;
        for(var b:jaws()){
            double dy=Math.max(0,Math.abs(p[1]-b[1])-b[4]/2);
            if(dy>Math.max(22,rad()))continue;
            for(int t=0;t<=100+extra();t+=2){
                double r=t<flute()?rad():22;
                if(-depth()+t*cos()-r*Math.abs(sin())>b[2]+b[5])continue;
                double dx=Math.max(0,Math.abs(cx()-t*sin()-b[0])-b[3]/2);
                if(dx*dx+dy*dy<r*r)return true;
            }
        }
        return false;
    }
    void move(int a,double amount,boolean auto){
        if(locked(a)){refuse("该轴锁紧");return;}
        double pad=auto?PAD[a]:0;
        double end=Math.clamp(p[a]+amount,MIN[a]+pad,MAX[a]-pad);
        if(auto&&(end-p[a])*amount<0){refuse("超出机动行程");return;}
        boolean limited=Math.abs(end-p[a]-amount)>1e-6;
        int count=(int)Math.ceil(Math.abs(end-p[a])/.125);
        for(int n=count;n>0;n--){
            double old=p[a];p[a]+=(end-old)/n;
            if(hitsFixture()){
                p[a]=old;fail("刀具碰夹具或工作台");break;
            }
            if(stock!=null)scratch();
            int cut=stock==null?0:head.mounted()&&head.angle!=0?head.transform.sweep(this,a):stock.sweep(this,a);
            if(cut<0){
                p[a]=old;
                if(cut==-2)refuse("刀刃接触材料 · 请正转");
                else fail(cut==-3?"钻头侧向干涉":"刀柄碰工件");
                break;
            }
            if(cut>0){
                chip++;
                double f=auto?speed(a):60;
                double load=Math.max(f/(tool==3?85.:tool==1?260.:420.),Math.max((shaft()?Math.min(depth(),tool==3?50:20):depth())/(tool==3?52.:tool==2?6.:tool==1?36.:22.),RPM[rpm]/(tool==2?780.:1600.)));
                stress=Math.max(stress,Math.max(load,fast?4:0));
            }
        }
        if(checkSplit&&stock!=null){
            checkSplit=false;stock.split(loose);
            if(stock.volume()==0){stock=null;stop();note="材料已用尽";}
        }
        if(limited&&!estop)refuse("到达行程限制");
    }
    void control(Key k,int v){
        int i=k.ordinal(),d=v<0?-1:1;note="";
        if(k==Key.ESTOP){
            if(estop&&repair&&(missing>=0||stock==null)){note="请补刀和装夹";return;}
            stop();power=wet=shift=select=repair=false;estop=!estop;
            note=estop?"急停锁定":"复位 · 请接通电源";return;
        }
        if(estop){note="急停锁定";return;}
        if(i>=Key.HEAD.ordinal()){head.command(k,v);return;}
        if(i<4){
            if(feed!=0||demo!=0){note="请先停进给";return;}
            move(i,Math.clamp(v,-25000,25000)*.001,false);return;
        }
        if(k==Key.STOP){stop();return;}
        if(k==Key.BRAKE){halt();return;}
        if(k==Key.COOLANT){wet=power&&!wet;return;}
        if(k==Key.CHIPS){show=!show;return;}
        if(k==Key.LUBE){note="导轨润滑";return;}
        if(k==Key.POWER){power=!power;stop();wet=false;return;}
        if(k==Key.START&&run){stop();return;}
        if(k==Key.FEED||k==Key.FAST||i>=Key.GX.ordinal()&&i<=Key.GQ.ordinal()){
            boolean point=k!=Key.FAST&&k!=Key.FEED;
            int a=point?i-Key.GX.ordinal():Math.abs(v)-1;
            if(a<0||a>3)return;
            if(feed!=0||demo!=0){
                if(!point&&Math.abs(feed)==a+1)halt();else note="进给互锁 · 请先回中";
                return;
            }
            if(!power||select||shift||locked(a)){note="检查电源、变速手柄和轴锁";return;}
            if(!run&&k!=Key.FAST){note="请先启动主轴";return;}
            if(point){
                goal=v*.001;
                if(goal<MIN[a]+PAD[a]||goal>MAX[a]-PAD[a]){note="超出机动行程";return;}
                d=Double.compare(goal,p[a]);
            }
            feed=d*(a+1);bounded=point;fast=k==Key.FAST;return;
        }
        if(feed!=0||demo!=0){note="请先停止进给";return;}
        if(k==Key.ZERO){int a=Math.clamp(v,0,3);zero[a]=p[a];return;}
        if(k==Key.SELECT){select=!select;note=select?"进给盘解锁":"进给盘锁定";return;}
        if(k==Key.RATE){rate=Math.floorMod(rate+d,18);return;}
        if(k==Key.START){
            if(!power||shift||select)note="检查电源和变速手柄";else run=true;
            return;
        }
        if(run){note="请先停车";return;}
        if(k==Key.SHIFT){shift=!shift;note=shift?"转速盘解锁":"转速盘锁定";return;}
        if(k==Key.RPM){rpm=Math.floorMod(rpm+d,18);return;}
        if(k==Key.REVERSE){reverse=!reverse;return;}
        if(i>=Key.LOCK_X.ordinal()&&i<=Key.LOCK_Q.ordinal()){locks^=1<<(i-Key.LOCK_X.ordinal());return;}
        if(k==Key.HOME){
            if(locks!=0){note="请先解除轴锁";return;}
            park();return;
        }
        if(!clear()){note="请先退刀归位";return;}
        switch(k){
            case TOOL->tool=Math.floorMod(tool+d,TOOLS.length);
            case VISE->{if(stock!=null)note="请先取件";else fixture=Math.floorMod(fixture+d,3);}
            case FLIP->{if(head.mounted())head.orient(head.angle+180);else if(stock!=null)stock.flip();}
            case TILT->{
                if(p[3]!=0||p[2]>-30)note="先归位再调角";
                else tilt=Math.clamp(tilt+5*d,-45,45);
            }
            case DEMO,CROSS->{
                if(!power||stock==null||locks!=0||shift||select||reverse){note="装夹、解锁、正转并通电";return;}
                if(shaft()){
                    if(head.mounted()){head.launch(k==Key.CROSS?Key.HOLES:Key.SLOTS);return;}
                    double safe=support()-12;
                    if(safe<16){note="轴较短，请手动加工";return;}
                    if(k==Key.CROSS){
                        crossX=p[0];
                        if(Math.abs(crossX)>safe-7||stock.high(crossX,0)==0){note="孔位超出支承间距或孔已贯通";return;}
                        park();tool=3;rpm=12;rate=9;demo=21;
                    }else{
                        slotEnd=Math.min(safe-6,stock.length*.27);
                        slotStart=Math.min(stock.length*.06,slotEnd-9);
                        double high=stock.high((slotStart+slotEnd)*.5,0);
                        slotDepth=thickness()-high+4;
                        if(high<=5||slotDepth>44){note="该位置无法示范键槽";return;}
                        for(double u=slotStart-5;u<=slotEnd+5;u+=.5){
                            double z=stock.high(u,0);
                            if(z>high+.05||z<high-4.05){note="键槽跨越台肩或孔，请手动加工";return;}
                        }
                        park();tool=1;rpm=12;rate=9;demo=14;
                    }
                    tilt=0;run=true;
                }else if(k==Key.DEMO){park();tool=0;tilt=0;rpm=12;rate=14;run=true;demo=1;}
            }
            default->{}
        }
    }
    // Demo traverses the same swept cutter and interlocks as free cutting.
    static final int[][] PATH={{0,-68},{2,-3},{2,10},{0,68},{2,-6},{1,27},{0,42},{2,6},{0,-42},{2,-30},{1,0},{0,0}};
    void tick(double roll){
        if(demo>=30)head.tick();
        else if(demo>=14){
            boolean cross=demo>=21;
            int axis=switch(demo){case 14,16,18,21,25->0;case 23,24->3;default->2;};
            double end=switch(demo){
                case 14->slotStart;case 15->slotDepth;case 16->slotEnd;case 17,26->-30;
                case 21->crossX;case 22->Math.max(-3,thickness()-61);
                case 23->thickness()+5-p[2];case 25->crossX;default->0;
            };
            double step=axis==3?.5:axis==0?1:1.25;
            move(axis,Math.clamp(end-p[axis],-step,step),false);
            if(demo!=0&&Math.abs(p[axis]-end)<1e-6){
                if(demo==18||demo==26){stop();note=cross?"横孔完成":"键槽完成";}
                else if(demo==24)demo=26;else demo++;
            }
        }else if(demo>0){
            int[] leg=PATH[demo-1];int a=leg[0];double end=leg[1];
            double step=a==2?.9:2.5;
            move(a,Math.clamp(end-p[a],-step,step),false);
            if(demo!=0&&Math.abs(p[a]-end)<1e-5&&++demo>PATH.length){stop();note="双槽加工完成";}
        }else if(feed!=0){
            int a=Math.abs(feed)-1;
            double delta=speed(a)/1200;
            if(bounded)delta=Math.min(delta,Math.abs(goal-p[a]));
            move(a,Math.signum(feed)*delta,true);
            if(bounded&&Math.abs(goal-p[a])<1e-5){halt();note="到达目标";}
        }
        if(run){
            boolean over=stress>1;
            heat=Math.clamp(heat+(over?Math.min(4,stress-.4)*(wet?.72:1):-2),0,100);
            if(over&&heat>=80&&roll<(heat-79)*.05)fail("持续过载");
        }
        stress=0;
    }
    void save(CompoundTag n){
        if(stock!=null){if(stock.standard!=null&&stock.profile==null)stock.standard.save(n);else stock.save(n);}
        head.save(n);
        n.putIntArray("Drive",new int[]{tool,fixture,tilt,rpm,rate,locks,feed,demo,chip,missing});
        n.putInt("Flags",(power?1:0)|(run?2:0)|(reverse?4:0)|(wet?8:0)|(estop?16:0)|(repair?32:0)|(fast?64:0)|(bounded?128:0)|(show?256:0)|(shift?512:0)|(select?1024:0));
        for(int i=0;i<4;i++){n.putDouble("p"+i,p[i]);n.putDouble("zero"+i,zero[i]);}
        n.putDouble("SlotA",slotStart);n.putDouble("SlotB",slotEnd);n.putDouble("SlotD",slotDepth);n.putDouble("Cross",crossX);
        n.putDouble("Heat",heat);n.putDouble("Goal",goal);n.putString("Note",note);
    }
    void read(CompoundTag n){
        int[] a=n.getIntArray("Drive");if(a.length!=10)return;
        stock=Billet.load(n);tool=a[0];fixture=a[1];tilt=a[2];rpm=a[3];rate=a[4];locks=a[5];feed=a[6];demo=a[7];chip=a[8];missing=a[9];
        int f=n.getInt("Flags");power=(f&1)!=0;run=(f&2)!=0;reverse=(f&4)!=0;wet=(f&8)!=0;estop=(f&16)!=0;repair=(f&32)!=0;fast=(f&64)!=0;bounded=(f&128)!=0;show=(f&256)!=0;shift=(f&512)!=0;select=(f&1024)!=0;
        for(int i=0;i<4;i++){p[i]=n.getDouble("p"+i);zero[i]=n.getDouble("zero"+i);}
        slotStart=n.getDouble("SlotA");slotEnd=n.getDouble("SlotB");slotDepth=n.getDouble("SlotD");crossX=n.getDouble("Cross");
        goal=n.getDouble("Goal");heat=n.getDouble("Heat");note=n.getString("Note");head.read(n);
    }
}
