package workshop.cds6150b;

import java.util.*;
import static java.lang.Math.*;

// Measurements are made from occupied intervals. Coordinates start at the take-off end.
final class SawSection {
    record Grip(double left,double right,double low,double high,double contact){
        boolean secure(){return contact>=6-1e-6&&right-left>=2&&right-left<=104.001&&high-low>=1;}
        double opening(){return right-left;}
    }
    static Grip grip(Billet b,double from,int angle){
        Rotary pose=angle==0?null:new Rotary(angle*.1);
        if(b==null)return new Grip(-40,40,0,80,0);
        double end=min(b.length,from+12);
        if(from>=end||from<0)return new Grip(0,0,0,0,0);
        int first=b.col(from-b.length*.5),last=b.col(end-b.length*.5-1e-7);
        int lo=b.h,hi=-1,z0=b.zMax,z1=0;
        int[] rear=new int[last-first+1],front=new int[rear.length];
        Arrays.fill(rear,b.h);Arrays.fill(front,-1);
        for(int i=first;i<=last;i++)for(int j=0;j<b.h;j++){
            int[] c=pose==null?b.cells[j*b.w+i]:pose.section(b,b.x(i),b.y(j));if(c.length==0)continue;
            // Clearance above the bed. A gap or a single point cannot serve as a contact.
            boolean contact=false;
            for(int k=0;k<c.length;k+=2)if(c[k+1]-max(500,c[k])>=500){contact=true;break;}
            if(!contact)continue;
            rear[i-first]=min(rear[i-first],j);front[i-first]=max(front[i-first],j);
            lo=min(lo,j);hi=max(hi,j);z0=min(z0,c[0]);z1=max(z1,Billet.top(c));
        }
        if(hi<lo)return new Grip(0,0,0,0,0);
        double best=0,run=0;
        for(int i=first;i<=last;i++){
            if(rear[i-first]==lo&&front[i-first]==hi)
                run+=min(end,b.edgeX(i+1))-max(from,b.edgeX(i));
            else run=0;
            best=max(best,run);
        }
        return new Grip(b.edgeX(0)+lo*b.dy-b.width*.5,(hi+1)*b.dy-b.width*.5,z0*.001,z1*.001,best);
    }
    static double datum(Billet b,int row,boolean rear){
        for(int i=0;i<b.w;i++){
            int x=rear?b.w-1-i:i;
            if(b.cells[row*b.w+x].length>0)return b.edgeX(rear?x+1:x);
        }
        return Double.NaN;
    }
    static double centre(Billet b,boolean rear){
        double l=datum(b,b.h/2-1,rear),r=datum(b,b.h/2,rear);
        if(!Double.isFinite(l)||!Double.isFinite(r))return Double.NaN;
        return (l+r)*.5;
    }
    // Union only face-neighbours with strictly positive depth overlap.
    // Unlike mill debris filtering, a saw keeps even the smallest separated island.
    record Piece(Billet billet,double start){}
    static List<Piece> pieces(Billet b){
        int count=0;
        int[] offset=new int[b.cells.length];
        for(int i=0;i<b.cells.length;i++){offset[i]=count;count+=b.cells[i].length/2;}
        int[] parents=new int[count];Arrays.setAll(parents,i->i);
        for(int i=0;i<b.cells.length;i++){
            if(i%b.w!=0)b.connect(i,i-1,offset,parents);
            if(i>=b.w)b.connect(i,i-b.w,offset,parents);
        }
        Map<Integer,int[]> ranges=new LinkedHashMap<>();
        for(int i=0;i<b.cells.length;i++)for(int n=0;n<b.cells[i].length/2;n++){
            int root=Billet.root(parents,offset[i]+n);
            int[] range=ranges.computeIfAbsent(root,k->new int[]{b.w,0});
            range[0]=min(range[0],i%b.w);range[1]=max(range[1],i%b.w+1);
        }
        if(ranges.size()<=1)return List.of(new Piece(b,0));
        if(ranges.size()>128)return List.of(); // preserve the complete solid for unloading
        List<Piece> result=new ArrayList<>();
        for(var entry:ranges.entrySet()){
            int left=entry.getValue()[0],right=entry.getValue()[1];
            var piece=b.crop(left,right);
            for(int j=0;j<b.h;j++)for(int i=left;i<right;i++){
                int ix=j*b.w+i;
                int[] src=b.cells[ix],selected=src;
                if(src.length==0)continue;
                if(src.length==2){
                    if(Billet.root(parents,offset[ix])==entry.getKey())continue;
                    selected=Billet.EMPTY;
                }else{
                    int n=0;int[] tmp=new int[src.length];
                    for(int k=0;k<src.length;k+=2)if(Billet.root(parents,offset[ix]+k/2)==entry.getKey()){
                        tmp[n++]=src[k];tmp[n++]=src[k+1];
                    }
                    if(n==src.length)continue;
                    selected=n==0?Billet.EMPTY:Arrays.copyOf(tmp,n);
                }
                int start=piece.w==right-left?i-left:b.steps[i]-b.steps[left];
                int end=piece.w==right-left?start+1:b.steps[i+1]-b.steps[left];
                Arrays.fill(piece.cells,j*piece.w+start,j*piece.w+end,selected);
            }
            result.add(new Piece(piece,b.edgeX(left)));
        }
        result.sort(Comparator.comparingDouble(p->p.start()+p.billet().length*.5));
        return result;
    }
}
