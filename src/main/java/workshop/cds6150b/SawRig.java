package workshop.cds6150b;

import net.minecraft.world.phys.Vec3;
import org.joml.Intersectionf;
import org.joml.Vector3f;
import static workshop.cds6150b.Saw.*;
import static workshop.cds6150b.SawCut.Key.*;
import static java.lang.Math.*;

// Rendering and ray picking share the same moving assembly.
class SawRig extends Rig {
    static final int NAVY=0x264453,BLUEGREY=0x406475,INK=0x17262e,AMBER=0xf29b21,
        PAINT=0xffb635,RUST=0xa45317,MINT=0x64efd2,WHITE=0xedf3ed;
    SawCut.Key part,selected;
    static SawCut.Key pick(Saw.Drive d,Vec3 eye,Vec3 look,double reach){
        var r=new SawRig();r.picking=true;
        r.eye=d.local(eye.subtract(d.getBlockPos().getBottomCenter())).toVector3f();
        r.ray=d.local(look).toVector3f();r.nearest=(float)reach;
        r.build(d.s,d.rotation);return r.selected;
    }
    @Override void tri(Vector3f a,Vector3f b,Vector3f c){
        float t=Intersectionf.intersectRayTriangle(eye,ray,a,b,c,1e-7f);
        if(t>=0&&t<nearest){nearest=t;selected=part;}
    }
    void button(SawCut.Key k,double x,double y,int color,String title,boolean lit){
        part=k;
        drum(x,y,260,24,6,lit?MINT:INK);
        drum(x,y,266,19,6,CHROME);drum(x,y,272,16,lit?4:10,color);
        label(title,x,y-30,264,1.48f,0xff193440);part=null;
    }
    void knob(SawCut.Key k,double x,double y,int index,String title){
        part=k;drum(x,y,260,24,6,IRON);drum(x,y,266,20,12,INK);
        var old=push(x,y,279);m.rotateZ((float)(1-index)*.8f);
        box(0,0,0,11,37,8,BLACK);box(0,11,5,4,12,3,WHITE);m=old;
        label(title,x,y-31,264,1.42f,0xff193440);part=null;
    }
    static double bedReach(SawCut s){return s.angle==0?280:204;}
    void stand(SawCut s){
        for(int side:new int[]{-1,1}){
            for(int z:new int[]{-121,121}){
                upright(426*side,0,z,34,34,14,BLACK);
                upright(426*side,14,z,19,19,14,STEEL);
            }
            box(419*side,124,0,164,196,302,NAVY);
            box(419*side,118,150,135,150,12,BLUEGREY);
            for(int j=0;j<6;j++)box(419*side,128+j*9,157,90,4,4,INK);
            box(419*side,47,0,172,18,310,INK);
        }
        box(0,137,0,702,155,265,NAVY);
        box(0,133,134,535,103,9,INK);
        box(0,174,140,520,4,3,AMBER);
        label("HB 260    /    HORIZONTAL BAND SAW",0,151,141,2.18f,0xffeef7f2);
        label("T W I N    C O L U M N",0,108,141,1.64f,0xff90b6bb);
        box(0,223,0,1080,30,388,INK);box(0,239,0,1070,9,380,IRON);
        for(int z:new int[]{-189,189})box(0,249,z,1082,27,12,BLUEGREY);
        for(int x:new int[]{-535,535})box(x,249,0,12,27,386,BLUEGREY);
        // Turntable, rollers, moving back jaw and adjustable length stop.
        upright(0,243,0,192,192,23,NAVY);
        for(int i=-9;i<=9;i++){
            var old=push(0,267,0);m.rotateY((float)toRadians(i*5));
            box(0,1,182,2,2,i%3==0?17:8,i==0?RED:CHROME);m=old;
        }
        var root=push(0,0,0);m.rotateY((float)(PI/2-s.radians()));
        // Retract the end extensions before swinging the vise. The whole
        // rotating deck stays inside the column feet at either 45° stop.
        double reach=bedReach(s);
        part=ANGLE;box(0,270,0,2*reach,7,206,IRON);
        for(int side:new int[]{-1,1})box(0,276,side*100,2*reach,15,9,NAVY);
        if(s.angle==0&&s.stock!=null&&s.stock.length>260)
            for(int side:new int[]{-1,1})for(int z:new int[]{-100,100})box(326*side,268,z,96,15,9,NAVY);
        int rollers=s.angle==0&&s.stock!=null&&s.stock.length>260?11:s.angle==0?8:6;
        for(int t=-rollers;t<=rollers;t++)if(t!=0){
            var old=push(32*t,276,-91);m.rotateZ((float)(s.travel*K/9));drum(0,0,0,9,182,STEEL);
            box(0,8.8,91,2,1,174,IRON);m=old;
        }
        part=null;
        if(picking&&s.stock!=null){
            part=PUSH;
            box(-s.offset()*K,TABLE+s.stock.height*K*.5,0,s.span()*K,s.stock.height*K,s.stock.width*K,STEEL);
            part=null;
        }
        var grip=s.grip();
        double jaws=(s.margin()+s.kerf()*.5+7)*K;
        double center=TABLE+(grip.low()+grip.high())*.5*K;
        double jawHeight=max(5,min(74,(grip.high()-grip.low())*K));
        for(int side:new int[]{-1,1}){
            part=VISE;
            double jaw=(side<0?grip.left():grip.left()+max(grip.opening(),s.opening))*K;
            if(s.stock==null)jaw=side*76;
            box(jaws,center,jaw+side*15,16,jawHeight,24,BLUEGREY);
            if(s.stock!=null&&s.stock.round&&grip.secure()){
                double r=grip.opening()*.5*K;
                for(int sign:new int[]{-1,1}){
                    double a=side*sign*PI/4;
                    // A backing rib connects each tangent shoe to the jaw.
                    // Its nearest corner is beyond the tangent plane.
                    double inner=.55*r,outer=min(.82*r,jawHeight*.48);
                    double depth=sqrt(2)*r-inner+min(1.5,r*.15);
                    double end=r+13;
                    box(jaws,center+sign*(inner+outer)/2,
                        jaw+side*((depth+end)*.5-r),14,outer-inner,end-depth,IRON);
                    var old=push(jaws,center+sign*(r+2)/sqrt(2),jaw-side*r+side*(r+2)/sqrt(2));
                    m.rotateX((float)-a);
                    box(0,0,0,16,min(35,r*1.6),4,CHROME);m=old;
                }
            }else box(jaws,center,jaw+side*2,16,jawHeight,4,CHROME);
            double foot=max(294,center-jawHeight*.5+2);
            box(jaws,(284+foot)*.5,jaw+side*21,20,foot-284,36,INK);
        }
        if(s.guides&&s.stock!=null&&!picking){
            double width=s.stock.width;
            for(int side:new int[]{-1,1}){
                var old=push(side*s.kerf()*.5*K,TABLE+s.stock.height*K+1,0);
                m.rotateY((float)s.radians());
                box(0,0,0,1.1,1.2,(width+8)*K/cos(s.radians()),side<0?MINT:RED);
                m=old;
            }
        }
        part=STOP;
        double target=s.target();
        double stop=-((Double.isFinite(target)?target:s.front())+s.kerf()*.5)*K;
        bar(min(-286,stop-12),300,117,10,300,117,6,CHROME);
        box(stop,300,117,22,27,24,AMBER);
        box(stop-4,304,67,8,37,94,STEEL);box(stop-4,304,9,8,37,26,AMBER);
        part=TAKE;box(12-reach,269,0,24,24,213,BLUEGREY);
        part=null;m=root;
    }
    void head(SawCut s,double spin){
        for(int sign:new int[]{-1,1}){
            int x=sign*271;
            upright(x,243,-106,54,54,49,NAVY);
            upright(x,292,-106,29,29,405,CHROME);
            upright(x,688,-106,41,41,26,INK);
            upright(x+sign*68,255,-108,19,19,135,IRON);
            upright(x+sign*68,390,-108,11,11,TABLE+s.height*K+123-390,CHROME);
            box(x+sign*34,TABLE+s.height*K+123,-108,78,12,24,BLUEGREY);
        }
        box(0,694,-107,642,32,78,BLUEGREY);
        box(0,693,-66,558,12,5,INK);
        for(int i=-3;i<=3;i++)box(i*45,693,-63,24,8,4,AMBER);
        var frame=push(0,TABLE+s.height*K,0);
        part=LIFT;box(0,163,0,786,83,99,NAVY);
        box(0,169,54,524,61,11,BLUEGREY);
        box(0,194,61,478,4,4,PAINT);
        label("HB  /  260",0,179,62,3.05f,0xfff2f5e9);
        for(int sign:new int[]{-1,1}){
            double x=sign*404;
            box(sign*271,123,-104,95,147,96,NAVY);
            box(x,107,-15,230,204,121,RUST);
            // Wheel housings and recessed, rotating pulley hubs.
            drum(x,108,-68,119,131,AMBER);
            box(sign*307,109,9,94,211,122,AMBER);
            drum(x,108,63,106,9,PAINT);drum(x,108,72,84,4,RUST);
            drum(x,108,76,76,3,INK);
            var pulley=push(x,108,80);m.rotateZ((float)-spin);
            for(int i=0;i<6;i++){box(0,40,0,16,67,5,IRON);m.rotateZ((float)PI/3);}
            drum(0,0,1,32,7,STEEL);drum(0,0,8,21,9,BLACK);
            box(0,14,18,6,8,2,PAINT);m=pulley;
            for(int i=0;i<8;i++)drum(x+94*cos(i*PI/4),108+94*sin(i*PI/4),72,4,4,IRON);
            box(sign*209,80,0,103,54,90,NAVY);
            box(sign*167,69,0,38,125,63,CHROME);
            box(sign*167,71,33,31,76,11,IRON);
            for(int t:new int[]{20,56,96})drum(sign*167,t,40,6,8,BLACK);
            box(sign*199,12,0,120,24,46,AMBER);
            for(int j=0;j<5;j++)box(sign*(150+22*j),12,24,10,22,3,INK);
            drum(sign*139,19,-13,11,26,STEEL);
        }
        part=WATER;
        bar(132,129,34,98,91,54,7,BLUE);bar(98,91,54,95,54,45,7,BLUE);
        bar(95,54,45,83,36,28,8,s.water?PAINT:RUST);
        part=TOUCH;
        if(!s.broken){
            box(0,7,0,289,13,K*SawCut.KERF,CHROME);
            for(int i=-18;i<18;i++){
                double x=8*i+(spin*36%8);
                box(x,1,0,4,2,2,IRON);
            }
            if(picking)box(0,6,0,266,24,10,STEEL);
        }
        part=null;m=frame;
    }
    void build(SawCut s,double spin){
        stand(s);head(s,spin);
        // Front-left pendant.
        box(-397,266,199,59,150,60,NAVY);
        box(-397,365,223,270,228,70,INK);
        box(-397,365,257,254,213,9,0xd9e2dc);
        box(-397,449,262,236,32,5,NAVY);
        label(s.status()+"   "+SawCut.SPEEDS[s.speed]+" m/min",-397,458,266,1.96f,0xff74f6cd);
        button(START,-485,395,0x22ba72,"启动",s.run);
        button(PAUSE,-426,395,0xc93428,"停止",false);
        button(LIFT,-367,395,0x377595,"抬锯",s.raising);
        button(WATER,-308,395,BLUE,"冷却",s.water);
        knob(SPEED,-485,312,s.speed,"带速");
        knob(FEED,-426,312,s.feed,"进给");
        part=ESTOP;drum(-336,315,260,34,8,PAINT);drum(-336,315,268,18,17,RUST);
        drum(-336,315,285,27,18,s.emergency?RUST:RED);
        label("急停",-336,276,263,1.5f,0xff29363b);
        // Front-right handwheels and take-off control.
        part=null;box(369,274,193,368,136,56,NAVY);
        box(369,276,224,352,120,7,INK);
        part=ANGLE;wheel(null,246,266,228,36,s.angle/900.);
        label(Billet.fmt(s.angle*.1)+"°",246,331,231,1.95f,0xffffcb72);
        part=STOP;wheel(null,362,266,228,38,s.length/500.);
        label(Billet.fmt(s.setpoint())+" mm",362,331,231,1.85f,0xff75f7cf);
        part=VISE;wheel(null,478,266,228,37,(112-s.opening)/30);
        label(s.clamped?"锁紧":"松开",478,331,231,1.8f,0xff75f7cf);
        part=PUSH;wheel(null,404,127,150,35,s.travel/65.);
        label("送 料",404,190,156,1.9f,0xffffcb72);
        part=TAKE;box(255,169,156,76,32,34,s.done||s.pending()>0?0x34ac7f:BLUEGREY);
        label("取一件",255,179,174,2,0xffffffff);
        part=UNLOAD;box(255,121,156,76,32,34,IRON);
        label("全卸",255,131,174,2,0xffffffff);
        part=null;
    }
}
