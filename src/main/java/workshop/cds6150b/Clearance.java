package workshop.cds6150b;

// Coordinates are axial and radial mm.
// Clip each rotated convex section to an axial slab before comparing its radial clearance.
final class Clearance {
    static final double[] CHUCK={125,157.5,200,240,325};
    static final double[][] HOLDERS={{.8,24.8,13.5,108.5},{-12,12,51,115},{-12,12,20,106},{-12,12,18,106}};
    final double[] x=new double[8],r=new double[8];
    int n;
    double min,max,low,high;
    double cx,cr,co,si;
    void pose(double u,double v,double a){
        cx=u;cr=v;co=Math.cos(a);si=Math.sin(a);
        n=0;min=low=Double.POSITIVE_INFINITY;max=high=Double.NEGATIVE_INFINITY;
    }
    void point(double u,double v){
        double a=x[n]=cx+u*co+v*si,b=r[n++]=cr+v*co-u*si;
        min=Math.min(a,min);max=Math.max(a,max);low=Math.min(b,low);high=Math.max(b,high);
    }
    void rect(double l,double h,double a,double b){point(l,a);point(h,a);point(h,b);point(l,b);}
    double distance(double l,double h,double height){
        if(l>max||h<min)return Double.POSITIVE_INFINITY;
        double a=Double.POSITIVE_INFINITY,b=Double.NEGATIVE_INFINITY;
        for(int j=n-1,i=0;i<n;j=i++){
            if(x[i]>=l&&x[i]<=h){a=Math.min(a,r[i]);b=Math.max(b,r[i]);}
            if(x[i]==x[j])continue;
            for(int k=0;k<(l==h?1:2);k++){
                double t=((k==0?l:h)-x[i])/(x[j]-x[i]);
                if(t>=0&&t<=1){double q=r[i]+t*(r[j]-r[i]);a=Math.min(a,q);b=Math.max(b,q);}
            }
        }
        return Math.hypot(height,Math.max(0,Math.max(a,-b)));
    }
    String hit(Cut s,String part,double h,boolean material){
        if(min<=0){
            if(s.jawCount()>0&&distance(-37,0,h)<s.gripRadius()+67)return part+"碰旋转卡爪";
            if(distance(-158,-14,h)<CHUCK[s.fixture])return part+"碰"+Cut.FIX[s.fixture];
        }
        double body=s.drill?s.tail+345:1010;
        double end=s.drill?s.tail-s.q:body-305;
        if(max>end&&h<100){
            double reach=s.drill?89:46;
            if(distance(end,end+reach,h)<(s.drill?Cut.DIA[s.bit]*.5:22))return part+"碰钻头或顶尖";
            if(distance(end+reach,body-170,h)<38||distance(body-255,body+140,h)<90)return part+"碰尾座";
        }
        if(h>=145&&max>body-165)return part+"碰尾座底座";
        if(material&&s.loaded()&&low<56&&high>-56&&h<56&&min<=s.length()){
            int hi=Math.min(s.out.length-1,(int)Math.floor(max/Cut.DZ));
            for(int i=Math.max(0,(int)Math.ceil(min/Cut.DZ));i<=hi;i++){
                double stock=s.out[i]*.001;
                if(stock>low&&distance(i*Cut.DZ,i*Cut.DZ,h)<stock-.001)return part+"碰工件台肩";
            }
        }
        return null;
    }
    static final ThreadLocal<Clearance> LOCAL=ThreadLocal.withInitial(Clearance::new);
    static String index(Cut s,int direction){
        for(int i=0;i<=90;i++){
            String err=check(s,s.tool*90+i*direction,true,0);
            if(err!=null)return "转位受阻 · "+err;
        }
        return null;
    }
    static String check(Cut s,int degrees,boolean indexing,int axis){
        var b=LOCAL.get();
        double a=s.rad(),turn=Math.toRadians(degrees);
        double x=s.tip()+105*Math.sin(a),r=s.radius()+105*Math.cos(a);
        String err;
        for(int i=0;i<4;i++){
            double yaw=a+turn-i*Math.PI/2;
            boolean active=!indexing&&i==s.tool;
            double[] p=HOLDERS[i];
            b.pose(x,r,yaw);b.rect(p[0],p[1],p[2]-105,p[3]-105);
            boolean facing=active&&i==0&&s.length()-s.tip()<=2.01&&axis==1;
            err=b.hit(s,active?"刀杆":"备用刀杆",0,!facing);
            if(err!=null)return err;
            b.pose(x,r,yaw);
            double[] e=Cut.EDGES[i];
            for(int j=0;j<e.length;j+=2)b.point(e[j],e[j+1]-105);
            err=b.hit(s,active?"刀片":"备用刀片",0,!active);
            if(err!=null)return err;
            if(active&&i==1&&axis==0&&Math.abs(s.deg)<.01){
                b.pose(x,r,yaw);b.rect(-1.72,1.72,-101,-48);
                err=b.hit(s,"切断刀板",0,true);
                if(err!=null)return err;
            }
        }
        b.pose(x,r,a+turn);b.rect(-59,59,-59,59);
        if((err=b.hit(s,"四方刀架",0,true))!=null)return err;
        b.pose(x,r,a);b.rect(-84,84,-63,63);
        if((err=b.hit(s,"小滑板",73,false))!=null)return err;
        b.pose(s.z,s.r+105,a);b.rect(-87.5,157.5,-66,66);
        if((err=b.hit(s,"小滑板底座",89,false))!=null)return err;
        b.pose(s.z,s.r+105,0);b.rect(-107.5,107.5,-165,275);
        if((err=b.hit(s,"中滑板",145,false))!=null)return err;
        b.pose(s.z,0,0);b.rect(-209,209,-205,225);
        return b.hit(s,"床鞍",206,false);
    }
}
