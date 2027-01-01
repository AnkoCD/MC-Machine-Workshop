package workshop.cds6150b;

import com.mojang.blaze3d.vertex.*;
import java.util.*;

// Client-local, bounded lifetime. Emit only after an actual change of cut volume.
final class Swarf {
    private record Curl(double born,double x,double z,double spin,double vx,double vy,double vz){}
    private static final Map<Lathe.Motor,Swarf> states=new WeakHashMap<>();
    final ArrayDeque<Curl> curls=new ArrayDeque<>();
    final Random random=new Random();
    private static final Map<Mill.Drive,Swarf> mills=new WeakHashMap<>();
    static boolean milling(Mill.Drive d){return mills.containsKey(d)&&!mills.get(d).curls.isEmpty();}
    static void mill(Mill.Drive d,PoseStack.Pose pose,VertexConsumer out,int l,int ov,float dt){
        var s=d.s;var state=mills.computeIfAbsent(d,k->new Swarf(s.chip));
        double now=d.getLevel().getGameTime()+dt;
        var q=state.curls;
        if(!s.show){q.clear();state.last=s.chip;return;}
        if(state.last!=s.chip){
            var random=state.random;
            for(int i=0;i<Math.clamp(s.chip-state.last,1,5);i++){
                double a=random.nextDouble()*Math.PI*2;
                q.add(new Curl(now,s.cx()-s.p[0]+s.rad()*Math.cos(a),s.rad()*Math.sin(a),a,
                    Math.cos(a)*335,345+random.nextDouble()*465,Math.sin(a)*335));
            }
            state.last=s.chip;
        }
        while(!q.isEmpty()&&(q.size()>32||now-q.peek().born>6))q.remove();
        for(Curl curl:q){
            double t=(now-curl.born)/20;
            double x=curl.x+curl.vx*t,y=s.table()+48+s.thickness()+curl.vy*t-4905*t*t,z=curl.z+curl.vz*t;
            if(y<s.table()+45)continue;
            for(int j=0;j<14;j++)for(int v=0;v<4;v++){
                int k=v==0||v==3?j:j+1;
                double phase=k*.55+curl.spin+33*t;
                float r=v<2?2:5,co=(float)Math.cos(phase),sn=(float)Math.sin(phase);
                out.addVertex(pose,(float)x+r*co,(float)y+r*sn,(float)z+.9f*k).setColor(j%2==0?0xffb3cddd:0xfffafafa)
                    .setUv(.5f,.5f).setOverlay(ov).setLight(l).setNormal(pose,co,sn,0);
            }
        }
    }
    static boolean visible(Lathe.Motor m){return states.containsKey(m)&&!states.get(m).curls.isEmpty();}
    int last;
    Swarf(int count){last=count;}
    static void draw(Lathe.Motor m,PoseStack.Pose pose,VertexConsumer out,int l,int ov,float dt){
        var a=m.sim;
        var state=states.computeIfAbsent(m,k->new Swarf(a.chips));
        double now=m.getLevel().getGameTime()+dt;
        var q=state.curls;
        if(!a.showChips){q.clear();state.last=a.chips;return;}
        if(a.chips!=state.last&&a.loaded()){
            int n=Math.clamp(a.chips-state.last,1,5);
            for(int i=0;i<n;i++){
                Random r=state.random;
                q.add(new Curl(now,-.35+(a.drill?a.length():a.tip())*.001,a.drill?.01:a.radius()*.001,
                    r.nextDouble()*6.28,r.nextDouble()*.90-.55,1.05+r.nextDouble()*.93,.45+r.nextDouble()*.76));
            }
        }
        state.last=a.chips;
        while(!q.isEmpty()&&(q.size()>45||now-q.peek().born>12))q.remove();
        for(Curl c:q){
            double t=(now-c.born)/20;
            double x=c.x+t*c.vx,y=1.13+t*c.vy-4.905*t*t,z=c.z+t*c.vz;
            if(y<.56||z>.51)continue;
            for(int j=0;j<20;j++)for(int v=0;v<4;v++){
                int k=(v==0||v==3)?j:j+1;
                double phase=k*.58+c.spin+t*30;
                float u=(float)Math.cos(phase),w=(float)Math.sin(phase);
                float radius=v<2?.006f:.011f;
                out.addVertex(pose,(float)x+u*radius,(float)y+w*radius,(float)z+.0016f*k)
                    .setColor(j%3==0?0xff92b7d5:0xfff3faff).setUv(.98f,.98f).setOverlay(ov)
                    .setLight(l).setNormal(pose,u,w,0);
            }
        }
    }
}

