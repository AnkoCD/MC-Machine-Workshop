package workshop.cds6150b;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Matrix4f;
import org.joml.Intersectionf;
import static workshop.cds6150b.Milling.Key.*;
import workshop.cds6150b.Milling.Key;
import static java.lang.Math.*;

// Same triangle geometry drives hand targeting and the visible machine.
class Rig {
    static final int GREEN=0x498576,LIGHT=0x69a18c,DARK=0x30584e,EDGE=0x264338,BLACK=0x182528,
        STEEL=0xaab6b9,CHROME=0xd8ded8,IRON=0x53636b,GOLD=0xf7b549,RED=0xd13632,BLUE=0x32718b;
    static final double TAU=PI*2;
    Matrix4f m=new Matrix4f();
    Vector3f eye,ray;
    float nearest;
    Key key,hit;
    boolean picking;
    static Key pick(Mill.Drive d,Vec3 start,Vec3 look,double range){
        Rig r=new Rig();r.picking=true;
        r.eye=d.local(start.subtract(d.getBlockPos().getBottomCenter())).toVector3f();
        r.ray=d.local(look).toVector3f();r.nearest=(float)range;
        r.model(d.s,d.rotation);return r.hit;
    }
    void face(Vector3f a,Vector3f b,Vector3f c,Vector3f d,int col){
        tri(a,b,c);tri(a,c,d);
    }
    void tri(Vector3f a,Vector3f b,Vector3f c){
        float t=Intersectionf.intersectRayTriangle(eye,ray,a,b,c,1e-7f);
        if(t>=0&&t<nearest){nearest=t;hit=key;}
    }
    Vector3f v(double x,double y,double z){return m.transformPosition(new Vector3f((float)x,(float)y,(float)z));}
    Matrix4f push(double x,double y,double z){
        Matrix4f old=m;m=new Matrix4f(old).translate((float)x,(float)y,(float)z);return old;
    }
    void box(double x,double y,double z,double w,double h,double d,int col){
        double l=x-w/2,r=x+w/2,b=y-h/2,t=y+h/2,f=z+d/2,k=z-d/2;
        var a=v(l,b,f);var e=v(r,b,f);var c=v(r,t,f);var g=v(l,t,f);
        var A=v(l,b,k);var E=v(r,b,k);var C=v(r,t,k);var G=v(l,t,k);
        face(a,e,c,g,col);face(E,A,G,C,col);face(A,a,g,G,col);face(e,E,C,c,col);
        face(g,c,C,G,col);face(A,E,e,a,col);
    }
    void cone(double x,double y,double z,double ra,double rb,double length,int col,int sides){
        var a=v(x,y,z);var b=v(x,y,z+length);
        var p=v(x+ra,y,z);var q=v(x+rb,y,z+length);
        for(int i=1;i<=sides;i++){
            double u=cos(TAU*i/sides),w=sin(TAU*i/sides);
            var r=v(x+ra*u,y+ra*w,z);var s=v(x+rb*u,y+rb*w,z+length);
            face(p,r,s,q,col);face(a,r,p,p,col);face(b,q,s,s,col);p=r;q=s;
        }
    }
    void drum(double x,double y,double z,double r,double len,int col){cone(x,y,z,r,r,len,col,r>50?36:r>13?20:10);}
    void upright(double x,double y,double z,double r,double end,double h,int col){
        var old=push(x,y,z);m.rotateX((float)-PI/2);cone(0,0,0,r,end,h,col,24);m=old;
    }
    void bar(double x,double y,double z,double X,double Y,double Z,double r,int color){
        var old=push(x,y,z);Vector3f delta=new Vector3f((float)(X-x),(float)(Y-y),(float)(Z-z));
        float length=delta.length();delta.normalize();
        m.rotate(new org.joml.Quaternionf().rotationTo(new Vector3f(0,0,1),delta));
        cone(0,0,0,r,r,length,color,8);m=old;
    }
    void lever(Key action,double x,double y,double z,double dx,double dy){
        key=action;drum(x,y,z,21,19,DARK);drum(x,y,z+19,15,8,STEEL);
        bar(x,y,z+26,x+dx,y+dy,z+60,6,CHROME);
        cone(x+dx,y+dy,z+40,11,18,17,BLACK,12);cone(x+dx,y+dy,z+57,18,12,17,BLACK,12);key=null;
    }
    void wheel(Key action,double x,double y,double z,double radius,double turns){
        key=action;
        var old=push(x,y,z);m.rotateZ((float)(turns*TAU));
        drum(0,0,0,32,18,IRON);drum(0,0,18,29,24,CHROME);
        if(!picking)for(int i=0;i<30;i++){box(29,0,24,2,2,i%5==0?15:9,BLACK);m.rotateZ((float)(TAU/30));}
        drum(0,0,42,17,16,BLACK);drum(0,0,58,10,3,CHROME);
        for(int i=0;i<3;i++){bar(10,0,42,radius,0,36,6,STEEL);m.rotateZ((float)TAU/3);}
        for(int i=0;i<28;i++){
            double a=TAU*i/28,b=TAU*(i+1)/28;
            bar(radius*cos(a),radius*sin(a),36,radius*cos(b),radius*sin(b),36,7,CHROME);
        }
        drum(radius,0,32,10,22,IRON);drum(radius,0,54,11,58,BLACK);m=old;key=null;
    }
    void dial(Key act,double x,double y,double z,int n,int index){
        key=act;drum(x,y,z,54,9,IRON);drum(x,y,z+9,48,7,CHROME);drum(x,y,z+16,31,5,BLACK);
        var old=push(x,y,z+17);
        for(int i=0;i<n;i++){
            box(0,40,0,3,11,3,BLACK);m.rotateZ((float)(TAU/n));
        }
        m.rotateZ((float)(-TAU*index/n));box(0,20,6,6,40,6,RED);drum(0,0,7,12,12,STEEL);m=old;key=null;
    }
    void button(Key action,double x,double y,double z,int col,boolean on){
        key=action;drum(x,y,z,23,9,IRON);drum(x,y,z+9,19,6,action==ESTOP?GOLD:BLACK);drum(x,y,z+15,16,on?6:14,col);key=null;
    }
    void label(String text,double x,double y,double z,float size,int color){}
    void dividingHead(Milling s,double x,double h,double z){
        double half=s.stock.length*.5,r=s.thickness()*.5,base=x-half,axis=h+48+r;
        key=HEAD;
        box(base-61,h+9,z,111,18,154,DARK);
        box(base-58,h+21,z,96,8,144,STEEL);
        box(base-57,(axis+h+34)*.5,z,83,axis-h-16,113,GREEN);
        for(int side:new int[]{-1,1})upright(base-62,h+17,z+side*65,6,6,9,BLACK);
        var saved=push(base-102,axis,z);m.rotateY((float)PI/2);
        drum(0,0,0,51,88,GREEN);drum(0,0,85,48,7,IRON);
        m.rotateZ((float)-toRadians(s.head.angle));
        drum(0,0,92,r+9,10,CHROME);
        for(int i=0;i<3;i++){
            box(0,r+3,107,11,7,14,IRON);
            box(0,r+5,110,6,6,10,STEEL);
            m.rotateZ((float)TAU/3);
        }
        m=saved;
        double tail=x+half;
        box(tail+46,h+9,z,74,18,100,DARK);
        box(tail+46,(axis+h+18)*.5,z,50,axis-h-18,54,GREEN);
        saved=push(tail,axis,z);m.rotateY((float)PI/2);
        cone(0,0,0,0,10,17,CHROME,16);drum(0,0,17,10,16,STEEL);
        drum(0,0,29,22,44,GREEN);drum(0,0,73,15,6,IRON);
        m=saved;
        key=STEP_A;
        saved=push(base-59,axis,z+56);
        drum(0,0,0,44,7,IRON);drum(0,0,7,40,5,CHROME);
        if(!picking)for(int i=0;i<36;i++){
            box(0,35,13,1.7,i%3==0?8:4,2,BLACK);m.rotateZ((float)TAU/36);
        }
        m.rotateZ((float)-toRadians(s.head.angle));
        drum(0,0,12,16,9,DARK);box(0,17,23,7,39,6,RED);
        drum(0,32,24,5,12,IRON);drum(0,32,35,8,33,BLACK);m=saved;
        key=UNLOAD;
    }
    void model(Milling s,double spin){
        double h=s.table(),x=-s.p[0],z=-s.p[1];
        // Plinth, coolant sump, cabinet, upright and the knee ways.
        box(0,37,-125,696,74,1240,DARK);box(0,83,-125,728,22,1270,GREEN);
        box(0,98,-125,682,10,1220,EDGE);
        for(int i=0;i<8;i++)box(160,105,287+i*21,210,4,7,IRON);
        box(0,47,497,593,46,6,GREEN);
        for(int i:new int[]{-1,1}){
            drum(273*i,43,501,8,4,IRON);
            box(232*i,190,-220,24,155,188,EDGE);
            box(232*i,139,-94,24,58,118,EDGE);
        }
        for(int side:new int[]{-1,1}){
            box(side*350,114,-125,20,34,1270,GREEN);
            box(0,114,-125+side*624,692,34,20,GREEN);
            for(int end:new int[]{-1,1})upright(side*310,102,-125+end*566,19,19,11,STEEL);
        }
        box(0,779,-522,512,1360,328,GREEN);
        box(0,317,-514,553,311,355,DARK);
        box(0,1474,-504,495,412,355,GREEN);
        box(0,1130,-352,408,880,20,DARK);
        for(int i:new int[]{-1,1}){
            box(i*159,808,-330,48,1216,24,STEEL);box(i*125,822,-323,12,1192,19,IRON);
            box(i*262,899,-534,20,591,258,DARK);
            box(i*275,895,-534,8,566,225,LIGHT);
            for(int j=0;j<11;j++)box(i*281,1090-12*j,-534,6,5,152,EDGE);
            bar(i*119,286,-310,i*119,1246,-310,11,IRON);
        }
        upright(0,101,-38,72,72,238,DARK);upright(0,339,-38,46,46,h-625,IRON);
        for(int j=0;j<14;j++)upright(0,342+14*j,-38,48,48,6,STEEL);
        // Side switch bank, separate from the knee and table.
        box(330,1340,-267,149,376,146,EDGE);box(330,1340,-188,135,362,17,DARK);
        label("X5032",330,1492,-178,2.9f,0xffe7efec);
        dial(RPM,330,1416,-178,18,s.rpm);lever(SHIFT,378,1360,-177,s.shift?62:24,s.shift?10:70);
        button(POWER,295,1330,-178,s.power?0x95cf6b:IRON,s.power);
        button(COOLANT,361,1330,-178,BLUE,s.wet);
        button(START,295,1266,-178,0x32ba68,s.run);button(STOP,361,1266,-178,RED,!s.run);
        button(ESTOP,328,1200,-178,RED,s.estop);
        lever(REVERSE,-248,1421,-260,s.reverse?55:-55,69);
        lever(LUBE,-247,1290,-260,-70,20);
        // Head pivots about the horizontal trunnion, quill follows the head.
        drum(0,1365,-345,226,226,DARK);drum(0,1365,-125,212,39,STEEL);
        Matrix4f old=push(0,1365,0);m.rotateZ((float)toRadians(s.tilt));
        key=TILT;drum(0,0,-96,205,191,GREEN);drum(0,0,95,191,12,LIGHT);
        for(int i=0;i<12;i++){
            drum(182,0,106,8,10,IRON);m.rotateZ((float)(TAU/12));
        }
        box(0,49,39,207,434,190,GREEN);
        upright(0,215,15,125,103,89,GREEN);upright(0,304,15,105,105,16,DARK);
        upright(0,320,15,74,74,86,IRON);upright(0,406,15,70,60,15,BLACK);
        upright(0,-166,0,114,128,254,GREEN);
        box(0,15,139,92,190,12,STEEL);box(0,15,146,12,184,4,IRON);
        for(int j=0;j<15;j++)box(21,-70+j*12,148,j%5==0?30:14,2,3,BLACK);
        drum(0,155,137,53,9,CHROME);label("X",0,173,148,5,0xff286153);label("5032",0,143,148,2.1f,0xff286153);
        for(int j=0;j<5;j++)box(0,89-j*35,153,9,2,2,BLACK);
        box(0,61-s.p[3],154,54,6,6,RED);
        for(int j=0;j<8;j++)box(0,244+j*6,135,110-j*4,2,3,DARK);
        key=null;
        wheel(Q,151,8,113,63,s.p[3]/2);lever(LOCK_Q,-103,-64,120,-85,s.locked(3)?-45:43);
        lever(TILT,-143,99,102,-56,79);
        key=Q;upright(0,-196,0,92,92,31,STEEL);
        upright(0,-211-s.p[3],0,53,53,31+s.p[3],IRON);
        key=s.run?TOUCH:TOOL;
        upright(0,-232-s.p[3],0,36,47,26,CHROME);
        if(s.missing<0){
            var spindle=push(0,-305-s.extra()-s.p[3],0);
            m.rotateY((float)spin);
            upright(0,s.flute(),0,22,24,74+s.extra()-s.flute(),IRON);
            upright(0,s.flute(),0,24,24,7,CHROME);
            if(s.head.mode==4){
                double mod=s.rad();
                upright(0,0,0,.65*mod,1.25*mod,2.25*mod,CHROME);
                for(int k=0;k<8;k++){
                    box(.87*mod,mod,0,.58*mod,2.25*mod,.42*mod,GOLD);
                    m.rotateY((float)TAU/8);
                }
                upright(0,2.25*mod,0,mod,mod,s.flute()-2.25*mod,STEEL);
            }else{
            if(s.tool==4){
                for(int k=0;k<8;k++)upright(0,k,0,sqrt(64-(8-k)*(8-k)),sqrt(64-(7-k)*(7-k)),1,STEEL);
            }else upright(0,0,0,s.tool==3?0:s.rad(),s.rad(),s.tool==3?4:3,STEEL);
            int start=s.tool==4?8:3;upright(0,start,0,s.rad(),s.rad(),s.flute()-start,STEEL);
            for(int j=0;j<4;j++){
                for(int j2=0;j2<6;j2++){
                    double a=PI*j2/12,b=PI*(j2+1)/12;
                    bar(s.rad()*cos(a),3+(s.flute()-3)*j2/6,s.rad()*sin(a),s.rad()*cos(b),3+(s.flute()-3)*(j2+1)/6,s.rad()*sin(b),s.rad()*.14,IRON);
                }
                if(s.tool!=4&&s.tool!=3)box(s.rad()*.82,2,0,s.rad()*.38,5,4,GOLD);m.rotateY((float)PI/2);
            }
            }
            m=spindle;
        }
        m=old;key=null;
        for(int i=0;i<2;i++){
            bar(243+i*12,1500,-288,248+i*12,1661,-254,6,IRON);
            bar(248+i*12,1661,-254,112,1720+i*11,-37,6,IRON);
        }
        // Segmented coolant hose.
        key=COOLANT;
        for(int j=0;j<14;j++){
            double a=j*.08,b=(j+1)*.08;
            bar(-210+110*(1-cos(a)),1290-203*sin(a),20,-210+110*(1-cos(b)),1290-203*sin(b),20,10,j==13?GOLD:BLUE);
        }
        key=null;
        box(0,h-340,-14,424,294,590,GREEN);box(0,h-291,272,403,265,81,DARK);
        box(0,h-252,318,386,246,20,GREEN);
        box(0,h-166,-120,538,94,400,GREEN);box(0,h-124,-120,548,16,405,IRON);
        for(int i:new int[]{-1,1}){
            box(i*213,h-271,-26,22,230,578,DARK);
            box(i*218,h-258,-35,22,201,485,LIGHT);
            for(int j=0;j<4;j++)bar(i*224,h-186-j*21,-205,i*224,h-186-j*21,88,5,EDGE);
            for(int j=0;j<4;j++)drum(i*169,h-203-72*j,328,7,5,IRON);
        }
        box(-55,h-324,330,51,56,6,DARK);box(-55,h-324,334,45,50,4,CHROME);
        for(int i=0;i<6;i++)box(-55,h-305-i*7,337,38,2,1,IRON);
        for(int i=0;i<10;i++)box(73,h-386+6*i,330,26,2,3,EDGE);
        // Flexible return line from the moving knee to the sump.
        for(int i=0;i<18;i++){
            double a=i/18.,b=(i+1)/18.;
            bar(208+96*sin(PI*a)-95*a,h-298-(h-415)*a,185+218*a,208+96*sin(PI*b)-95*b,h-298-(h-415)*b,185+218*b,12,IRON);
        }
        box(0,h-97,z,608,55,378,LIGHT);box(0,h-71,z,675,12,366,DARK);
        box(x,h-43,z,1325,55,320,IRON);box(x,h-14,z,1325,24,320,STEEL);
        for(int j=-1;j<=1;j++){
            box(x,h-1,z+j*70,1325,4,18,BLACK);
            for(int i:new int[]{-1,1})box(x+i*662.6,h-12,z+j*70,2,24,18,BLACK);
        }
        box(x,h-46,z+162,1309,24,10,CHROME);
        for(int j=-63;j<=63;j++)box(x+j*10,h-39,z+168,1,j%5==0?15:7,2,IRON);
        for(int i:new int[]{-1,1}){
            box(x+505*i,h-46,z+174,47,37,16,IRON);drum(x+505*i,h-46,z+182,10,9,BLACK);
            var side=push(x+i*659,h-52,z);
            m.rotateY((float)(PI*i/2));wheel(X,0,0,0,83,i*s.p[0]/6);m=side;
        }
        lever(FEED,x,h-48,z+170,s.feed==1?87:s.feed==-1?-87:6,44);
        wheel(Y,204,h-137,z+189,85,s.p[1]/6);
        wheel(Z,12,h-265,328,89,s.p[2]/2);
        dial(RATE,-120,h-215,330,18,s.rate);
        lever(SELECT,-136,h-313,331,s.select?-89:-49,s.select?-9:-58);
        lever(GY,153,h-258,330,67,s.feed==2?43:-42);
        lever(GZ,157,h-354,330,33,s.feed==3?55:-55);
        lever(LOCK_X,x-274,h-51,z+168,42,s.locked(0)?-54:48);
        lever(LOCK_Y,-258,h-101,z+192,-45,s.locked(1)?-52:48);
        lever(LOCK_Z,-132,h-396,330,-41,s.locked(2)?-49:39);
        box(-24,h-119,z+206,236,70,34,EDGE);
        button(START,-96,h-117,z+223,0x22bd78,s.run);button(STOP,-39,h-117,z+223,RED,false);
        button(FAST,20,h-117,z+223,GOLD,s.fast);button(HOME,73,h-117,z+223,BLUE,false);
        box(0,h-385,329,99,36,6,EDGE);label("X5032",0,h-379,334,2.5f,0xfff0eacf);
        for(int j=0;j<3;j++)drum(-143,1220-j*103,-313,30,15,STEEL);
        // Workholding and material share exactly the tool's coordinate frame.
        key=s.stock==null?VISE:UNLOAD;
        if(s.head.mounted())dividingHead(s,x,h,z);
        else if(s.shaft()){
            for(int sign:new int[]{-1,1}){
                double sx=x+sign*s.support(),r=s.thickness()*.5;
                box(sx,h+11,z,26,22,115,DARK);
                for(int side:new int[]{-1,1}){
                    bar(sx,h+40,z+side*r*.28,sx,h+47+r*.70,z+side*r*1.12,7,IRON);
                    upright(sx,h+46,z+side*(r+8),6,6,r+13,BLACK);
                }
            }
        }else if(s.fixture==0)box(x,h+24,z,240,48,182,DARK);
        else for(int i:new int[]{-1,1})box(x+i*79,h+24,z,28,48,137,IRON);
        if(!s.head.mounted())for(var b:s.jaws()){
            box(x+b[0],h+48+s.thickness()+b[2]+b[5]/2,z+b[1],b[3],b[5],b[4],s.fixture==1?IRON:STEEL);
            if(s.fixture==1)upright(x+b[0],h+85,z+b[1],7,7,9,BLACK);
        }
        if(!s.shaft()&&s.fixture!=1){drum(x,h+24,z+91,17,44,STEEL);drum(x,h+24,z+135,13,18,BLACK);}
        if(picking&&s.stock!=null)box(x,h+48+s.thickness()/2,z,s.stock.length,s.thickness(),s.stock.width,STEEL);
        key=null;
    }
}
