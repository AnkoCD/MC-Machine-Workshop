package workshop.cds6150b;

import net.minecraft.nbt.CompoundTag;
import java.util.*;
import java.util.zip.*;
import java.io.*;

// Multi-interval solid. A column holds sorted, disjoint [bottom,top) pairs in micrometres.
// Arrays are immutable so long runs and shallow copies can share their storage.
final class Billet {
    static final int[] EMPTY={},FULL={0,32000};
    final int w,h,zMax;
    final double length,width,height,dx,dy;
    final int[][] cells;
    boolean round,changed;
    CompoundTag profile;
    CompoundTag craft=new CompoundTag();
    int version;
    private byte[] packed;
    private double volume=-1;
    private int[] bounds;
    Billet(){this(192,104,32,false);Arrays.fill(cells,FULL);}
    Billet(double length,double width,double height,boolean round){
        this(length,width,height,round,2*(int)Math.ceil(length*2));
    }
    // A cropped saw cut may retain an odd number of columns. Keep their
    // original samples instead of stretching them onto an even grid.
    Billet(double length,double width,double height,boolean round,int columns){
        this.length=length;this.width=width;this.height=height;this.round=round;
        // Subdivide each original 0.5 mm footprint in both directions.
        // The even row count also keeps the spindle datum between two rows.
        w=columns;h=2*(int)Math.ceil(width*2);dx=length/w;dy=width/h;
        zMax=(int)Math.round(height*1000);
        cells=new int[w*h][];Arrays.fill(cells,EMPTY);
    }
    // Long bars keep the original 0.25 mm lattice but share identical X columns.
    // Edges are integer counts from the left datum, including the right endpoint.
    int[] steps;
    StockSpec standard;
    double edgeX(int i){return steps==null?i*dx:steps[i]*.25;}
    double x(int i){return (edgeX(i)+edgeX(i+1)-length)*.5;}
    double spanX(int i,int end){return edgeX(end)-edgeX(i);}
    Billet refine(double start,double end){
        if(steps==null)return this;
        int a=Math.max(0,(int)Math.floor(start*4)),b=Math.min(steps[w],(int)Math.ceil(end*4));
        var cuts=new TreeSet<Integer>();
        for(int x:steps)cuts.add(x);
        for(int x=a;x<=b;x++)cuts.add(x);
        if(cuts.size()==steps.length)return this;
        if(cuts.size()>1537)return null;
        Billet next=new Billet(length,width,height,round,cuts.size()-1);
        next.steps=cuts.stream().mapToInt(Integer::intValue).toArray();
        next.craft=craft.copy();next.changed=true;
        for(int i=0;i<next.w;i++){
            int src=col(next.x(i));
            for(int j=0;j<h;j++)next.cells[j*next.w+i]=cells[j*w+src];
        }
        return next;
    }
    Billet crop(int first,int end){
        double len=spanX(first,end);
        boolean expand=steps!=null&&len<=260;
        int count=expand?(int)Math.round(len*4):end-first;
        var piece=new Billet(len,width,height,round,count);
        if(steps!=null&&!expand){
            piece.steps=new int[count+1];
            for(int i=0;i<=count;i++)piece.steps[i]=steps[first+i]-steps[first];
        }
        for(int j=0;j<h;j++){
            if(!expand)System.arraycopy(cells,j*w+first,piece.cells,j*count,count);
            else for(int i=first;i<end;i++)
                Arrays.fill(piece.cells,j*count+steps[i]-steps[first],j*count+steps[i+1]-steps[first],cells[j*w+i]);
        }
        if(profile!=null){
            int start=(int)Math.round(edgeX(first)/Cut.DZ),size=1+(int)Math.round(len/Cut.DZ);
            var p=profile.copy();
            for(String key:new String[]{"Outer","Inner","Helix"}){
                int[] a=p.getIntArray(key);
                if(start+size>a.length){p=null;break;}
                p.putIntArray(key,Arrays.copyOfRange(a,start,start+size));
            }
            piece.profile=p;
        }
        piece.craft=sectionCraft(edgeX(first),len);piece.changed=true;
        return piece;
    }
    double y(int i){return (i+.5)*dy-width*.5;}
    int col(double x){
        if(steps!=null){
            int i=Arrays.binarySearch(steps,(int)Math.floor((x+length*.5)*4));
            return Math.clamp(i<0?-i-2:i,0,w-1);
        }
        return Math.clamp((int)((x+length*.5)/dx),0,w-1);}
    int row(double y){return Math.clamp((int)((y+width*.5)/dy),0,h-1);}
    int[] at(double x,double y){return Math.abs(x)>length*.5||Math.abs(y)>width*.5?EMPTY:cells[row(y)*w+col(x)];}
    static int top(int[] c){return c.length==0?0:c[c.length-1];}
    double high(double x,double y){return top(at(x,y))*.001;}
    boolean filled(double x,double y,double z){
        int[] a=at(x,y);
        for(int k=0;k<a.length;k+=2)if(z*1000>=a[k]&&z*1000<a[k+1])return true;
        return false;
    }
    void dirty(){standard=null;version++;packed=null;volume=-1;bounds=null;changed=true;}
    int volume(){
        if(volume<0){
            long depth=0;
            for(int i=0;i<cells.length;i++){
                int[] c=cells[i];long mul=steps==null?1:steps[i%w+1]-steps[i%w];
                for(int k=0;k<c.length;k+=2)depth+=(c[k+1]-c[k])*mul;
            }
            volume=depth*(steps==null?dx:.25)*dy*.001;
        }
        return (int)Math.ceil(volume-1e-9);
    }
    int[] bounds(){
        if(bounds==null){
            int x0=w,y0=h,z0=zMax,x1=0,y1=0,z1=0;
            for(int i=0;i<cells.length;i++){
                int[] c=cells[i];if(c.length==0)continue;
                x0=Math.min(x0,i%w);y0=Math.min(y0,i/w);z0=Math.min(z0,c[0]);
                x1=Math.max(x1,i%w+1);y1=Math.max(y1,i/w+1);z1=Math.max(z1,top(c));
            }
            bounds=new int[]{x0,y0,z0,x1,y1,z1};
        }
        return bounds;
    }
    static String fmt(double v){return String.format(Locale.ROOT,"%.3f",v).replaceFirst("\\.?0+$","");}
    String size(){
        int[] b=bounds();return fmt(spanX(b[0],b[3]))+"×"+fmt((b[4]-b[1])*dy)+"×"+fmt((b[5]-b[2])*.001);
    }
    boolean same(Billet b){
        return b!=null&&length==b.length&&width==b.width&&height==b.height&&Arrays.equals(steps,b.steps)&&Arrays.deepEquals(cells,b.cells);
    }
    // Positive first word = legacy length in micrometres. The negative
    // marker distinguishes the finer grid even when embedded in a lathe part.
    private static final int FINE_GRID=-2, CROPPED_GRID=-3;
    byte[] pack(){
        if(packed!=null)return packed;
        var bytes=new ByteArrayOutputStream();
        try(var out=new DataOutputStream(new DeflaterOutputStream(bytes))){
            boolean cropped=w!=2*(int)Math.ceil(length*2);
            if(steps!=null){
                out.writeInt(-9);out.writeInt(w);
                for(int x:steps)out.writeInt(x);
                cropped=false;
            }else out.writeInt(cropped?CROPPED_GRID:FINE_GRID);
            if(cropped)out.writeInt(w);
            out.writeInt((int)Math.round(length*1000));out.writeInt((int)Math.round(width*1000));out.writeInt(zMax);
            for(int i=0;i<cells.length;){
                int[] a=cells[i];int n=i+1;
                while(n<cells.length&&Arrays.equals(cells[n],a))n++;
                out.writeInt(n-i);out.writeShort(a.length);
                for(int v:a)out.writeInt(v);i=n;
            }
        }catch(IOException e){throw new UncheckedIOException(e);}
        return packed=bytes.toByteArray();
    }
    void save(CompoundTag n){
        if(!craft.isEmpty())n.put("Craft12",craft.copy());
        if(standard!=null&&steps!=null){standard.save(n);return;}
        n.putByteArray("Solid6",pack());n.putBoolean("Round",round);n.putBoolean("Worked",changed);
        if(profile!=null)n.put("Turn6",profile.copy());
    }
    static Billet load(CompoundTag n){
        Billet b=decode(n);
        if(b!=null)b.craft=n.getCompound("Craft12").copy();
        return b;
    }
    private static Billet decode(CompoundTag n){
        if(!n.contains("Solid6")){
            var spec=StockSpec.read(n);return spec==null?legacy(n):spec.make();
        }
        byte[] data=n.getByteArray("Solid6");
        if(data.length>2_000_000)return null;
        try(var in=new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(data)))){
            int first=in.readInt();
            boolean sparse=first==-9;
            boolean coarse=!sparse&&first!=FINE_GRID&&first!=CROPPED_GRID;
            int cols=sparse||first==CROPPED_GRID?in.readInt():0;
            int[] edges=null;
            if(sparse){
                if(cols<1||cols>1536||n.contains("Turn6"))return null;
                edges=new int[cols+1];
                for(int i=0;i<=cols;i++){
                    int x=edges[i]=in.readInt();
                    if(x>StockSpec.MAX_LENGTH*4||(i==0?x!=0:x<=edges[i-1]))return null;
                }
            }
            int l=coarse?first:in.readInt(),w=in.readInt(),z=in.readInt();
            if(l<1||(sparse?l<=260000||l!=edges[cols]*250:l>260000)||w<1||w>104000||z<1||z>80000)return null;
            if(!sparse&&first!=CROPPED_GRID)cols=2*(int)Math.ceil(l/500.);
            if(!sparse&&(cols<1||cols>1040||Math.abs(cols-l/250.)>2.01))return null;
            var b=new Billet(l/1000.,w/1000.,z/1000.,n.getBoolean("Round"),cols);
            b.steps=edges;
            int budget=coarse?1200000:4800000;
            int columns=coarse?b.cells.length/4:b.cells.length;
            for(int i=0;i<columns;){
                int count=in.readInt(),len=in.readUnsignedShort();
                if(count<1||count>columns-i||(len&1)!=0||len>2048||(budget-=len*count)<0)return null;
                int[] a=len==0?EMPTY:new int[len];
                for(int k=0;k<len;k++){
                    a[k]=in.readInt();
                    if(a[k]<0||a[k]>z||k>0&&a[k]<=a[k-1])return null;
                }
                if(!coarse)Arrays.fill(b.cells,i,i+count,a);
                else for(int k=i;k<i+count;k++){
                    int j=(k/(b.w/2))*2*b.w+2*(k%(b.w/2));
                    b.cells[j]=b.cells[j+1]=b.cells[j+b.w]=b.cells[j+b.w+1]=a;
                }
                i+=count;
            }
            if(in.read()!=-1||b.volume()==0)return null;
            b.changed=n.getBoolean("Worked");if(!coarse)b.packed=data;
            if(n.contains("Turn6")){
                var c=new Cut();var tag=n.getCompound("Turn6");
                if(tag.contains("Solid6")||!c.readPart(tag)||Math.abs(c.length()-b.length)>.001)return null;
                b.profile=tag.copy();
            }
            return b;
        }catch(IOException e){return null;}
    }
    static Billet legacy(CompoundTag n){
        int[] grid=n.getIntArray("Grid");if(grid.length!=96*52||Arrays.stream(grid).allMatch(a->a==0))return null;
        Billet b=new Billet();int[] work=new int[32];
        for(int i=0;i<grid.length;i++){
            int mask=grid[i],len=0;
            for(int k=0;k<32;k++){
                if((mask&(1<<k))==0)continue;
                if(k==0||(mask&(1<<(k-1)))==0)work[len++]=1000*k;
                if(k==31||(mask&(1<<(k+1)))==0)work[len++]=1000*(k+1);
            }
            int[] c=Arrays.copyOf(work,len);
            for(int j=0;j<8;j++){
                int start=(8*(i/96)+j)*b.w+(i%96)*8;
                Arrays.fill(b.cells,start,start+8,c);
            }
        }
        b.changed=n.getBoolean("Worked");return b;
    }
    // Position tags are relative to the current piece centre, not the original bar.
    CompoundTag sectionCraft(double start,double size){
        var result=craft.copy();
        for(String key:new String[]{"Mark","Thread"}){
            if(!craft.contains(key+"X"))continue;
            double x=craft.getDouble(key+"X")+.5*(length-size)-start;
            if(x>=-.5*size&&x<.5*size)result.putDouble(key+"X",x);
            else clearPoint(result,key);
        }
        return result;
    }
    static void clearPoint(CompoundTag data,String key){
        data.remove(key+"X");data.remove(key+"Y");data.remove(key+"Back");
        data.remove(key.equals("Mark")?"Marked":"Thread");
        if(key.equals("Thread"))data.remove("ThreadDepth");
    }
    void flip(){
        for(String key:new String[]{"Mark","Thread"})if(craft.contains(key+"Y")){
            craft.putDouble(key+"Y",-craft.getDouble(key+"Y"));
            boolean back=!craft.getBoolean(key+"Back");
            if(back)craft.putBoolean(key+"Back",true);else craft.remove(key+"Back");
            if(key.equals("Mark"))craft.putBoolean("Marked",!back);
        }
        int[][] src=cells.clone();
        for(int i=0;i<cells.length;i++){
            int[] a=src[(h-1-i/w)*w+i%w];int[] c=a.length==0?EMPTY:new int[a.length];
            for(int k=0;k<c.length;k++)c[k]=zMax-a[a.length-1-k];
            cells[i]=c;
        }
        dirty();
    }
    void endForEnd(){
        for(String key:new String[]{"MarkX","MarkY","ThreadX","ThreadY"})
            if(craft.contains(key))craft.putDouble(key,-craft.getDouble(key));
        if(steps!=null){
            int[] src=steps.clone();
            for(int i=0;i<=w;i++)steps[i]=src[w]-src[w-i];
        }
        if(profile!=null)for(String key:new String[]{"Outer","Inner","Helix"}){
            int[] a=profile.getIntArray(key).clone();
            for(int i=0;i<a.length/2;i++){int t=a[i];a[i]=a[a.length-1-i];a[a.length-1-i]=t;}
            profile.putIntArray(key,a);
        }
        for(int i=0;i<cells.length/2;i++){
            int[] a=cells[i];cells[i]=cells[cells.length-1-i];cells[cells.length-1-i]=a;
        }
        dirty();
    }
    Billet slice(double from,double len){
        if(len<=0)return null;
        Billet b=new Billet(len,width,height,round);
        for(int y=0;y<h;y++)for(int x=0;x<b.w;x++)
            b.cells[y*b.w+x]=cells[y*w+Math.clamp((int)((from+(x+.5)*b.dx)/dx),0,w-1)];
        b.craft=sectionCraft(from,len);b.changed=true;
        return b.volume()==0?null:b;
    }
    // Preserve the original sub-millimetre lathe profile in addition to the surviving material.
    static Billet from(Cut c){
        Billet b=c.solid;
        if(b==null){
            int max=Arrays.stream(c.out).max().orElse(0);
            if(max<=0)return null;
            double diameter=max*.002;
            b=new Billet(c.length(),diameter,diameter,true);
            Arrays.fill(b.cells,new int[]{0,b.zMax});b.turn(c,0,c.out.length-1);
        }
        b.profile=new CompoundTag();c.writeProfile(b.profile);b.changed=true;return b;
    }
    // Intersect each column with the swept annulus. Never fill a previously machined void.
    void turn(Cut c,int lo,int hi){
        if(lo>hi)return;
        int a=Math.max(0,(int)Math.floor((lo-.5)*Cut.DZ/dx)),b=Math.min(w-1,(int)Math.floor((hi+.5)*Cut.DZ/dx));
        int mid=zMax/2;
        boolean any=false;
        for(int x=a;x<=b;x++){
            int ax=Math.clamp((int)Math.round((x+.5)*dx/Cut.DZ),0,c.out.length-1);
            double r=c.out[ax],hole=c.in[ax];
            for(int j=0;j<h;j++){
                int i=j*w+x;int[] raw=cells[i];if(raw.length==0)continue;
                double y=y(j)*1000;
                // Include the axis in both adjoining half-cells so an 80 mm
                // journal and its keyway datum stay exactly at nominal height.
                if(Math.abs(y)<=dy*500+1e-8)y=0;
                double sq=y*y;
                double up=r,down=r;
                if(c.thread[ax]!=0){
                    double theta=Math.asin(Math.clamp(y/r,-1,1))/(2*Math.PI);
                    up=c.surface(ax,theta);down=c.surface(ax,.5-theta);
                }
                int bottom=mid-(int)Math.round(Math.sqrt(Math.max(0,down*down-sq)));
                int top=mid+(int)Math.round(Math.sqrt(Math.max(0,up*up-sq)));
                int bore=(int)Math.round(Math.sqrt(Math.max(0,hole*hole-sq)));
                int[] next=subtract(subtract(raw,0,bottom),top,zMax);
                if(bore>0)next=subtract(next,mid-bore,mid+bore);
                if(next!=raw){cells[i]=next;any=true;}
            }
        }
        if(any)dirty();
    }
    boolean toLathe(Cut c){
        if(steps!=null||length>260||(!round&&Math.hypot(width,height)>112))return false;
        {
            int[] box=bounds();
            if(box[3]<=box[0])return false;
            if(box[0]>0||box[3]<w){
                int first=(int)Math.round(box[0]*dx/Cut.DZ);
                int last=(int)Math.round(box[3]*dx/Cut.DZ);
                if(first>=last)return false;
                Billet piece=slice(box[0]*dx,(last-first)*Cut.DZ);
                if(piece==null)return false;
                if(profile!=null){
                    piece.profile=profile.copy();
                    for(String key:new String[]{"Outer","Inner","Helix"}){
                        int[] a=profile.getIntArray(key);
                        if(last>=a.length)return false;
                        piece.profile.putIntArray(key,Arrays.copyOfRange(a,first,last+1));
                    }
                }
                return piece.toLathe(c);
            }
        }
        if(profile!=null){
            if(!c.readPart(profile))return false;
            profile=null;
        }else{
            int n=1+(int)Math.round(length/Cut.DZ);
            if(n<2||n>Cut.N)return false;
            c.out=new int[n];c.in=new int[n];c.thread=new int[n];
            int[] radius=new int[w];
            for(int x=0;x<w;x++)for(int j=0;j<h;j++){
                int[] a=cells[j*w+x];if(a.length==0)continue;
                double z=Math.max(zMax*.5-a[0],top(a)-zMax*.5);
                int r=(int)Math.ceil(Math.hypot(z,(Math.abs(y(j))+dy*.5)*1000));
                radius[x]=Math.max(radius[x],round?Math.min(r,40000):r);
            }
            for(int i=0;i<n;i++)c.out[i]=Math.max(1,radius[Math.min(w-1,(int)(i*Cut.DZ/dx))]);
        }
        c.solid=this;c.changed=true;return true;
    }
    static int[] subtract(int[] c,int low,int high){
        if(low>=high||c.length==0||low>=top(c)||high<=c[0])return c;
        if(low<=c[0]&&high>=top(c))return EMPTY;
        int[] dst=new int[c.length+2];int n=0;
        for(int i=0;i<c.length;i+=2){
            int a=c[i],b=c[i+1];
            if(b<=low||a>=high){dst[n++]=a;dst[n++]=b;continue;}
            if(a<low){dst[n++]=a;dst[n++]=low;}
            if(b>high){dst[n++]=high;dst[n++]=b;}
        }
        return n==0?EMPTY:n==dst.length?dst:Arrays.copyOf(dst,n);
    }
    boolean perforated(){
        boolean[] seen=new boolean[cells.length];int[] q=new int[cells.length];
        for(int i=0;i<cells.length;i++)if(cells[i].length==0&&!seen[i]){
            int n=1;boolean edge=false;seen[i]=true;q[0]=i;
            for(int j=0;j<n;j++){
                int a=q[j],x=a%w,y=a/w;
                if(x==0||x==w-1||y==0||y==h-1)edge=true;
                for(int b:new int[]{a+w,a-w,x>0?a-1:a,x<w-1?a+1:a})
                    if(b>=0&&b<cells.length&&!seen[b]&&cells[b].length==0){seen[b]=true;q[n++]=b;}
            }
            if(!edge&&n*dx*dy>=24)return true;
        }
        return false;
    }
    boolean slotted(){
        for(int stride:new int[]{1,w}){
            int across=stride==1?w:1;
            int side=(int)Math.round(12/(stride==1?dy:dx));
            int along=(int)Math.ceil(36/(stride==1?dx:dy));
            for(int row=side;row<(stride==1?h:w)-side;row++){
                int run=0;
                for(int t=0;t<(stride==1?w:h);t++){
                    int at=row*across+t*stride,height=top(cells[at]);
                    if(height>0&&height+3000<=Math.min(top(cells[at-side*across]),top(cells[at+side*across]))){
                        if(++run>=along)return true;
                    }else run=0;
                }
            }
        }
        return false;
    }
    // Analytic intersection of a vertical material column with the tilted cutting edge and holder.
    int sweep(Milling s,int axis){
        double cx=s.cx(),cy=s.p[1],cz=height-s.depth(),r=s.rad(),sin=s.sin(),cos=s.cos();
        double flute=s.flute(),reach=flute+64;
        if(cz>height+r*Math.abs(sin)||Math.abs(cy)>width*.5+26)return 0;
        // With the holder entirely above the blank only the cutter can
        // intersect it. Still test the full holder envelope on deeper passes.
        boolean holder=sin!=0||cz+flute<=height;
        double span=holder?Math.max(22,r):r;
        int left=col(Math.min(cx,cx-reach*sin)-span),right=col(Math.max(cx,cx-reach*sin)+span);
        int n=0,last=row(cy+span);
        for(int j=row(cy-span);j<=last;j++){
            double yy=y(j)-cy;
            for(int x=left;x<=right;x++){
                int i=j*w+x;int[] c=cells[i];if(c.length==0)continue;
                int top=top(c);double xx=x(x)-cx;
                if(top*.001<cz-r*Math.abs(sin))continue;
                double wide=22*22-yy*yy;
                if(holder&&wide>0){
                    double half=Math.sqrt(wide)*cos;
                    double a=flute,b=reach;
                    if(sin==0){if(Math.abs(xx)>=half)b=-1;}
                    else{
                        double t=(-half-xx)/sin,u=(half-xx)/sin;
                        a=Math.max(a,Math.min(t,u));b=Math.min(b,Math.max(t,u));
                    }
                    if(b>a&&top>1000*(cz+(a+xx*sin)/cos)+.01){
                        double limit=1000*(cz+(b+xx*sin)/cos);
                        for(int k=0;k<c.length;k+=2)if(c[k]<limit&&c[k+1]>1000*(cz+(a+xx*sin)/cos)+.01)return -1;
                    }
                }
                double sq=r*r-yy*yy;if(sq<=0)continue;
                double a=0,b=flute,half=Math.sqrt(sq)*cos;
                if(sin==0){if(Math.abs(xx)>=half)continue;}
                else{
                    double t=(-half-xx)/sin,u=(half-xx)/sin;
                    a=Math.max(0,Math.min(t,u));b=Math.min(b,Math.max(t,u));
                    if(a>=b)continue;
                }
                if(s.tool==3){
                    if(sin==0)a=Math.max(a,Math.sqrt(xx*xx+yy*yy)/1.664);
                    else{
                        double low=a,high=Math.min(b,r/1.664);
                        if(high>a){
                            for(int k=0;k<16;k++){
                                double mid=(low+high)*.5;
                                if(Math.hypot((xx+mid*sin)/cos,yy)>mid*1.664)low=mid;else high=mid;
                            }
                            a=high;
                        }
                    }
                }else if(s.tool==4&&a<r){
                    double u=xx+r*sin,d=sq-u*u;
                    if(d<=0)a=r;
                    else{
                        double mid=r*cos;
                        a=Math.max(a,(mid-Math.sqrt(d))*cos-xx*sin);
                        if(b<r)b=Math.min(b,(mid+Math.sqrt(d))*cos-xx*sin);
                    }
                }
                if(a>=b)continue;
                int bottom=(int)Math.round((cz+(a+xx*sin)/cos)*1000);
                if(bottom>=top)continue;
                int ceiling=(int)Math.round((cz+(b+xx*sin)/cos)*1000);
                int[] next=subtract(c,bottom,ceiling);
                if(next==c||Arrays.equals(next,c))continue;
                if(!s.run||s.reverse)return -2;
                if(s.tool==3&&(axis<2||axis==2&&s.tilt!=0))return -3;
                s.index[n]=i;s.erase[n++]=next;
            }
        }
        for(int k=0;k<n;k++){
            int i=s.index[k];int[] old=cells[i];cells[i]=s.erase[k];
            if(cells[i].length!=old.length||cells[i][0]!=old[0])s.checkSplit=true;
        }
        if(n>0)dirty();return n;
    }
    static int root(int[] p,int a){
        while(p[a]!=a){p[a]=p[p[a]];a=p[a];}return a;
    }
    void connect(int i,int j,int[] offsets,int[] parents){
        int[] a=cells[i],b=cells[j];int k=0,l=0;
        while(k<a.length&&l<b.length){
            if(a[k]<b[l+1]&&b[l]<a[k+1]){
                int from=root(parents,offsets[i]+k/2),to=root(parents,offsets[j]+l/2);
                if(from!=to)parents[Math.max(from,to)]=Math.min(from,to);
            }
            if(a[k+1]<b[l+1])k+=2;else l+=2;
        }
    }
    // Union overlapping spans in adjacent columns. Each detached island is an independent solid.
    void split(List<Billet> loose){
        int[] offsets=new int[cells.length];int count=0;
        for(int i=0;i<cells.length;i++){offsets[i]=count;count+=cells[i].length/2;}
        if(count==0)return;
        int[] roots=new int[count];for(int i=0;i<count;i++)roots[i]=i;
        for(int i=0;i<cells.length;i++){
            if(i%w!=0)connect(i,i-1,offsets,roots);
            if(i>=w)connect(i,i-w,offsets,roots);
        }
        long[] sizes=new long[count];int main=0,groups=0;
        for(int i=0;i<cells.length;i++)for(int k=0;k<cells[i].length;k+=2){
            int j=root(roots,offsets[i]+k/2);
            if(sizes[j]==0)groups++;
            sizes[j]+=cells[i][k+1]-cells[i][k];if(sizes[j]>sizes[main])main=j;
        }
        if(groups<2)return;
        var parts=new HashMap<Integer,Billet>();
        for(int i=0;i<cells.length;i++){
            int[] a=cells[i];cells[i]=EMPTY;
            for(int k=0;k<a.length;k+=2){
                int j=root(roots,offsets[i]+k/2);
                if(j!=main&&sizes[j]*dx*dy<32000)continue;
                var dest=j==main?this:parts.computeIfAbsent(j,id->new Billet(length,width,height,round,w));
                int n=dest.cells[i].length;
                int[] q=Arrays.copyOf(dest.cells[i],n+2);q[n]=a[k];q[n+1]=a[k+1];dest.cells[i]=q;
            }
        }
        dirty();
        for(var part:parts.values()){
            if(profile!=null)part.profile=profile.copy();
            part.craft=craft.copy();part.changed=true;loose.add(part);
        }
    }
}
