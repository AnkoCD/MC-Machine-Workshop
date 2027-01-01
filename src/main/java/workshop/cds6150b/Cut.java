package workshop.cds6150b;

import java.util.Arrays;
import net.minecraft.nbt.CompoundTag;

// Axial samples at 0.125 mm from chuck face. Radii in micrometres.
final class Cut {
    static final int N=2081;
    static final double DZ=.125;
    Billet solid;
    private int firstDirty=N,lastDirty=-1;
    void touch(int i){
        changed=true;chips++;
        firstDirty=Math.min(firstDirty,i);lastDirty=Math.max(lastDirty,i);
    }
    void flushSolid(){
        if(solid!=null&&firstDirty<=lastDirty)solid.turn(this,firstDirty,lastDirty);
        firstDirty=N;lastDirty=-1;
    }
    double parkingRadius(){return solid!=null&&!solid.round?65:50;}
    static final int[] RPM={26,36,50,70,105,125,180,210,250,300,360,500,720,1000,1440,2000};
    static final int[] POINT={118,135,90};
    static final int[] DIA={3,4,6,8,10,12,14,16,18,20,24,28,32,36,40,45,50,55,60};
    static final double[] PITCH={25,5,4,5};
    static final String[] TOOL={"90° 外圆","4 mm 切断","60° 螺纹","45° 精车"};
    enum Act {Z,X,C,Q, SPINDLE,REVERSE,POWER,ESTOP,RPM,TOOL,ANGLE,DRILL,BIT,POINT,
        FEED,RATE,COOLANT,HOME,FLIP,UNLOAD,ZERO,DEMO,TAIL,LOCK,GZ,GX,GC,GQ,FIXTURE,DOOR,HEAD,START,STOP,LUBE,BODY,GEAR,PITCH,CHIPS,SELECT,STEP,GROUP,TRANSMISSION,NUT,STICK,RATIO,SADDLE,TOUCH,SYSTEM,HAND}
    static final double[] RATE={
  0.044, 0.048, 0.052, 0.058, 0.063, 0.070, 0.075, 0.082, 0.088,
  0.096, 0.105, 0.115, 0.125, 0.140, 0.150, 0.165, 0.175, 0.190,
  0.200, 0.220, 0.240, 0.260, 0.280, 0.300, 0.330, 0.350, 0.380,
  0.410, 0.440, 0.490, 0.540, 0.580, 0.630, 0.700, 0.750, 0.820,
  0.880, 0.960, 1.050, 1.120, 1.200, 1.280, 1.350, 1.420, 1.480,
};
    int[] out={},in={},thread={};
    static final double[] LEAD={.5,.75,1,1.25,1.5,1.75,2,2.5,3,4,5,6,8,10,12};
    static final double[][] THREADS={{
    0.5, 0.75, 0.875, 1.0, 1.25, 1.5, 1.75, 2.0, 2.25, 2.5, 2.75, 3.0,
    3.5, 4.0, 4.5, 5.0, 5.5, 6.0, 7.0, 8.0, 9.0, 10.0, 11.0, 12.0,
    14.0, 16.0, 18.0, 20.0, 22.0, 24.0, 28.0, 32.0, 36.0, 40.0, 44.0,
    48.0, 56.0, 64.0, 72.0, 80.0,
  },{
    0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.25, 2.5, 2.75, 3.0, 3.5,
    4.0, 4.5, 5.0, 5.5, 6.0, 7.0, 8.0, 9.0, 10.0, 12.0, 14.0, 16.0,
    18.0, 20.0, 24.0, 28.0, 32.0, 36.0, 40.0,
  },{
    80, 72, 64, 56, 48, 44, 40, 36, 32, 28, 24, 22, 20, 19, 18, 16,
    14, 13, 12, 11, 10, 9, 8, 7, 6, 5, 4.5, 4, 3.5, 3, 2.75, 2.5,
    2, 1.75, 1.5, 1.25, 1, 0.875, 0.75, 0.625, 0.5, 0.4375,
  },{
    160, 144, 128, 112, 96, 88, 80, 72, 64, 56, 48, 44, 40, 36, 32, 28,
    24, 22, 20, 18, 16, 14, 12, 11, 10, 9, 8, 7, 6, 5, 4.5, 4, 3.5,
    3, 2.5, 2, 1.75, 1.5, 1.25, 1, 0.875,
  }};
    static final String[] SYSTEMS={"MM","MOD","IN","DP"};
    int pitch=7,system;
    boolean left;
    static double lead(int sys,int idx,boolean eight){
        double v=THREADS[sys][idx];
        return (eight?8:1)*switch(sys){case 1->v*Math.PI;case 2->25.4/v;case 3->25.4*Math.PI/v;default->v;};
    }
    double lead(){return lead(system,pitch,expanded);}
    int helixId(){return (13000+system*100+(expanded?50:0)+pitch)|(left?32768:0);}
    static double leadMicrons(int id){
        int val=id&32767;
        if(val<13000)return val>=500&&val<=12000?val:0;
        int sys=(val-13000)/100,idx=val%50;
        return sys<4&&idx<THREADS[sys].length?lead(sys,idx,val%100>=50)*1000:0;
    }
    boolean threading(){return tool==2&&!drill&&deg==0;}
    static final int[] MAX_RPM={2000,2000,715,500,400};
    static final String[] ROMAN={"I","II","III","IV","V","VI","VII","VIII"};
    int shaft,missing=-1;
    final int[] edges=new int[5];
    boolean expanded,saddle,crash,repair;
    double heat,stress;
    boolean screw(){return shaft>=4;}
    boolean nut(){return screw()&&Math.abs(feed)==1;}
    double advance(){return nut()?lead():RATE[rate]*(Math.abs(feed)==2?.5:1);}
    void chooseSpeed(int i){
        if(RPM[i]>MAX_RPM[fixture])note="夹具限速 "+MAX_RPM[fixture]+" rpm";
        else if(expanded&&RPM[i]>=500)note="扩大螺距须低于 500 rpm";
        else {speed=i;note="主轴 "+RPM[speed]+" rpm";}
    }
    void shaftForTool(){shaft=(shaft%4)+(threading()?4:0);}
    String gearInfo(){return (rate%2==0?"A":"B")+(rate%5+1)+" "+ROMAN[shaft]+(screw()?" 丝杠":" 光杠")+" · "+RATE[rate]+" mm/r";}
    void checkFeed(){
        if(feed==0)return;
        if(saddle&&Math.abs(feed)==1)refuse("床鞍已锁紧");
        else if(expanded&&RPM[speed]>=500)refuse("扩大螺距高速保护");
        else if(drill!=(Math.abs(feed)==4))refuse("进给轴与当前刀具不符");
        else if(screw()&&!nut()&&Math.abs(feed)==2&&threading()&&bounded)return; // radial positioning before thread pass
        else if(screw()&&!nut()&&!drill)refuse("丝杠只支持纵向进给");
    }
    void overload(double roll){
        if(!run){heat=stress=0;return;}
        boolean stressOver=stress>1;
        heat=Math.clamp(heat+(stress>1?Math.min(2.5,stress-1+.35):-3),0,100);
        stress=0;
        if(stressOver&&heat>=80&&roll<(heat-79)/100)fail("持续过载 · 崩刀");
    }
    void fail(String why){
        if(!run||!loaded()||crash)return;
        stop();repair=crash=emergency=true;power=coolant=false;missing=drill?4:tool;edges[missing]=0;
        note=why+" · 急停，请补装刀具和工件";
    }
    // Load is a gameplay approximation. Only actual metal removal adds heat.
    void load(int axis,double depth){
        double f=feed==0||nut()?0:advance();
        double limit=drill?.38:tool==1?.25:axis==1?.45:.75;
        double rpm=RPM[speed]*(drill?DIA[bit]/16.:1);
        double hardness=solid==null?0:Math.clamp(solid.craft.getInt("Hardness"),0,70);
        double load=(1+hardness/200.)/(1+edges[drill?4:tool]/400.);
        stress=Math.max(stress,Math.max(Math.max(depth/10,f/limit)*load,rpm/(drill?1000:tool==1?720:1440)));
    }
    int root(int i){return thread[i]==0?out[i]:thread[i]&65535;}
    // High word stores a pitch table index and direction (legacy: lead in micrometres), low word stores the minor radius.
    double surface(int i,double turn){
        int code=thread[i];
        if(code==0)return out[i];
        double lead=leadMicrons(code>>>16);
        double phase=(out.length-1-i)*125/lead+(code<0?-turn:turn);
        double factor=Math.clamp((Math.abs(Math.IEEEremainder(phase,1))-.0625)/.375,0,1);
        return Math.min(out[i],root(i)+lead*.6495*(1-factor));
    }
    String threadStep(){
        int i=(int)Math.round(tip()/DZ);
        if(i<0||i>=out.length)return null;
        int h=(int)Math.round(radius()*1000);
        if(h>=out[i])return null;
        if(h<=in[i])return "螺纹切穿孔壁";
        if(out[i]-h>lead()*649.5+1)return "牙深过大 · 退刀或增大螺距";
        if(thread[i]!=0&&(Math.abs(leadMicrons(thread[i]>>>16)-lead()*1000)>.01||left!=(thread[i]<0)))return "螺距不匹配";
        thread[i]=(helixId()<<16)|Math.min(root(i),h);
        touch(i);return null;
    }
    boolean power=true, emergency,run,reverse,drill,coolant,changed,locked;
    static final String[] FIX={"三爪 250","三爪 315","四爪 400","花盘 480","花盘 650"};
    static final int[] FAN={0,1,2,3,4,5,7,9,6,8,10,11,12,13,14,15};
    int fixture,chips,feedAxis=1;
    boolean door,bodyLock,showChips=true;
    int fan(){for(int i=0;i<16;i++)if(FAN[i]==speed)return i;return 0;}
    int speed=8,tool,bit=7,point,feed,rate=29,demo;
    boolean bounded;double target;
    double z=270,r=50,c,q,deg,tail=284;
    double[] zero=new double[4];
    String note="铁锭装夹 · 潜行空手右键打开面板";
    Cut parted;
    double length(){return (out.length-1)*DZ;}
    boolean loaded(){return out.length>1;}
    int jawCount(){return fixture<2?3:fixture==2?4:0;}
    double gripRadius(){
        if(!loaded())return 48;
        // Radius over the first five millimetres, including flipped parts.
        int grip=8000;
        for(int i=0;i<Math.min(41,out.length);i++)grip=Math.max(grip,out[i]);
        return grip*.001;
    }
    double rad(){return Math.toRadians(deg);}
    double tip(){return z-c*Math.cos(rad())-105*Math.sin(rad());}
    double radius(){return r+c*Math.sin(rad())+105*(1-Math.cos(rad()));}
    double axis(int a){return switch(a){case 0->z;case 1->r;case 2->c;default->q;};}
    double depth(){for(int i=0;i<in.length;i++)if(in[i]>0)return length()-i*DZ+DZ;return 0;}
    double cone(){return DIA[bit]*.5/Math.tan(Math.toRadians(POINT[point]*.5));}
    void blank(){
        solid=null;out=new int[N]; in=new int[N];thread=new int[N]; Arrays.fill(out,40000);changed=false;
        home();note="已装夹 Ø80 × 260 mm";
    }
    double minPark(){return fixture>=3?196:fixture==2?95:90;}
    void home(){
        feed=demo=0;drill=locked=false;q=c=deg=0;r=parkingRadius();z=loaded()?Math.max(length()+10,minPark()):270;tail=length()+24;
        Arrays.fill(zero,0);
    }
    void stop(){run=false;feed=demo=0;heat=stress=0;}
    void refuse(String msg){feed=demo=0;note=msg;}
    boolean clear(){return radius()>=48||tip()>length()+18;}
    void control(Act a,int v){
        int d=Integer.signum(v);
        note="";
        if(a==Act.ESTOP){
            if(emergency&&(missing>=0||repair&&!loaded())){note="先补装刀具并装夹工件";return;}
            repair=false;
            stop();power=coolant=false;emergency=!emergency;
            note=emergency?"急停锁定 · 再按复位":"已复位 · 请接通电源";return;
        }
        if(a==Act.STOP){stop();note="主轴已停止";return;}
        if(a==Act.DOOR){
            if(run){note="请停车后开门";return;}
            door=!door;note=door?"挂轮门开启 · 禁止启动":"挂轮门已关闭";return;
        }
        if(door&&(a==Act.SPINDLE||a==Act.START||a==Act.DEMO)){note="挂轮门未关闭";return;}
        if(emergency){note="请先解除急停";return;}
        if(run&&switch(a){case STEP,GROUP,TRANSMISSION,RATIO,PITCH,RATE,SYSTEM,HAND->true;default->false;}){note="进给箱换档前先停车";return;}
        if(a.ordinal()<4){
            if(a==Act.Z&&saddle){note="床鞍已锁紧";return;}
            feed=demo=0;
            move(a.ordinal(),Math.clamp(v,-25000,25000)*.001);
            return;
        }
        switch(a){
            case SADDLE -> {if(feed==0&&demo==0)saddle=!saddle;else note="请先停止进给";}
            case RATIO -> {if(!expanded&&RPM[speed]>=500)note="扩大螺距须低于 500 rpm";else expanded=!expanded;}
            case STEP -> {rate=rate/5*5+Math.floorMod(rate%5+d,5);note=gearInfo();}
            case GROUP -> {rate=Math.floorMod(rate+(rate%2==0?(rate==44?-5:5):rate<5?5:-5),45);note=gearInfo();}
            case TRANSMISSION -> {shaft=Math.floorMod(shaft+d,8);note=gearInfo();}
            case NUT,STICK -> {
                boolean close=a==Act.NUT;
                if(!run||reverse)note="请先正转";
                else if(feed!=0&&nut()!=close)note="开合螺母与摇杆互锁";
                else if(feed!=0)feed=0;
                else if(close!=screw())note=close?"选择 V–VIII 丝杠":"选择 I–IV 光杠";
                else {bounded=false;demo=0;feed=close?(left?d:-d):drill?4*d:-d*feedAxis;checkFeed();}
            }
            case SELECT -> {feedAxis=3-feedAxis;note=feedAxis==1?"纵向进给 Z":"横向进给 X";}
            case START -> {if(power)run=true;else note="请先接通电源";}
            case FIXTURE -> {
                if(run||loaded()||drill||radius()<48||tip()<100)note="更换夹具前请停车、归位并取件";
                else {int next=Math.floorMod(fixture+d,FIX.length);
                    int prev=fixture;fixture=next;String err=Clearance.check(this,tool*90,false,0);
                    if(err!=null){fixture=prev;note=err;}else {while(RPM[speed]>MAX_RPM[fixture])speed--;note="夹具 · "+FIX[fixture];}}
            }
            case GEAR -> {
                if(run)note="停车后换挡";
                else {
                    int f=fan();
                    f=switch(Math.abs(v)){case 1->(f&12)|Math.floorMod((f&3)+d,4);case 2->f^8;default->f^4;};
                    chooseSpeed(FAN[f]);
                }
            }
            case SYSTEM -> {system=Math.floorMod(system+d,4);pitch=0;note=SYSTEMS[system]+" · "+THREADS[system][0];}
            case HAND -> {left=!left;note=left?"左旋":"右旋";}
            case PITCH -> {if(feed==0){pitch=Math.floorMod(pitch+d,THREADS[system].length);note=SYSTEMS[system]+" "+THREADS[system][pitch];}}
            case BODY -> {bodyLock=!bodyLock;note=bodyLock?"尾座底座已锁紧":"尾座底座已解锁";}
            case CHIPS -> {showChips=!showChips;note=showChips?"切屑显示开启":"切屑显示关闭";}
            case LUBE -> note="手动润滑泵 · 压下";
            case POWER -> {stop();power=!power;if(!power)coolant=false;}
            case SPINDLE -> {if(run)stop();else if(power)run=true;else note="请先接通电源";}
            case REVERSE -> {if(run)note="请先停车";else reverse=!reverse;}
            case RPM -> {if(run)note="请先停车换挡";else chooseSpeed(Math.floorMod(speed+d,RPM.length));}
            case COOLANT -> {if(power)coolant=!coolant;else note="请先接通电源";}
            case GZ,GX,GC,GQ -> {
                int i=a.ordinal()-Act.GZ.ordinal();
                if(!run||reverse){refuse("定点进给需要主轴正转");break;}
                if(drill!=(i==3)){refuse("当前模式不支持该轴");break;}
                double dest=v*.001;
                target=switch(i){case 0->z+(dest-tip());case 1->r+(dest*.5-radius());default->dest;};
                demo=0;bounded=true;
                feed=(i+1)*Double.compare(target,axis(i));checkFeed();
            }
            case FEED -> {
                bounded=false;
                demo=0;
                if(!run||reverse)refuse("请先正转");
                else if(v!=0&&v>=-4&&v<=4)feed=feed==v?0:v;
                else feed=0;
                checkFeed();
            }
            case RATE -> {
                if(feed!=0)note="请先停止进给";
                else if(screw()&&v!=0&&Math.abs(v)==1)pitch=Math.floorMod(pitch+d,THREADS[system].length);
                else {rate=Math.floorMod(rate+d,RATE.length);note=gearInfo();}
            }
            case ZERO -> {if(v>=0&&v<4)zero[v]=axis(v);}
            case HOME -> {if(run)note="请先停车";else {home();note="已退刀归位";}}
            case TOOL,ANGLE -> {
                if(run||!clear()||drill||tip()<65)note="请停车、退刀归位再转位";
                else if(a==Act.TOOL){
                    String err=Clearance.index(this,d);
                    if(err==null){tool=Math.floorMod(tool+d,4);shaftForTool();note=TOOL[tool];}
                    else note=err;
                }
                else {
                    double t=tip(),h=radius(),next=Math.clamp(deg+d*5,-60,60);
                    double nr=h-105*(1-Math.cos(Math.toRadians(next)));
                    if(nr < -2||t+105*Math.sin(Math.toRadians(next))<0){note="横滑板行程不足";break;}
                    double oz=z,oc=c,od=deg,or=r;
                    c=0;deg=next;z=t+105*Math.sin(rad());r=nr;
                    String err=Clearance.check(this,tool*90,false,0);
                    if(err!=null){z=oz;r=or;c=oc;deg=od;note=err;}else shaftForTool();
                }
            }
            case DRILL -> {
                if(run||q!=0||!loaded())note="装夹并停车，套筒退至 0";
                else if(drill)home();
                else {
                    home();shaft=0;drill=true;r=125;z=Math.max(minPark(),length()-75);
                    String err=Clearance.check(this,tool*90,false,3);
                    if(err!=null){home();note="无法安装 · "+err;}
                    else note="钻尖距端面 24 mm · 正转后推进 Q";
                }
            }
            case POINT,BIT -> {
                if(run||q!=0)note="先停车并退回套筒";
                else if(a==Act.POINT)point=Math.floorMod(point+d,POINT.length);
                else bit=Math.floorMod(bit+d,DIA.length);
            }
            case TAIL -> {
                if(bodyLock)note="尾座底座已锁紧";else if(run||!drill||q!=0)note="装钻、停车、套筒退至 0";
                else {
                    double old=tail;
                    tail=Math.clamp(tail+5*d,length()+4,length()+130);
                    String err=Clearance.check(this,tool*90,false,3);
                    if(err!=null){tail=old;note=err;}
                }
            }
            case LOCK -> {locked=!locked;if(locked&&Math.abs(feed)==4)feed=0;}
            case FLIP -> {
                if(run||!loaded()||!clear()||q!=0)note="请装夹、停车并退刀";
                else {flip(out);flip(in);flip(thread);if(solid!=null)solid.endForEnd();home();note="工件已调头";}
            }
            case DEMO -> {
                if(demo!=0){stop();break;}
                if(saddle||!loaded()||reverse||!power||run||length()<=35||drill||!clear()){
                    note="请装夹、停车归位，选择正转并通电";break;
                }
                if(length()<=minPark()+2){note="工件过短，示范路径靠近卡盘，请手动加工";break;}
                home();tool=0;shaft=0;run=true;demo=1;
            }
            default -> {}
        }
    }
    static void flip(int[] arr){
        for(int i=0,j=arr.length-1;i<j;i++,j--){int a=arr[i];arr[i]=arr[j];arr[j]=a;}
    }
    void tick(){
        if(!run)return;
        if(demo!=0){
            if(demo==1||demo==5){
                double end=demo==1?34:28;
                move(1,-Math.min(1,r-end));if(demo!=0&&r<=end)demo++;
            }
            else if(demo==2||demo==6){
                double end=Math.max(minPark(),length()-170);
                move(0,-Math.min(2.5,z-end));if(demo!=0&&z<=end)demo++;
            }
            else if(demo==3){move(1,Math.min(2,50-r));if(demo!=0&&r>=50)demo=4;}
            else if(demo==4){move(0,Math.min(6,length()+10-z));if(demo!=0&&z>=length()+10)demo=5;}
            else {move(1,Math.min(1,50-r));if(r>=50){stop();note="外圆加工完成";}}
        }else if(feed!=0){
            int i=Math.abs(feed)-1;
            double mm=RPM[speed]*advance()/1200.;
            if(bounded)mm=Math.min(mm,Math.abs(target-axis(i)));
            move(i,Math.signum(feed)*mm);
            if(feed!=0&&bounded&&Math.abs(target-axis(i))<.00001){
                feed=0;note="到达设定位置 · 进给停止";
            }
        }
    }
    // Subdivide each move so even a fast scroll cannot skip a sample or a shoulder.
    void move(int axis,double mm){
        try{advanceTool(axis,mm);}finally{flushSolid();}
    }
    private void advanceTool(int axis,double mm){
        if(axis==0&&saddle){refuse("床鞍已锁紧");return;}
        if(axis==3&&(!drill||locked)){refuse(!drill?"请先安装钻头":"套筒已锁紧");return;}
        if(axis!=3&&drill){refuse("钻孔模式 · 请操作 Q 或卸钻");return;}
        int count=Math.max(1,(int)Math.ceil(Math.abs(mm)*16));
        double start=axis(axis);
        for(int j=1;j<=count;j++){
            double old=axis(axis),v=Math.rint((start+mm*j/count)*1e6)/1e6;
            set(axis,v);
            String err=null;
            if(axis==3){
                int before=chips;
                if(q<0||q>150||tail-q<15||length()-(tail-q)>85)err="套筒或钻夹头行程限制";
                else if(v>old&&(err=Clearance.check(this,tool*90,false,3))==null&&tail-q<length())err=bore();
                if(chips>before)load(axis,0);
            }else if(tip()<(run&&loaded()?-5:tool==0?15:27)||tip()>640||z<0||z>680||radius()<-2||radius()>190||Math.abs(c)>75)
                err="卡盘间隙或滑板行程限制";
            else if((err=Clearance.check(this,tool*90,false,axis))==null&&loaded()){
                int before=chips;
                int i=Math.clamp((int)Math.round(tip()/DZ),0,out.length-1);
                double depth=axis==0&&tool!=1?out[i]*.001-radius():0;
                err=threading()&&nut()?threadStep():turn();
                if(chips>before)load(axis,depth);
            }
            if(err!=null){set(axis,old);refuse(err);if(err.contains("碰"))fail(err);return;}
            if(parted!=null){stop();note="已切断 · 取走落下的工件";return;}
        }
    }
    void set(int a,double v){switch(a){case 0->z=v;case 1->r=v;case 2->c=v;case 3->q=v;}}
    String bore(){
        double apex=tail-q,slope=Math.tan(Math.toRadians(POINT[point]*.5));
        int first=Math.max(0,(int)Math.floor(apex/DZ));
        for(int i=first;i<in.length;i++){
            int h=(int)Math.round(1000*Math.clamp((i*DZ-apex)*slope,0,DIA[bit]*.5));
            if(h<=in[i])continue;
            if(!run||reverse)return "钻孔需要主轴正转";
            if(h>root(i)-1000)return "钻孔余壁不足 1 mm";
        }
        for(int i=first;i<in.length;i++){
            int h=(int)Math.round(1000*Math.clamp((i*DZ-apex)*slope,0,DIA[bit]*.5));
            if(h>in[i]){in[i]=h;touch(i);}
        }
        return null;
    }
    // Lower envelope of the four tool outlines, evaluated in the tilted slide frame.
    static final double[][] EDGES={{0,0,16,10,12,22,.5,14},{-2,0,2,0,2,50,-2,50},
        {0,0,11.5,20,-11.5,20},{0,0,13,13,0,24,-13,13}};
    private final int[] pending=new int[N];
    String turn(){
        double x=tip(),h=radius(),co=Math.cos(rad()),si=Math.sin(rad());
        double[] edge=EDGES[tool];
        int lo=Math.max(0,(int)Math.floor((x-52)/DZ)),hi=Math.min(out.length-1,(int)Math.ceil((x+52)/DZ));
        if(lo>hi)return null;
        int split=-1;
        for(int i=lo;i<=hi;i++){
            double u=i*DZ-x,min=999;
            for(int a=0,b=edge.length-2;a<edge.length;b=a,a+=2){
                double l=edge[a]*co+edge[a+1]*si,t=edge[b]*co+edge[b+1]*si;
                if(u<Math.min(l,t)-1e-7||u>Math.max(l,t)+1e-7)continue;
                double y=edge[a+1]*co-edge[a]*si,w=edge[b+1]*co-edge[b]*si;
                min=Math.min(min,Math.abs(t-l)<1e-8?Math.min(y,w):y+(w-y)*(u-l)/(t-l));
            }
            int limit=(int)Math.round((h+min)*1000);
            pending[i]=Math.min(limit,out[i]);
            if(limit>=out[i])continue;
            if(!run||reverse)return "刀刃接触工件 · 请正转";
            if(i<120)return run&&tip()<=0?"刀片碰旋转卡爪":"卡盘保护区";
            if(limit<=in[i]){
                if(tool!=1&&!(tool==0&&deg==0&&length()-x<=2.01)&&i<out.length-1)return "即将切穿 · 请用切断刀";
                split=split<0?i:split;
            }
        }
        for(int i=lo;i<=hi;i++)if(pending[i]<out[i]){out[i]=Math.max(in[i],pending[i]);if(out[i]<=root(i))thread[i]=0;touch(i);}
        if(split>=0){
            flushSolid();
            int end=split;
            while(end<out.length&&out[end]<=in[end])end++;
            if(tool==1&&end+1<out.length){
                parted=new Cut();parted.out=Arrays.copyOfRange(out,end,out.length);
                parted.thread=Arrays.copyOfRange(thread,end,thread.length);parted.in=Arrays.copyOfRange(in,end,in.length);parted.changed=true;
            }
            if(solid!=null){
                if(parted!=null){
                    parted.solid=solid.slice(end*DZ,parted.length());
                    if(parted.solid==null)parted=null;
                }
                solid=solid.slice(0,(split-1)*DZ);
                if(solid==null){out=in=thread=new int[0];stop();return null;}
            }
            thread=Arrays.copyOf(thread,split);out=Arrays.copyOf(out,split);in=Arrays.copyOf(in,split);
        }
        return null;
    }
    void writePart(CompoundTag n){
        writeProfile(n);
        if(solid!=null)solid.save(n);
    }
    void writeProfile(CompoundTag n){
        n.putInt("PitchUm",125);n.putBoolean("Plate6",solid!=null&&!solid.round);
        n.putIntArray("Helix",thread.clone());n.putIntArray("Outer",out.clone());n.putIntArray("Inner",in.clone());n.putBoolean("Changed",changed);
    }
    boolean readPart(CompoundTag n){
        int[] a=n.getIntArray("Outer"),b=n.getIntArray("Inner");
        if(a.length<2||a.length>N||a.length!=b.length)return false;
        for(int i=0;i<a.length;i++)if(a[i]>(n.getBoolean("Plate6")?56000:40000)||a[i]<=b[i]||b[i]<0)return false;
        int[] h=n.getIntArray("Helix");
        if(h.length==0)h=new int[a.length];
        if(h.length!=a.length)return false;
        for(int i=0;i<h.length;i++)if(h[i]!=0&&(leadMicrons(h[i]>>>16)==0||(h[i]&65535)<=b[i]||(h[i]&65535)>a[i]))return false;
        if(!n.contains("PitchUm")){
            if(a.length>1041)return false;
            a=refine(a,false);b=refine(b,false);h=refine(h,true);
        }else if(n.getInt("PitchUm")!=125)return false;
        Billet shape=null;
        if(n.contains("Solid6")){
            if(n.contains("Turn6"))return false;
            shape=Billet.load(n);
            if(shape==null||Math.abs(shape.length-(a.length-1)*DZ)>.001)return false;
        }
        solid=shape;thread=h.clone();out=a.clone();in=b.clone();changed=solid!=null||n.getBoolean("Changed");return true;
    }
    static int[] refine(int[] old,boolean helix){
        int[] fresh=new int[2*old.length-1];
        for(int i=0;i<fresh.length;i++){
            int a=old[i/2],b=old[(i+1)/2];
            fresh[i]=helix?(a==b?a:0):(a+b)/2;
        }
        return fresh;
    }
    void write(CompoundTag n){
        writePart(n);
        n.putInt("Drive",shaft);n.putBoolean("Expanded",expanded);n.putBoolean("Saddle",saddle);
        n.putIntArray("Edges12",edges.clone());n.putInt("Missing",missing+1);n.putBoolean("Repair",repair);n.putDouble("Heat",heat);
        n.putInt("FeedAxis",feedAxis);n.putInt("Fixture",fixture);n.putBoolean("Open",door);n.putBoolean("TailLock",bodyLock);
        n.putInt("Chips",chips);n.putBoolean("HideChips",!showChips);
        n.putInt("System",system);n.putBoolean("Left",left);n.putInt("Pitch",pitch);n.putBoolean("Bounded",bounded);n.putDouble("Target",target);
        n.putIntArray("Controls",new int[]{speed,tool,bit,point,rate,feed,demo});
        n.putInt("Flags",(power?1:0)|(run?2:0)|(reverse?4:0)|(emergency?8:0)|(drill?16:0)|(locked?32:0)|(coolant?64:0));
        n.putDouble("Degrees",deg);n.putDouble("Tail",tail);n.putString("Note",note);
        for(int i=0;i<4;i++){n.putDouble("A"+i,axis(i));n.putDouble("Zero"+i,zero[i]);}
    }
    void read(CompoundTag n){
        shaft=Math.clamp(n.getInt("Drive"),0,7);expanded=n.getBoolean("Expanded");saddle=n.getBoolean("Saddle");
        int[] sharp=n.getIntArray("Edges12");
        for(int i=0;i<edges.length;i++)edges[i]=i<sharp.length?Math.clamp(sharp[i],0,100):0;
        missing=Math.clamp(n.getInt("Missing")-1,-1,4);repair=n.getBoolean("Repair");heat=n.getDouble("Heat");
        feedAxis=Math.clamp(n.getInt("FeedAxis"),1,2);
        fixture=Math.clamp(n.getInt("Fixture"),0,FIX.length-1);
        door=n.getBoolean("Open");bodyLock=n.getBoolean("TailLock");
        chips=n.getInt("Chips");showChips=!n.getBoolean("HideChips");
        bounded=n.getBoolean("Bounded");target=n.getDouble("Target");system=Math.clamp(n.getInt("System"),0,3);
        left=n.getBoolean("Left");pitch=Math.clamp(n.getInt("Pitch"),0,THREADS[system].length-1);
        if(!n.contains("System"))pitch=Math.max(0,Arrays.binarySearch(THREADS[0],LEAD[Math.min(pitch,LEAD.length-1)]));
        solid=null;out=in=thread=new int[0];changed=false;
        int[] a=n.getIntArray("Controls");
        if(a.length!=7){
            if(n.contains("Cut")&&n.getInt("Cut")>=0){
                blank();int steps=Math.clamp(n.getInt("Cut"),0,160);
                for(int i=N-1;i>(N-1)-1360*steps/160;i--)out[i]=28000;
                changed=steps>0;
            }
            return;
        }
        readPart(n);
        speed=a[0];tool=a[1];bit=a[2];point=a[3];rate=n.contains("Drive")?Math.clamp(a[4],0,44):new int[]{9,20,29,37,44}[Math.clamp(a[4],0,4)];feed=a[5];demo=a[6];
        int f=n.getInt("Flags");
        power=(f&1)!=0;run=(f&2)!=0;reverse=(f&4)!=0;emergency=(f&8)!=0;
        drill=(f&16)!=0;locked=(f&32)!=0;coolant=(f&64)!=0;
        deg=n.getDouble("Degrees");tail=n.getDouble("Tail");note=n.getString("Note");
        for(int i=0;i<4;i++){set(i,n.getDouble("A"+i));zero[i]=n.getDouble("Zero"+i);}
    }
}
