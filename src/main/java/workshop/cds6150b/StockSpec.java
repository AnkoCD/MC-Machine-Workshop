package workshop.cds6150b;

import net.minecraft.nbt.CompoundTag;
import static java.lang.Math.*;

// Whole millimetres at the bench. All lengths inside the saw use quarter-mm grid edges.
record StockSpec(int shape,int width,int height,int wall,int length) {
    static final String[] NAMES={"圆钢","矩形钢","方钢","钢板","圆管","矩形管","方管","正六角钢"};
    static final int MAX_LENGTH=2080;
    boolean round(){return shape==0||shape==4;}
    boolean linked(){return round()||shape==2||shape==6||shape==7;}
    boolean hollow(){return shape>=4&&shape<=6;}
    boolean valid(){
        return shape>=0&&shape<NAMES.length&&width>=8&&width<=(round()?80:104)
            &&height>=4&&height<=80&&(!linked()||height==width)
            &&(shape!=7||width<=68)
            &&(hollow()?wall>=1&&wall<=(min(width,height)-1)/2:wall==0)
            &&length>=19&&length<=MAX_LENGTH;
    }
    double ratio(int qty){
        if(!valid()||qty<1||qty>64)return Double.NaN;
        long d=width-2L*wall;
        if(round())return (width*width-(hollow()?d*d:0L))*length*qty/(80.0*80*260);
        double area=shape==7?sqrt(3)*width*width*.5:width*height-(hollow()?d*(height-2*wall):0);
        return area*length*qty/(416000*PI);
    }
    int cost(int qty){double n=ratio(qty);return Double.isFinite(n)?(int)ceil(n):-1;}
    int capacity(int ingots){
        int n=0;
        while(n<64&&valid()&&cost(n+1)<=ingots)n++;
        return n;
    }
    String title(){
        return NAMES[shape]+" "+(round()?"Ø":shape==7?"S":"")+width+
            (linked()?"":" × "+height)+(hollow()?" × "+wall:"")+" × "+length+" mm";
    }
    void save(CompoundTag n){
        n.putIntArray("Stock9",new int[]{1,0,shape,width,height,wall,length}); // version, steel, profile
    }
    static StockSpec read(CompoundTag n){
        int[] a=n.getIntArray("Stock9");
        if(a.length!=7||a[0]!=1||a[1]!=0)return null;
        var s=new StockSpec(a[2],a[3],a[4],a[5],a[6]);
        return s.valid()?s:null;
    }
    Billet make(){
        if(!valid())throw new IllegalArgumentException("invalid section");
        double breadth=shape==7?roundMicron(2*width/sqrt(3)):width;
        Billet b=length>260?new Billet(length,breadth,height,round(),1):new Billet(length,breadth,height,round());
        if(length>260)b.steps=new int[]{0,length*4};
        for(int j=0;j<b.h;j++){
            double y=abs(b.y(j)),r=.5*height;
            if(y<=b.dy/2+1e-8)y=0;
            double outer=round()?sqrt(max(0,r*r-y*y)):shape==7?min(r,width-sqrt(3)*y):r;
            double inner=0;
            if(hollow())inner=round()?sqrt(max(0,(r-wall)*(r-wall)-y*y)):y<width*.5-wall?r-wall:0;
            int m=b.zMax/2,u=(int)Math.round(1000*outer),v=(int)Math.round(1000*inner);
            int[] row=v>0?new int[]{m-u,m-v,m+v,m+u}:new int[]{m-u,m+u};
            java.util.Arrays.fill(b.cells,j*b.w,(j+1)*b.w,row);
        }
        b.standard=this;b.changed=true;
        return b;
    }
    private static double roundMicron(double v){return Math.round(v*1000)/1000.;}
}
