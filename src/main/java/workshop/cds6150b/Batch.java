package workshop.cds6150b;

import java.util.Arrays;
import java.util.function.Supplier;
import static workshop.cds6150b.SawCut.Key.*;

// Only straight, flat, constant-section stock can enter automatic production.
// A cycle owns no items: delivery moves pieces from stock to the drive's queue.
final class Batch {
    record Plan(int count,int cuts,double left){}
    static Plan forecast(SawCut s){
        int n=0,cuts=0;double len=s.span();
        if(s.stock==null||s.angle!=0||s.depth!=0||s.keepRear||s.datum!=0)return new Plan(0,0,len);
        double actual=s.grid(s.setpoint());
        while(n<s.batch-s.completed){
            if(Math.abs(len-actual)<1e-6){n++;len=0;break;}
            if(len-s.setpoint()-2<14-1e-7)break;
            len-=actual+2;n++;cuts++;
        }
        return new Plan(n,cuts,len);
    }
    static boolean uniform(Billet b){
        if(b==null)return false;
        for(int j=0;j<b.h;j++)for(int i=1;i<b.w;i++)
            if(!Arrays.equals(b.cells[j*b.w],b.cells[j*b.w+i]))return false;
        return true;
    }
    static void stop(SawCut s,String why){s.automatic=false;s.run=false;s.note=why;}
    static void start(SawCut s,int slots,Supplier<String> check){
        if(s.run||s.raising||s.emergency||s.broken){s.note="请先停机并复位";return;}
        if(s.stock==null||s.angle!=0||s.depth!=0||s.keepRear||s.datum!=0){
            s.note="批量仅支持平端直切、出料侧、轴线、全切";return;
        }
        if(s.completed>=s.batch)s.resetBatch();
        s.automatic=true;
        if(!s.parked()||s.batchCut&&s.clamped&&!s.done){
            if(s.done){s.raising=true;return;}
            if(!s.batchCut){stop(s,"请先完成手动切口");return;}
            String error=check.get();
            if(error!=null){stop(s,error);return;}
            s.command(START,1);if(!s.run)s.automatic=false;
            return;
        }
        advance(s,slots,check);
    }
    static void advance(SawCut s,int slots,Supplier<String> check){
        if(!s.automatic||!s.parked())return;
        if(s.done){
            if(!s.batchCut||s.parts().size()!=2){stop(s,"请手动取件");return;}
            if(s.output.size()>=slots){stop(s,"出料位已满，请取件再继续");return;}
            var rear=s.parts().getLast();
            s.output.add(s.side(true));s.completed++;s.batchCuts++;s.batchCut=false;
            s.free=true;s.next(rear.billet(),rear.start());s.free=false;
        }
        if(s.completed>=s.batch){stop(s,"批量完成 · 请取件和余料");return;}
        if(s.output.size()>=slots){stop(s,"出料位已满，请取件再继续");return;}
        if(!uniform(s.stock)){stop(s,"截面变化或有旧切口，请单刀操作");return;}
        if(s.clamped){stop(s,"请先松夹，再启动批量");return;}
        if(Math.abs(s.span()-s.grid(s.setpoint()))<1e-6){
            if(s.completed==0){stop(s,"整料已经等长，请直接卸料");return;}
            String error=check.get();if(error!=null){stop(s,error);return;}
            s.output.add(s.stock);s.completed++;s.mount(null);
            stop(s,s.completed==s.batch?"尾段等长 · 无需再切":"尾段已收取 · 余料用尽");return;
        }
        double previous=s.front();
        s.free=false;
        if(!s.align()||!s.valid()){s.move(previous);stop(s,"余料不足，已保留完成件");return;}
        String error=check.get();
        if(error!=null){s.move(previous);stop(s,error);return;}
        s.command(VISE,1);
        if(!s.clamped){s.automatic=false;return;}
        s.command(START,1);
        if(s.run)s.batchCut=true;else s.automatic=false;
    }
}
