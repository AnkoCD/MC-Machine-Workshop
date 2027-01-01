package workshop.cds6150b;

import static java.lang.Math.*;
import static workshop.cds6150b.Milling.Key.*;
import workshop.cds6150b.Milling.Key;
import net.minecraft.nbt.CompoundTag;

// All editable lengths are in micrometres. Division angles are calculated from
// the original datum, never by resampling the solid or adding rounded increments.
final class IndexHead {
    final Milling s;
    static final String[] NAMES={"分度头","A 角度","等分数","分度手柄","槽心 X","总长","槽宽","槽深","槽数",
        "孔心 X","偏移 Y","孔数","中心 X","长度","对边","中心 X","齿宽","齿数","铣键槽","钻通孔","铣六方","铣齿轮"};
    static final int[] DEFAULT={0,0,6,0,43000,64000,10000,4000,1,0,0,1,40000,48000,48000,115000,30000,18};
    static final String[] JOB={"","键槽","通孔","六方","直齿轮"};
    int[] values=DEFAULT.clone();
    double angle,origin,radius,start,end,floor;
    int mode,pass,total;
    Rotary transform=new Rotary(0);
    double[][] flank;
    IndexHead(Milling owner){s=owner;}
    static String name(Key key){return NAMES[key.ordinal()-HEAD.ordinal()];}
    static boolean count(Key key){return key==DIVIDE||key==SLOT_N||key==HOLE_N||key==TEETH;}
    int get(Key key){return values[key.ordinal()-HEAD.ordinal()];}
    double mm(Key key){return .001*get(key);}
    void set(Key key,int v){values[key.ordinal()-HEAD.ordinal()]=v;}
    void orient(double degrees){
        angle=degrees-360*floor(degrees/360);
        if(angle<1e-9||angle>360-1e-9)angle=0;
        transform=new Rotary(angle);
        set(ANGLE,(int)round(angle*1000)%360000);
    }
    void reset(){
        values=DEFAULT.clone();orient(0);cancel();
        if(!s.shaft())return;
        double half=s.stock.length/2,width=min(30,max(2,half*.5));
        set(GEAR_X,(int)round((half-width/2)*1000));set(GEAR_L,(int)round(width*1000));
        double x=min(43,half*.33);
        set(SLOT_X,(int)round(x*1000));set(HEX_X,get(SLOT_X));
        set(SLOT_L,(int)round(min(64,half*.65)*1000));set(HEX_L,min(48000,get(SLOT_L)));
        set(FLATS,(int)floor(diameter(x)*.86)*1000);
    }
    boolean mounted(){return s.shaft()&&s.fixture==4;}
    void cancel(){mode=pass=total=0;flank=null;}
    double diameter(double x){
        Billet b=s.stock;if(b==null||abs(x)>b.length*.5+.00001)return 0;
        if(b.profile!=null){
            int[] a=b.profile.getIntArray("Outer");
            return .002*a[Math.clamp((int)round((x+b.length*.5)/Cut.DZ),0,a.length-1)];
        }
        return b.height;
    }
    int inside(double x){
        if(s.stock.profile==null)return 0;
        int[] a=s.stock.profile.getIntArray("Inner");
        return a[Math.clamp((int)round((x+s.stock.length*.5)/Cut.DZ),0,a.length-1)];
    }
    boolean editable(){return !s.run&&s.feed==0&&s.demo==0&&!s.estop&&s.shaft();}
    void command(Key k,int v){
        if(!editable()){s.note="装夹圆轴并停车，解除急停";return;}
        if(!s.clear()){s.note="请先退刀归位";return;}
        if(k==HEAD){
            if(s.p[2]>-25||s.p[3]!=0||s.tilt!=0){s.note="铣头回正并退刀归位";return;}
            s.fixture=mounted()?3:4;orient(0);
            s.note=mounted()?"已安装分度头 · A 0°":"已换回 V 形支承";return;
        }
        if(!mounted()){s.note="请先安装分度头";return;}
        if(k==ANGLE||k==STEP_A){
            orient(k==ANGLE?v*.001:angle+signum(v)*360./get(DIVIDE));
            s.note="分度锁定 · A "+Billet.fmt(angle)+"°";return;
        }
        if(k.ordinal()>=SLOTS.ordinal()){launch(k);return;}
        boolean ok=switch(k){
            case DIVIDE->v>=1&&v<=360;
            case TEETH->v>=8&&v<=48;
            case SLOT_N,HOLE_N->v>=1&&v<=24;
            case SLOT_W->v>=2000&&v<=24000;
            case SLOT_D->v>=100&&v<=24000;
            case SLOT_X,HOLE_X,HEX_X,GEAR_X->abs((long)v)<=130000;
            case HOLE_Y->abs((long)v)<=40000;
            case FLATS->v>=2000&&v<=80000;
            default->v>=1000&&v<=260000;
        };
        if(ok){set(k,v);s.note=name(k)+" "+(count(k)?""+v:Billet.fmt(v*.001)+" mm");}
        else s.note=name(k)+" 超出范围";
    }
    void launch(Key key){
        if(!s.power||s.locks!=0||s.reverse||s.shift||s.select||s.missing>=0){
            s.note="检查电源、正转、轴锁和变速手柄";return;
        }
        boolean hole=key==HOLES,slot=key==SLOTS,hex=key==HEX;
        double x=mm(hole?HOLE_X:slot?SLOT_X:hex?HEX_X:GEAR_X);
        double length=hole?12:mm(slot?SLOT_L:hex?HEX_L:GEAR_L);
        double l=x-length*.5,r=x+length*.5,R=diameter(x)*.5;
        if(R<=0||l< -s.stock.length*.5+18||r>s.stock.length*.5+.00001){
            s.note="越界 · 左端留 18 mm，右端不越过轴端";return;
        }
        int n=hole?get(HOLE_N):slot?get(SLOT_N):hex?6:get(TEETH);
        double bottom=hole?-R:slot?R-mm(SLOT_D):hex?mm(FLATS)*.5:R-4.5*R/(n+2);
        if(slot&&(length<mm(SLOT_W)||bottom<=0||2*sqrt(max(0,R*R-bottom*bottom))<mm(SLOT_W))){
            s.note="槽长须不小于槽宽，检查槽深和轴径";return;
        }
        if(slot&&n>1&&2*bottom*tan(PI/n)<mm(SLOT_W)){s.note="键槽重叠 · 减少槽数或宽度";return;}
        if(hole&&(abs(mm(HOLE_Y))+6>=R||l< -s.stock.length*.5+32||r>s.stock.length*.5-8)){
            s.note="孔离轴边或夹具过近";return;
        }
        if(hex&&bottom>R*cos(PI/6)+1e-6){s.note="最大对边 "+Billet.fmt(R*sqrt(3))+" mm";return;}
        if(key==GEAR&&2*R/(n+2)<.85){s.note="齿距过小，请减少齿数";return;}
        for(double u=l+.0625;u<r;u+=.125){
            if(abs(diameter(u)*.5-R)>.05){s.note="加工范围跨越台阶，请调整 X 和长度";return;}
            if(!hole&&bottom<inside(u)*.001+.5){s.note="剩余壁厚不足";return;}
        }
        double deep=s.thickness()*.5-bottom;
        if(!hole&&deep>46){s.note="刀柄间隙不足";return;}
        s.park();s.tilt=0;s.tool=hole?3:slot?1:hex?2:1;s.rate=9;s.rpm=12;
        mode=key.ordinal()-SLOTS.ordinal()+1;pass=0;total=n;origin=angle;radius=R;
        start=hole?x:slot?l+mm(SLOT_W)*.5:l;
        end=hole?x:slot?r-mm(SLOT_W)*.5:r;
        floor=bottom;
        if(mode==4)flank=Rotary.flanks(total,radius);
        s.demo=30;s.run=true;progress();
    }
    double span(boolean drill){
        // A centred through hole already cuts the opposite face.
        return drill&&get(HOLE_Y)==0?180:360;
    }
    void progress(){
        s.note=JOB[mode]+"  "+(pass+1)+" / "+total+"   A "+Billet.fmt(angle)+"°";
    }
    boolean go(int axis,double dest,double step){
        double delta=Math.clamp(dest-s.p[axis],-step,step);
        if(abs(delta)>1e-7)s.move(axis,delta,false);
        return s.demo>=30&&abs(dest-s.p[axis])<1e-6;
    }
    void tick(){
        if(mode==0||!mounted()){s.stop();return;}
        boolean hole=mode==2,forming=mode>=3;
        double deep=s.thickness()*.5-floor;
        switch(s.demo){
            case 30->{
                orient(origin+span(hole)*pass/total);progress();
                s.p[0]=start;s.p[1]=hole?mm(HOLE_Y):0;s.p[2]=-35;s.p[3]=0;
                s.demo=31;
            }
            case 31->{
                if(forming){s.p[2]=min(deep,s.p[2]+6);if(s.p[2]>=deep)s.demo=32;}
                else if(go(2,hole?max(-3,s.thickness()-61):deep,2))s.demo=32;
            }
            case 32->{
                if(forming){
                    double x=s.p[0],next=min(end,x+3);
                    if(transform.form(s.stock,x,next,floor,flank))s.chip++;
                    s.p[0]=next;
                    if(next>=end)s.demo=33;
                }else if(hole?go(3,s.thickness()+5-s.p[2],1.5):go(0,end,1.5))s.demo=33;
            }
            case 33->{
                if(hole&&!go(3,0,3))return;
                if(forming){s.p[2]=max(-35,s.p[2]-8);if(s.p[2]>-35)return;}
                else if(!go(2,-35,4))return;
                if(++pass<total)s.demo=30;
                else{
                    String done=JOB[mode]+"完成 · "+total+" 次分度";
                    orient(origin);s.stop();s.note=done;
                }
            }
            default->s.stop();
        }
    }
    void save(CompoundTag n){
        n.putIntArray("IndexSettings",values.clone());
        n.putDouble("IndexA",angle);n.putDouble("IndexOrigin",origin);
        n.putIntArray("IndexJob",new int[]{mode,pass,total});
        n.putDouble("IndexR",radius);n.putDouble("IndexStart",start);n.putDouble("IndexEnd",end);n.putDouble("IndexFloor",floor);
    }
    void read(CompoundTag n){
        int[] v=n.getIntArray("IndexSettings"),job=n.getIntArray("IndexJob");
        values=v.length==DEFAULT.length?v:DEFAULT.clone();
        orient(n.getDouble("IndexA"));cancel();
        if(s.demo<30)return;
        if(!mounted()||job.length!=3||job[0]<1||job[0]>4||job[1]<0||job[1]>=job[2]||job[2]>48){
            s.stop();return;
        }
        mode=job[0];pass=job[1];total=job[2];
        radius=n.getDouble("IndexR");origin=n.getDouble("IndexOrigin");start=n.getDouble("IndexStart");
        end=n.getDouble("IndexEnd");floor=n.getDouble("IndexFloor");
        if(mode==4)flank=Rotary.flanks(total,radius);
    }
}
