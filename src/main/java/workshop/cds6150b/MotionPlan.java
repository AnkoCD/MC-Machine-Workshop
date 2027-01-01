package workshop.cds6150b;

import java.util.Arrays;
import java.util.List;
import static workshop.cds6150b.Milling.Key.*;

/** One cached trial per screen. A trial has no machine, inventory or network access. */
final class MotionPlan {
    static Billet copyBillet(Billet old){
        if(old==null)return null;
        var n=new Billet(old.length,old.width,old.height,old.round,old.w);
        n.steps=old.steps==null?null:old.steps.clone();n.standard=old.standard;
        n.profile=old.profile==null?null:old.profile.copy();
        n.craft=old.craft.copy();n.changed=old.changed;
        // Column intervals are immutable throughout the machining kernel.
        System.arraycopy(old.cells,0,n.cells,0,old.cells.length);
        return n;
    }

    String note="请先装料";
    Cut turned;
    Milling milled;
    private Object key;
    private boolean fresh(Object... fields){
        var next=List.of(fields);
        if(next.equals(key))return false;
        key=next;turned=null;milled=null;return true;
    }
    static double number(String input){
        try{
            double x=Double.parseDouble(input);
            if(Math.abs(x)<=1000)return Math.round(x*1000)*.001;
        }catch(NumberFormatException ignored){}
        return Double.NaN;
    }
    static String step(String axes,int axis,double mm){
        return axes.charAt(axis)+" "+(mm>=0?"+":"")+Billet.fmt(mm)+" mm";
    }
    void turn(Cut s,int a,double delta,boolean example){
        if(!s.loaded()){note="请先装料";key=null;turned=null;return;}
        // Authoritative position and stock arrays are replaced by sync packets.
        // A bounded job still ends at the same location. Keep the end solid
        // and compare it with the latest stock rather than replaying each tick.
        if(s.demo!=0){
            if(!fresh("latheDemo",s,s.length(),s.fixture))return;
        }else if(s.run&&s.feed!=0&&s.bounded&&Math.abs(s.target-s.axis(a)-delta)<1e-6){
            if(!fresh("latheGoal",s,s.length(),s.tool,s.bit,s.feed,s.target,s.fixture))return;
        }else if(!fresh(s.out,s.solid==null?-1:s.solid.version,s.chips,s.z,s.r,s.c,s.q,s.deg,s.tail,s.tool,s.bit,s.point,
            s.fixture,s.drill,s.locked,s.saddle,s.pitch,s.shaft,s.system,s.left,s.expanded,s.feed,s.demo,a,delta,example,
            Arrays.hashCode(s.out),Arrays.hashCode(s.in),Arrays.hashCode(s.thread)))return;
        if(!Double.isFinite(delta)){note="输入目标尺寸后显示待切区";return;}
        Cut t=new Cut();
        t.z=s.z;t.r=s.r;t.c=s.c;t.q=s.q;t.deg=s.deg;t.tail=s.tail;t.tool=s.tool;t.bit=s.bit;t.point=s.point;
        t.fixture=s.fixture;t.drill=s.drill;t.locked=s.locked;t.saddle=s.saddle;t.pitch=s.pitch;
        t.shaft=s.shaft;t.system=s.system;t.left=s.left;t.expanded=s.expanded;t.feed=s.feed;
        t.out=s.out.clone();t.in=s.in.clone();t.thread=s.thread.clone();t.solid=copyBillet(s.solid);
        if(example){
            if(s.demo==0)t.control(Cut.Act.DEMO,1);
            else {t.run=true;t.demo=s.demo;}
            if(t.demo==0){note=t.note;return;}
            for(int i=0;i<640&&t.demo!=0;i++)t.tick();
            note="外圆示范 · 悬停 ± 或按 G 试走";
        }else{
            t.run=true;
            t.move(a,delta);
            note=s.bounded&&s.feed!=0?"定点进给 · 剩余切削":step("ZXCQ",a,delta);
            if(Math.abs(t.axis(a)-s.axis(a)-delta)>.00001&&t.parted==null)note=t.note;
        }
        if(t.crash){note=t.note;return;}
        if(t.chips==0)note+=" · 无切除，悬停 ± 或按 G";
        else if(t.parted!=null)note+=" · 绿色为切下段";
        else note+=" · 金色待车削";
        turned=t;
    }
    private static Milling copy(Milling s){
        Milling m=new Milling();
        System.arraycopy(s.p,0,m.p,0,4);
        m.fixture=s.fixture;m.tool=s.tool;m.locks=s.locks;m.tilt=s.tilt;
        m.head.values=s.head.values.clone();m.head.orient(s.head.angle);
        return m;
    }
    void mill(Milling s,int a,double delta,Milling.Key example){
        var b=s.stock;
        if(b==null){key=null;milled=null;note="请先装料";return;}
        boolean cycle=s.run&&s.demo>0&&s.demo<30;
        if(cycle){
            example=s.demo>=21?CROSS:DEMO;
            if(!fresh("millDemo",s,b.length,b.width,b.height,example,s.slotStart,s.slotEnd,s.slotDepth,s.crossX))return;
        }else if(s.run&&s.feed!=0&&s.bounded&&Math.abs(s.goal-s.p[a]-delta)<1e-6){
            if(!fresh("millGoal",s,b.length,b.width,b.height,s.head.angle,s.fixture,s.tool,s.feed,s.goal))return;
        }else if(!fresh(b,b.version,s.head.angle,s.fixture,s.tool,s.locks,s.tilt,s.p[0],s.p[1],s.p[2],s.p[3],
            s.demo,s.head.mode,s.head.get(SLOT_W),a,delta,example==null?"":example))return;
        if(!Double.isFinite(delta)){note="输入目标坐标后显示待切区";return;}
        Milling t=copy(s);t.stock=copyBillet(b);
        if(example!=null){
            if(cycle){
                t.run=true;t.demo=s.demo;t.slotStart=s.slotStart;t.slotEnd=s.slotEnd;
                t.slotDepth=s.slotDepth;t.crossX=s.crossX;
            }else t.control(example,1);
            if(t.demo==0){note=t.note;return;}
            for(int i=0;i<900&&t.demo!=0;i++)t.tick(0);
            note=example==CROSS?"钻横孔":s.shaft()?"铣键槽":"双槽示范";
        }else{
            t.run=true;t.move(a,delta,false);
            note=s.bounded&&s.feed!=0?"定点进给 · 剩余切削":step("XYZQ",a,delta);
            if(Math.abs(t.p[a]-s.p[a]-delta)>.00001)note=t.note;
        }
        if(t.crash||t.stock==null){note=t.note;return;}
        if(t.stock.version==0)note+=" · 无切除，悬停 ± 或按 G";
        else if(example!=null&&!cycle)note+=" · 悬停 ± 或按 G 试走";
        milled=t;
    }
    // For indexing the diagram is one cross-section. Apply the actual cutters
    // to just that column, in stock coordinates, for every remaining division.
    void indexed(Milling s,Milling.Key job,double x){
        var b=s.stock;var h=s.head;
        if(!fresh("index",b,b.version,s.fixture,h.angle,h.origin,h.mode,h.pass,Arrays.hashCode(h.values),job,x))return;
        Milling t=copy(s);t.stock=b;var a=t.head;
        a.launch(job);
        if(a.mode==0){note=t.note;return;}
        boolean active=h.mode==a.mode;
        int first=active?h.pass:0;
        var slice=new Billet(.25,b.width,b.height,true,1);
        int col=b.col(x);
        for(int j=0;j<b.h;j++)slice.cells[j]=b.cells[j*b.w+col];
        t.stock=slice;t.fixture=4;t.scratch();t.run=true;
        boolean hole=job==HOLES;
        t.p[0]=hole?x-b.x(col):0;t.p[1]=hole?a.mm(HOLE_Y):0;
        t.p[2]=hole?b.height+5:b.height*.5-a.floor;
        for(int n=first;n<a.total;n++){
            var r=new Rotary((active?h.origin:h.angle)+a.span(hole)*n/a.total);
            if(job==GEAR||job==HEX)r.form(slice,-slice.length*.5,slice.length*.5,a.floor,a.flank);
            else if(r.sweep(t,2)<0){note="该截面刀柄干涉";return;}
        }
        a.orient(h.angle);milled=t;
        note=IndexHead.name(job)+" · X "+Billet.fmt(x)+" mm 截面 · "+a.total+" 等分";
    }
}
