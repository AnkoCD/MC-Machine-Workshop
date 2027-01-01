package workshop.cds6150b;

import java.util.*;
import static java.lang.Math.*;

// Recover a straight kerf from the material itself. This also works on old
// saves, either offcut, and bars transferred to another machine. Nothing
// about the solid (including holes crossing a cut) is interpolated.
final class SawPlanes {
    record Shade(float nx,float nz,int floor) {}
    private final Map<Integer,Shade> ends=new HashMap<>(), risers=new HashMap<>();
    private final Billet b;
    private final int stride;

    // Each row can cross both sides of a kerf. Never join opposite sides or
    // different cutting depths. Track only runs with a continuous neighbour.
    private static final class Run {
        final int row,sign,floor;
        int[] indices=new int[8];
        int n;
        Run(int row,int sign,int floor){this.row=row;this.sign=sign;this.floor=floor;}
        void add(int i){
            if(n==indices.length)indices=Arrays.copyOf(indices,n*2);
            indices[n++]=i;
        }
    }
    SawPlanes(Billet b){
        this.b=b;stride=b.w+1;
        Run[] previous=new Run[stride],current=new Run[stride];
        for(int j=0;j<b.h;j++){
            int left=0;
            for(int i=0;i<=b.w;i++){
                int right=i==b.w?0:Billet.top(b.cells[j*b.w+i]);
                if(left!=right){
                    int sign=left>right?1:-1, floor=min(left,right);
                    Run run=match(previous,i,sign,floor);
                    if(run==null&&i>0)run=match(previous,i-1,sign,floor);
                    if(run==null&&i<b.w)run=match(previous,i+1,sign,floor);
                    if(run==null)run=new Run(j,sign,floor);
                    run.add(i);current[i]=run;
                }
                left=right;
            }
            for(int i=0;i<stride;i++)if(previous[i]!=null){
                finish(previous[i]);previous[i]=null;
            }
            var tmp=current;current=previous;previous=tmp;
        }
        for(var r:previous)if(r!=null)finish(r);
    }
    private static Run match(Run[] runs,int i,int sign,int floor){
        Run r=runs[i];
        if(r==null||r.sign!=sign||r.floor!=floor)return null;
        runs[i]=null;return r;
    }
    private void finish(Run run){
        int n=run.n;int[] e=run.indices;
        // A plane must persist across many rows; do not round off a keyway,
        // a shoulder or a short segment of a drilled hole.
        if(n<Math.min(24,Math.max(12,b.h/2))||Math.abs(e[0]-e[n-1])<2)return;
        double sum=0,moment=0,half=(n-1)*.5;
        for(int k=0;k<n;k++){
            double x=b.edgeX(e[k]);sum+=x;moment+=(k-half)*x;
        }
        double perRow=12*moment/(n*(n*(double)n-1));
        double slope=perRow/b.dy;
        if(abs(slope)>1.02)return;
        double step=b.steps==null?b.dx:.25;
        for(int k=0;k<n;k++){
            if(abs(b.edgeX(e[k])-sum/n-perRow*(k-half))>step*.70+1e-6)return;
            if(k>0&&(e[k]-e[k-1])*slope<0)return;
        }
        double nx=run.sign/hypot(1,slope);
        var shade=new Shade((float)nx,(float)(-nx*slope),run.floor);
        for(int k=0;k<n;k++){
            int key=(run.row+k)*stride;
            ends.put(key+e[k],shade);
            if(k>0&&e[k]!=e[k-1])risers.put(key+min(e[k],e[k-1]),shade);
        }
    }
    Shade get(int column,int row,int nx,int nz,int floor){
        var map=nx==0?risers:ends;
        if(map.isEmpty())return null;
        Shade s=map.get(row*stride+column);
        return s!=null&&s.floor==floor&&s.nx*nx+s.nz*nz>0?s:null;
    }
}
