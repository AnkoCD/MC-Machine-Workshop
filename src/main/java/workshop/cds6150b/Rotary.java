package workshop.cds6150b;

import static java.lang.Math.*;

// The material stays in the zero-degree coordinate frame. Intersect each original
// column with the tool in machine coordinates, including when the axis is horizontal.
final class Rotary {
    final double co,si;
    Rotary(double degrees){
        double a=toRadians(degrees);
        co=abs(cos(a))<1e-12?0:cos(a);
        si=abs(sin(a))<1e-12?0:sin(a);
    }
    static final class Range {
        double a,b;
        void reset(double lo,double hi){a=lo;b=hi;}
        boolean positive(double p,double q){
            if(abs(q)<1e-12)return p>=-1e-9;
            if(q>0)a=max(a,-p/q);else b=min(b,-p/q);
            return b-a>1e-8;
        }
        boolean slab(double p,double q,double lo,double hi){
            return positive(p-lo,q)&&positive(hi-p,-q);
        }
        boolean round(double x,double dx,double y,double dy,double r){
            double v=dx*dx+dy*dy,h=x*dx+y*dy,k=x*x+y*y-r*r;
            if(v<1e-15)return k<0;
            double disc=h*h-v*k;
            if(disc<=0)return false;
            double d=sqrt(disc);
            a=max(a,(-h-d)/v);b=min(b,(-h+d)/v);
            return b-a>1e-8;
        }
        // Clip a line against the convex pointed / rounded end of a drill or ball mill.
        double gap(double u,boolean drill,double x,double dx,double y,double dy,double z,double dz,double r){
            double h=z+u*dz,rad=drill?h*1.664:r;
            double k=drill?0:min(0,h-r);
            double px=x+u*dx,py=y+u*dy;
            return sqrt(px*px+py*py+k*k)-rad;
        }
        boolean nose(boolean drill,double x,double dx,double y,double dy,double z,double dz,double r){
            double l=a,h=b;
            boolean left=gap(l,drill,x,dx,y,dy,z,dz,r)<=0,right=gap(h,drill,x,dx,y,dy,z,dz,r)<=0;
            if(left&&right)return true;
            double mid=left?l:h;
            if(!left&&!right){
                for(int i=0;i<30;i++){
                    double m=l+(h-l)/3,n=h-(h-l)/3;
                    if(gap(m,drill,x,dx,y,dy,z,dz,r)<gap(n,drill,x,dx,y,dy,z,dz,r))h=n;else l=m;
                }
                mid=(l+h)/2;if(gap(mid,drill,x,dx,y,dy,z,dz,r)>0)return false;
            }
            for(int side=0;side<2;side++){
                if(side==0?left:right)continue;
                double out=side==0?a:b,in=mid;
                for(int i=0;i<21;i++){
                    double m=(out+in)/2;
                    if(gap(m,drill,x,dx,y,dy,z,dz,r)>0)out=m;else in=m;
                }
                if(side==0)a=in;else b=in;
            }
            return b-a>1e-8;
        }
        int low(Billet b){return (int)roundMicros(a,b);}
        int high(Billet b){return (int)roundMicros(this.b,b);}
        static long roundMicros(double u,Billet b){return Math.round(u*1000+b.zMax*.5);}
    }
    // Span at a given machine-space Y for the live section display.
    int[] section(Billet b,double x,double y){
        if(abs(x)>b.length*.5||abs(y)>b.width*.5)return Billet.EMPTY;
        if(co==1)return b.at(x,y);
        int col=b.col(x),n=0;double mid=b.height*.5;
        Range r=new Range();
        int[] out=new int[8];
        for(int j=0;j<b.h;j++){
            int row=si>=0?j:b.h-1-j;
            var cell=b.cells[row*b.w+col];if(cell.length==0)continue;
            r.reset(-mid,mid);
            if(!r.slab(y*co,si,b.y(row)-b.dy*.5,b.y(row)+b.dy*.5))continue;
            double a=r.a,z=r.b;
            for(int k=0;k<cell.length;k+=2){
                int index=co>=0?k:cell.length-2-k;
                r.reset(a,z);
                if(!r.slab(-y*si,co,cell[index]*.001-mid,cell[index+1]*.001-mid))continue;
                int l=r.low(b),h=r.high(b);
                if(h<=l)continue;
                if(n>0&&out[n-1]>=l){out[n-1]=max(out[n-1],h);continue;}
                if(n==out.length)out=java.util.Arrays.copyOf(out,n*2);
                out[n++]=l;out[n++]=h;
            }
        }
        return n==0?Billet.EMPTY:java.util.Arrays.copyOf(out,n);
    }
    int sweep(Milling s,int axis){
        Billet b=s.stock;
        double mid=b.height*.5,tip=mid-s.depth(),cx=s.cx(),cy=s.p[1],tilt=s.sin(),vertical=s.cos();
        double radius=s.rad(),flute=s.flute(),reach=flute+64,dx=co*tilt,dz=co*vertical;
        if(tip>mid+radius*abs(tilt))return 0;
        double maxHeight=mid*abs(co)+b.width*.5*abs(si);
        boolean holder=tilt!=0||maxHeight>=tip+flute;
        double span=holder?max(radius,22):radius;
        int left=b.col(min(cx,cx-reach*tilt)-span),right=b.col(max(cx,cx-reach*tilt)+span),n=0;
        Range t=new Range();
        for(int j=0;j<b.h;j++){
            double width=b.y(j),side=co*width-cy,up=si*width-tip;
            if(abs(side)>span+mid*abs(si)||tilt==0&&up+mid*abs(co)<0)continue;
            for(int i=left;i<=right;i++){
                int idx=j*b.w+i;int[] c=b.cells[idx];if(c.length==0)continue;
                double u=b.x(i)-cx,x=vertical*u+tilt*up,z=vertical*up-tilt*u;
                double lo=c[0]*.001-mid,hi=Billet.top(c)*.001-mid;
                if(z+max(dz*lo,dz*hi)<0||z+min(dz*lo,dz*hi)>reach)continue;
                t.reset(lo,hi);
                if(holder&&t.slab(z,dz,flute,reach)&&t.round(x,dx,side,-si,22)){
                    for(int k=0;k<c.length;k+=2)
                        if(c[k]<t.high(b)&&c[k+1]>t.low(b))return -1;
                }
                t.reset(lo,hi);
                if(!t.slab(z,dz,0,flute)||!t.round(x,dx,side,-si,radius))continue;
                if((s.tool==3||s.tool==4)&&!t.nose(s.tool==3,x,dx,side,-si,z,dz,radius))continue;
                int[] next=Billet.subtract(c,t.low(b),t.high(b));
                if(java.util.Arrays.equals(c,next))continue;
                if(!s.run||s.reverse)return -2;
                if(s.tool==3&&(axis<2||axis==2&&s.tilt!=0))return -3;
                s.index[n]=idx;s.erase[n++]=next;
            }
        }
        for(int k=0;k<n;k++){
            int i=s.index[k];
            if(s.erase[k].length!=b.cells[i].length)s.checkSplit=true;
            b.cells[i]=s.erase[k];
        }
        if(n>0)b.dirty();
        return n;
    }
    // Twenty-degree involute gap. Interpolate the two flanks in a radial section.
    // Extend below the base circle radially. No root fillet or undercut correction.
    static double[][] flanks(int teeth,double radius){
        double module=2*radius/(teeth+2),root=radius-2.25*module;
        double pressure=toRadians(20),base=module*teeth*.5*cos(pressure);
        // One straight extension below the base circle and 64 intervals
        // in involute parameter, concentrating samples at the base circle.
        int offset=root<base?1:0;
        double[][] line=new double[65+offset][2];
        double tMin=sqrt(max(0,root*root/(base*base)-1)),tMax=sqrt(radius*radius/(base*base)-1);
        for(int i=0;i<line.length;i++){
            double t=tMin+(tMax-tMin)*(i-offset)/64;
            double r=i==0?root:base*sqrt(1+t*t);
            double a=acos(min(1,base/r));
            double gap=PI/(2*teeth)-(tan(pressure)-pressure)+tan(a)-a;
            line[i][0]=r*cos(gap);line[i][1]=r*sin(gap);
        }
        return line;
    }
    // Cut only the axial slice actually traversed during this tick.
    boolean form(Billet b,double x0,double x1,double apothem,double[][] flank){
        int from=b.col(x0),to=b.col(x1);
        Range t=new Range();boolean changed=false;
        double mid=b.height*.5;
        for(int j=0;j<b.h;j++){
            double y=b.y(j),z=y*si,w=y*co;
            for(int pass=0;pass<(flank==null?1:flank.length);pass++){
                t.reset(-mid,mid);
                if(flank==null){
                    if(!t.positive(z-apothem,co))continue;
                }else{
                    double[] a=flank[pass];
                    double[] d=pass+1<flank.length?flank[pass+1]:null;
                    if(!t.slab(z,co,a[0],d==null?mid+1:d[0]))continue;
                    double slope=d==null?0:(d[1]-a[1])/(d[0]-a[0]);
                    double half=a[1]+slope*(z-a[0]);
                    if(!t.positive(half-w,slope*co+si)||!t.positive(half+w,slope*co-si))continue;
                }
                int low=t.low(b),high=t.high(b);
                for(int i=from;i<=to;i++){
                    if(b.x(i)<x0-1e-7||b.x(i)>=x1-1e-7)continue;
                    int at=j*b.w+i;
                    int[] old=b.cells[at],next=Billet.subtract(old,low,high);
                    if(!java.util.Arrays.equals(old,next)){b.cells[at]=next;changed=true;}
                }
            }
        }
        if(changed)b.dirty();
        return changed;
    }
}
