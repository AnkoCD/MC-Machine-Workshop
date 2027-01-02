package workshop.cds6150b;

import net.minecraft.nbt.CompoundTag;
import java.util.*;
import static java.lang.Math.*;

// X runs along the stock from the take-off end. The blade moves vertically.
// The stop reads the finished length on the centreline, excluding the kerf.
final class SawCut {
    enum Key { STOP, ANGLE, VISE, START, PAUSE, LIFT, SPEED, FEED, WATER, ESTOP, TAKE, UNLOAD, TOUCH, PUSH, ALIGN, MODE, REVERSE, FLIP, KEEP, DEPTH, GUIDE, BATCH, CYCLE, DATUM, JAW, QUARTER, ROLL }
    static final String[] NAMES={"定长手轮","斜切角度","虎钳手轮","启动 / 续锯","暂停","抬锯","带速","下降进给","冷却","急停 / 复位","取一件","全部卸料","运转中的锯带","送料手轮","靠尺","送料模式","调头","翻面","保留侧","限深","辅助线","批量件数","批量启动","端面基准","钳口开度","转 90°","绕轴角"};
    static final int[] SPEEDS={24,42,68},FEEDS={6,12,22};
    static final double KERF=2,HOME=112;
    Billet stock;
    int length=800,angle,speed=1,feed=1,heat;
    boolean clamped,run,raising,emergency,broken,water=true,done,cut;
    double height=HOME;
    String note="手持铁锭、铁块或工件右键装料";
    private int[] path;
    private List<SawSection.Piece> pieces;
    private SawSection.Grip grip;
    int depth,datum,batch=4,completed,batchCuts,received=-1,roll;
    int pending(){return received<0?output.size():received;}
    void resetBatch(){completed=0;batchCuts=0;}
    boolean free,keepRear,guides=true,automatic,batchCut;
    double position=80,limit,opening=112,travel,measured=Double.NaN;
    final ArrayDeque<Billet> output=new ArrayDeque<>();
    int maxStop(){return stock==null?2440:max(2440,(int)floor((span()-16)*10+1e-7));}
    double front(){return position;}
    double jawStart(){return front()+kerf()+margin()+1;}
    SawSection.Grip grip(){
        if(grip==null)grip=SawSection.grip(stock,jawStart(),roll);
        return grip;
    }
    double datumOffset(){
        if(stock==null)return 0;
        if(datum==0){
            double m=SawSection.centre(stock,keepRear);
            return keepRear?span()-m:m;
        }
        double value=datum==1?Double.POSITIVE_INFINITY:Double.NEGATIVE_INFINITY;
        for(int j=0;j<stock.h;j++){
            double x=SawSection.datum(stock,j,keepRear);
            if(!Double.isFinite(x))continue;
            double t=(keepRear?span()-x:x)+(keepRear?1:-1)*stock.y(j)*tan(radians());
            value=datum==1?min(value,t):max(value,t);
        }
        return value;
    }
    double target(){
        double shift=datumOffset();
        if(!Double.isFinite(shift))return Double.NaN;
        return keepRear?span()-setpoint()-kerf()-shift:setpoint()+shift;
    }
    void move(double pos){
        travel+=pos-position;position=pos;grip=null;path=null;pieces=null;opening=112;
    }
    boolean align(){
        double pos=target();if(!Double.isFinite(pos)){note="中心无可靠端面，请选长边或短边";return false;}
        move(pos);return true;
    }
    double grid(double x){
        double step=stock.steps==null?stock.dx:.25;
        return ceil(x/step-.5-1e-8)*step;
    }
    double estimate(){
        if(stock==null)return 0;
        if(datum==0){
            double sum=0;
            for(int j=stock.h/2-1;j<=stock.h/2;j++){
                double a=SawSection.datum(stock,j,keepRear);
                double b=grid(front()+stock.y(j)*tan(radians())+(keepRear?kerf():0));
                sum+=keepRear?a-b:b-a;
            }
            return sum*.5;
        }
        double v=datum==1?Double.NEGATIVE_INFINITY:Double.POSITIVE_INFINITY;
        for(int j=0;j<stock.h;j++){
            double a=SawSection.datum(stock,j,keepRear);if(!Double.isFinite(a))continue;
            double b=grid(front()+stock.y(j)*tan(radians())+(keepRear?kerf():0));
            double length=keepRear?a-b:b-a;
            v=datum==1?max(v,length):min(v,length);
        }
        return v;
    }
    double actual(Billet b){
        if(datum==0)return SawSection.centre(b,true)-SawSection.centre(b,false);
        double v=datum==1?Double.NEGATIVE_INFINITY:Double.POSITIVE_INFINITY;
        for(int j=0;j<b.h;j++){
            double len=SawSection.datum(b,j,true)-SawSection.datum(b,j,false);
            if(Double.isFinite(len))v=datum==1?max(v,len):min(v,len);
        }
        return v;
    }
    List<SawSection.Piece> parts(){
        if(pieces==null)pieces=SawSection.pieces(stock);
        return pieces;
    }
    void next(Billet b,double start){
        double pos=position-start,previousResult=measured;
        boolean oldFree=free;
        int oldLength=length,oldAngle=angle,oldRoll=roll;
        mount(b);measured=previousResult;length=oldLength;angle=oldAngle;free=oldFree;roll=oldRoll;
        if(free)move(pos);else if(!align()||!valid())move(pos);
        note=free?"原位保留 · 请送料":"检查余料及靠尺位置";
    }
    double radians(){return toRadians(angle*.1);}
    double kerf(){return KERF/cos(radians());}
    double setpoint(){return length*.1;}
    double span(){return stock==null?0:stock.length;}
    double rem(){return span()-front()-kerf();}
    double offset(){return stock==null?0:front()+kerf()*.5-span()*.5;}
    double edge(double z){return offset()+z*tan(radians());}
    double margin(){return stock==null?0:abs(tan(radians()))*stock.width*.5;}
    boolean parked(){return !run&&!raising&&height>=HOME;}
    boolean valid(){return stock!=null&&(roll==0||angle==0)&&front()+1e-7>=margin()+3&&rem()+1e-7>=margin()+14&&abs(stock.width*.5/cos(radians()))*Saw.K<132;}
    String status(){
        return broken?"锯带断裂":emergency?"已急停":raising?"回升中":run?"锯切中":done?"已切断":
            height<HOME?"已暂停":stock==null?"空机":clamped?"已夹紧":"待装夹";
    }
    void mount(Billet b){
        stock=b;roll=0;pieces=null;grip=null;path=null;opening=112;limit=0;measured=Double.NaN;clamped=done=cut=run=raising=false;height=HOME;heat=0;
        if(!align())move(setpoint());
        if(b!=null&&!valid()){
            angle=0;length=max(30,min(800,(int)floor(b.length*5)));
            if(!align()||!valid()){length=30;keepRear=false;datum=0;align();}
        }
        note=b==null?"已卸料":"已上料 · 调整定长和角度后夹紧";
    }
    // Only the narrow strip swept by the blade needs updating each tick.
    private boolean prepare(){
        if(!valid()||!grip().secure())return false;
        var b=stock.refine(front()-margin(),front()+kerf()+margin());
        if(b==null){note="切口过多，请先锯短";return false;}
        stock=b;
        boolean left=false,right=false;
        int[] list=new int[b.h*((int)ceil(kerf()/(b.steps==null?b.dx:.25))+2)];int n=0;int highest=0;
        for(int j=0;j<b.h;j++){
            double mid=edge(b.y(j)),lo=mid-kerf()*.5,hi=mid+kerf()*.5;
            for(int i=0;i<b.w;i++){
                int at=j*b.w+i;
                if(b.cells[at].length==0)continue;
                double x=b.x(i);
                if(x<lo-1e-8)left=true;
                else if(x>=hi-1e-8)right=true;
                else {list[n++]=at;highest=max(highest,Billet.top(b.cells[at]));}
            }
        }
        if(!left||!right)return false;
        if(roll!=0){
            var pose=new Rotary(roll*.1);highest=0;
            for(int n0=0;n0<n;n0++){
                int i=list[n0];int[] c=b.cells[i];
                double z=(pose.co<0?c[0]:Billet.top(c))-.5*b.zMax;
                highest=max(highest,(int)round(.5*b.zMax+b.y(i/b.w)*1000*pose.si+z*pose.co));
            }
        }
        if(height>=HOME)limit=depth==0?0:max(0,highest*.001-depth*.1);
        path=Arrays.copyOf(list,n);return true;
    }
    void command(Key k,int v){
        if(k==Key.GUIDE){guides=!guides;return;}
        if(k==Key.ESTOP||k==Key.PAUSE||k==Key.LIFT)automatic=false;
        if(k==Key.ESTOP){
            run=raising=false;
            if(emergency&&broken){note="手持新锯带右键更换";return;}
            emergency=!emergency;note=emergency?"已急停 · 再按复位":"复位完成 · 可续锯或抬锯";return;
        }
        if(emergency||broken){note=broken?"先更换锯带":"先复位急停";return;}
        if(k==Key.WATER){water=!water;note=water?"冷却开启":"冷却关闭";return;}
        if(k==Key.FEED){feed=floorMod(feed+Integer.signum(v),3);note="进给 "+FEEDS[feed]+" mm/s";return;}
        if(k==Key.PAUSE){run=false;note="锯带停止";return;}
        if(k==Key.LIFT){run=false;raising=height<HOME;note="抬锯后可松夹 · 已切的锯缝保留";return;}
        if(run||raising){note="先停车，等待回升";return;}
        if(k==Key.SPEED){speed=floorMod(speed+Integer.signum(v),3);note="带速 "+SPEEDS[speed]+" m/min";return;}
        if(done){note="取下前段或卸下两段";return;}
        if(k==Key.START){
            if(!clamped||stock==null){note="先上料并夹紧";return;}
            if(!prepare()){note="检查切口、局部夹持和网格容量";return;}
            run=true;note="自动下降 · 远离锯带";return;
        }
        if(height<HOME){note="先抬锯或续锯";return;}
        if(k==Key.VISE||k==Key.JAW){
            if(stock==null){note="请先上料";return;}
            if(!clamped&&!free&&!Double.isFinite(target())){note="当前端面缺失，请换基准或手动送料";return;}
            if(!clamped&&!valid()){note="前段至少 3 mm，后段至少留 14 mm 夹持";return;}
            if(k==Key.JAW){
                opening=Math.clamp(opening-v*.1,grip().opening(),112);
                if(opening>grip().opening()+1e-6){clamped=false;note="开口 "+Billet.fmt(opening)+" mm";return;}
                if(clamped)return;
            }
            if(!clamped&&!grip().secure()){note="两侧连续接触不足 6 mm，请换位或调头";return;}
            clamped=!clamped;opening=clamped?grip().opening():112;
            note=clamped?"已夹紧 · 局部 "+Billet.fmt(opening)+" mm":"已松夹";return;
        }
        if(clamped){note="先松开虎钳";return;}
        if(k==Key.DEPTH){depth=Math.clamp(v,0,800);note=depth==0?"全切":"自最高接触点限深";return;}
        if(k==Key.BATCH){batch=Math.clamp(v,1,64);resetBatch();return;}
        if(k==Key.MODE){free=!free;note=free?"自由送料 · 取件保留原位":"快捷送料";return;}
        if(k==Key.PUSH){
            if(stock==null)return;
            double t=target();
            if(!Double.isFinite(t)){note="请重选端面基准";return;}
            double p=front()+v*.1;
            if(p>t+1e-6||p< -kerf()-1e-6){note="到达挡尺或退料极限";return;}
            free=true;move(p);note="送料至 "+Billet.fmt(front())+" mm";return;
        }
        if(k==Key.ANGLE&&roll!=0&&v!=0){note="请将绕轴角归零后再斜切";return;}
        if(k==Key.ROLL||k==Key.QUARTER&&stock!=null&&stock.round){
            if(stock==null||!stock.round||angle!=0){note="绕轴角适用于直切圆料";return;}
            roll=floorMod(k==Key.ROLL?v:roll+900,3600);grip=null;path=null;
            note="绕轴 "+Billet.fmt(roll*.1)+"° · 原始网格保留";return;
        }
        if(k==Key.FLIP||k==Key.REVERSE||k==Key.QUARTER){
            if(stock==null)return;
            if(k==Key.QUARTER){
                if(!rotate()){note="90° 仅支持网格对齐、截面可交换的直料";return;}
            }else if(k==Key.FLIP)stock.flip();else {stock.endForEnd();roll=floorMod(-roll,3600);}
            grip=null;path=null;cut=true;
        }
        if(k==Key.KEEP)keepRear=!keepRear;
        if(k==Key.DATUM)datum=(datum+1)%3;
        if(k==Key.STOP||k==Key.KEEP||k==Key.DATUM||k==Key.ANGLE)measured=Double.NaN;
        if(k==Key.STOP)length=Math.clamp(v,30,maxStop());
        if(k==Key.ANGLE)angle=Math.clamp(v,-450,450);
        if(k==Key.ALIGN||!free||k==Key.KEEP||k==Key.DATUM){
            if(!align())return;
        }else if(front()>target())move(target());
        grip=null;path=null;
        note=stock!=null&&!valid()?"前段至少 3 mm，余料至少 14 mm":"定位完成";
    }
    // An exact quarter turn is possible when every vertical interval ends on the same lattice.
    boolean rotate(){
        Billet b=stock;if(b.width>80||abs(b.dy-.25)>1e-7||b.zMax%500!=0)return false;
        for(int[] a:b.cells)for(int z:a)if(z%250!=0)return false;
        var dest=new Billet(b.length,b.height,b.width,b.round,b.w);
        dest.steps=b.steps==null?null:b.steps.clone();
        dest.craft=b.craft.copy();
        // A side-facing centre punch is no longer a vertical drilling datum.
        Billet.clearPoint(dest.craft,"Mark");Billet.clearPoint(dest.craft,"Thread");
        int[] work=new int[b.h+2];
        for(int i=0;i<b.w;i++)for(int j=0;j<dest.h;j++){
            int at=b.zMax-250*j-125,n=0;boolean inside=false;
            for(int r=0;r<b.h;r++){
                int[] c=b.cells[r*b.w+i];boolean here=false;
                for(int k=0;k<c.length;k+=2)if(c[k]<=at&&c[k+1]>at){here=true;break;}
                if(here!=inside){work[n++]=r*250;inside=here;}
            }
            if(inside)work[n++]=dest.zMax;
            dest.cells[j*b.w+i]=n==0?Billet.EMPTY:Arrays.copyOf(work,n);
        }
        stock=dest;dest.changed=true;return true;
    }
    boolean tick(){
        if(emergency||broken)return false;
        if(raising){
            height=min(HOME,height+3);
            if(height==HOME){
                raising=false;
                if(cut&&!done&&stock!=null&&parts().size()>1){
                    done=true;measured=actual(side(!keepRear));
                }
                if(done){clamped=false;opening=112;}
                note=done?"已锯断 · 取件或全部卸料":"锯架已回到上限";
            }
            return false;
        }
        if(!run)return false;
        if(!clamped||stock==null||!valid()||path==null&&!prepare()){
            run=false;note="检查装夹和尺寸";return false;
        }
        height=max(limit,height-(height>stock.height+2?2:FEEDS[feed]*.05));
        return finishTick(sweep());
    }
    boolean sweep(){
        int y=(int)Math.round(height*1000);
        boolean chips=false;
        // Intersect the moving half-space with the original columns. Turning the stock
        // changes only the pose; never sample a rotated mesh back into the billet.
        Rotary pose=roll==0?null:new Rotary(roll*.1);
        for(int i:path){
            int[] a=stock.cells[i];
            int low=y,high=stock.zMax;
            if(pose!=null){
                double mid=.5*stock.zMax;
                double z=y-mid-1000*stock.y(i/stock.w)*pose.si;
                if(y==0)low=0;
                else if(pose.co==0){if(z>1e-7)continue;low=0;}
                else {
                    int h=(int)Math.clamp(round(mid+z/pose.co),0L,(long)stock.zMax);
                    if(pose.co>0)low=h;else{low=0;high=h;}
                }
            }
            int[] after=Billet.subtract(a,low,high);
            if(!Arrays.equals(a,after)){stock.cells[i]=after;chips=true;}
        }
        if(chips){pieces=null;stock.dirty();stock.changed=true;cut=true;}
        return chips;
    }
    boolean finishTick(boolean chips){
        if(height<=limit){
            pieces=null;
            done=parts().size()>1;raising=true;run=false;heat=0;path=null;
            if(done)measured=actual(side(!keepRear));
            note=done?"已分件 · 自动回升":parts().isEmpty()?"碎片过多 · 保留实体":"仍相连 · 限深回升";
        }else{
            heat=Math.clamp(heat+(chips&&!water&&feed==2&&speed==0?2:-2),0,100);
            if(heat>=100){run=false;broken=emergency=true;note="锯带断裂 · 更换锯带后复位";}
            else if(heat>=50)note="负载过高 · 开冷却或减小进给";
            else note="自动下降 · 远离锯带";
        }
        return chips;
    }
    // Preserve every non-empty material interval, including bores and slots.
    // The two bounding boxes can overlap in X for a miter cut.
    Billet side(boolean front){
        if(!done||stock==null)return null;
        var list=parts();if(list.size()<2)return null;
        return (front?list.getFirst():list.getLast()).billet();
    }
    void save(CompoundTag tag){save(tag,false,false);}
    void save(CompoundTag tag,boolean live,boolean delta){
        if(live)tag.putBoolean("Live9",true);
        if(delta)tag.putBoolean("Delta9",true);
        else if(stock!=null)stock.save(tag);
        tag.putInt("Cuts9",batchCuts);tag.putInt("Roll9",roll);
        tag.putIntArray("Saw",new int[]{length,angle,speed,feed,heat});
        tag.putDouble("Blade",height);
        tag.putInt("State",(clamped?1:0)|(run?2:0)|(raising?4:0)|(emergency?8:0)|(broken?16:0)|
            (water?32:0)|(done?64:0)|(cut?128:0));
        tag.putString("Status",note);
        tag.putBoolean("BatchCut9",batchCut);tag.putBoolean("Auto9",automatic);
        tag.putDouble("Position9",position);tag.putDouble("Limit9",limit);
        tag.putDouble("Travel9",travel);tag.putDouble("Jaw9",opening);
        if(Double.isFinite(measured))tag.putDouble("Measured9",measured);
        tag.putIntArray("Plan9",new int[]{depth,datum,free?1:0,keepRear?1:0,guides?1:0,batch,completed,output.size()});
        if(live)return;
        int i=0;
        for(Billet b:output){var item=new CompoundTag();b.save(item);tag.put("Out9_"+i++,item);}
    }
    void read(CompoundTag tag){
        int[] v=tag.getIntArray("Saw");if(v.length!=5)return;
        boolean delta=tag.getBoolean("Delta9");
        if(!delta)stock=Billet.load(tag);
        path=null;roll=stock!=null&&stock.round?floorMod(tag.getInt("Roll9"),3600):0;received=-1;batchCuts=Math.clamp(tag.getInt("Cuts9"),0,64);
        length=Math.clamp(v[0],30,maxStop());angle=Math.clamp(v[1],-450,450);
        speed=Math.clamp(v[2],0,2);feed=Math.clamp(v[3],0,2);heat=Math.clamp(v[4],0,100);
        height=Math.clamp(tag.getDouble("Blade"),0,HOME);
        int f=tag.getInt("State");clamped=(f&1)!=0;run=(f&2)!=0;raising=(f&4)!=0;
        emergency=(f&8)!=0;broken=(f&16)!=0;water=(f&32)!=0;done=(f&64)!=0;cut=(f&128)!=0;
        note=tag.getString("Status");
        pieces=null;grip=null;output.clear();automatic=false;
        int[] plan=tag.getIntArray("Plan9");
        batchCut=tag.getBoolean("BatchCut9");
        position=setpoint();opening=clamped?0:112;
        if(plan.length==8){
            position=tag.getDouble("Position9");limit=tag.getDouble("Limit9");travel=tag.getDouble("Travel9");opening=tag.getDouble("Jaw9");
            measured=tag.contains("Measured9")?tag.getDouble("Measured9"):Double.NaN;
            depth=Math.clamp(plan[0],0,800);datum=Math.clamp(plan[1],0,2);free=plan[2]!=0;keepRear=plan[3]!=0;guides=plan[4]!=0;
            batch=Math.clamp(plan[5],1,64);completed=Math.clamp(plan[6],0,batch);
            if(tag.getBoolean("Live9")){
                received=Math.clamp(plan[7],0,8);automatic=tag.getBoolean("Auto9");
                if(delta&&tag.getBoolean("Sweep9")&&stock!=null&&prepare())sweep();
                return;
            }
            for(int i=0;i<min(12,plan[7]);i++){
                Billet b=Billet.load(tag.getCompound("Out9_"+i));if(b!=null)output.add(b);
            }
        }
    }
}
