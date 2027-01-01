package workshop.cds6150b;

final class ProcessPlan {
    // Emit the difference of two ordered interval lists in micrometres.
    interface Gap {void span(int lo,int hi);}
    static void removed(int[] now,int[] after,Gap gap){
        if(now==after)return;
        int j=0;
        for(int i=0;i<now.length;i+=2){
            int at=now[i],end=now[i+1];
            while(j<after.length&&after[j+1]<=at)j+=2;
            for(;j<after.length&&after[j]<end;j+=2){
                if(at<after[j])gap.span(at,after[j]);
                at=Math.max(at,after[j+1]);
                if(at>=end)break;
            }
            if(at<end)gap.span(at,end);
        }
    }
}
