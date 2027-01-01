package workshop.cds6150b;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import java.io.*;
import org.joml.Vector3f;
import org.joml.Matrix4f;
import org.joml.Intersectionf;
import net.minecraft.world.phys.Vec3;
import static workshop.cds6150b.Lathe.*;

@EventBusSubscriber(modid=ID,value=Dist.CLIENT)
public class LatheRenderer implements BlockEntityRenderer<Motor> {
    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers e){
        e.registerBlockEntityRenderer(MOTOR.get(),ctx->new LatheRenderer());
    }
    private static final ResourceLocation TEX=ResourceLocation.fromNamespaceAndPath(ID,"textures/machine.png");
    private final float[][] parts=new float[68][];
    static LatheRenderer instance;
    final float[][] bounds=new float[68][6];
    public LatheRenderer(){
        try(var in=new DataInputStream(new BufferedInputStream(LatheRenderer.class.getResourceAsStream("/assets/"+ID+"/machine.bin")))){
            for(int i=0;i<parts.length;i++){
                int count=in.readInt();
                if(count<0||count>1000000||count%3!=0)throw new IOException("Invalid geometry");
                float[] a=parts[i]=new float[count*9];
                for(int j=0;j<a.length;j++)a[j]=in.readFloat();
                float[] b=bounds[i];
                for(int j=0;j<a.length;j+=9)for(int k=0;k<3;k++){
                    b[k]=j==0?a[j+k]:Math.min(b[k],a[j+k]);
                    b[k+3]=j==0?a[j+k]:Math.max(b[k+3],a[j+k]);
                }
            }
            instance=this;
        }catch(IOException ex){throw new UncheckedIOException(ex);}
    }
    @Override public AABB getRenderBoundingBox(Motor m){return new AABB(m.getBlockPos()).inflate(2.8,1.6,2.8);}
    @Override public int getViewDistance(){return 40;}
    @Override public void render(Motor m,float dt,PoseStack ps,MultiBufferSource buffers,int light,int overlay){
        var camera=net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
        int lod=camera.getPosition().distanceToSqr(m.getBlockPos().getCenter())>100?16:0;
        hover=m==Wheels.active?Wheels.focus:-1;
        assembly(m,dt,ps,buffers.getBuffer(RenderType.entityCutoutNoCull(TEX)),light,overlay,lod);
    }
    // Replay the same transforms with a local ray instead of a vertex buffer.
    private int hover,hit;
    private float nearest;
    float distance(){return nearest;}
    private Vector3f origin,dir;
    int pick(Motor m,Vec3 eye,Vec3 ray){
        origin=eye.subtract(Vec3.atLowerCornerOf(m.getBlockPos())).toVector3f();
        dir=ray.toVector3f();nearest=7;hit=-1;
        assembly(m,1,new PoseStack(),null,0,0,0);
        return hit;
    }
    void intersect(int id,PoseStack ps){
        float[] b=bounds[id],a=parts[id];
        var inv=new Matrix4f(ps.last().pose()).invert();
        var o=inv.transformPosition(new Vector3f(origin));
        var d=inv.transformDirection(new Vector3f(dir));
        if(!Intersectionf.testRayAab(o.x,o.y,o.z,d.x,d.y,d.z,b[0]-.001f,b[1]-.001f,b[2]-.001f,b[3]+.001f,b[4]+.001f,b[5]+.001f))return;
        for(int j=0;j<a.length;j+=27){
            float t=Intersectionf.intersectRayTriangle(o.x,o.y,o.z,d.x,d.y,d.z,
                a[j],a[j+1],a[j+2],a[j+9],a[j+10],a[j+11],a[j+18],a[j+19],a[j+20],1e-10f);
            if(t>=0&&t<nearest){nearest=t;hit=(id>=32&&id<36)||id==61?1:id>=64?9:id>=62?0:id;}
        }
    }
    void assembly(Motor m,float dt,PoseStack ps,VertexConsumer out,int light,int overlay,int lod){
        ps.pushPose();
        ps.translate(.5,0,.5);
        ps.mulPose(Axis.YP.rotationDegrees(-m.getBlockState().getValue(FACE).toYRot()));
        ps.scale(SCALE,SCALE,SCALE);
        ps.translate(.14,.001,.045);
        draw(lod,ps,out,light,overlay);
        var a=m.sim;
        if(out!=null&&a.heat>0)ps.translate(0,Math.sin((m.getLevel().getGameTime()+dt)*2.7)*a.heat*.000045,0);
        handles(a,ps,out,light,overlay);
        wheelRad(62,ps,out,light,overlay,Axis.XP,0,.775,.238,m.prevLead+dt*(m.lead-m.prevLead));
        wheelRad(63,ps,out,light,overlay,Axis.XP,0,.700,.238,m.prevRod+dt*(m.rod-m.prevRod));
        if(out!=null&&lod==0)Swarf.draw(m,ps.last(),out,light,overlay,dt);
        ps.pushPose();
        ps.translate(-.35,1.13,0);
        ps.mulPose(Axis.XP.rotation(m.previous+dt*(m.angle-m.previous)));
        ps.pushPose();
        ps.translate(.35,-1.13,0);
        draw(a.fixture==0?lod+1:31+a.fixture,ps,out,light,overlay);
        int jaws=a.jawCount();
        for(int i=0;i<jaws;i++){
            ps.pushPose();
            pivot(ps,Axis.XP,0,1.13,0,i*2*Math.PI/jaws);
            ps.translate(0,a.gripRadius()*.001,0);
            draw(61,ps,out,light,overlay);
            ps.popPose();
        }
        ps.popPose();
        if(out!=null&&a.loaded()){
            int slices=lod==0?40:10;
            float r=a.out[0]*1e-6f;
            if(a.solid==null)ring(ps.last(),out,light,overlay,slices,-.014f,r,0,r,1);
            stock(a,ps.last(),out,light,overlay,slices);
        }
        ps.popPose();
        ps.pushPose();
        ps.translate((a.z-260)*.001,0,0);
        draw(lod+2,ps,out,light,overlay);
        wheel(lod+3,ps,out,light,overlay,Axis.ZP,-.235,.702,0,-(a.z-260)/25);
        ps.translate(0,0,(a.r-28)*.001);
        draw(lod+4,ps,out,light,overlay);
        wheel(lod+5,ps,out,light,overlay,Axis.ZP,-.162,.962,0,(a.r-28)/5);
        pivot(ps,Axis.YP,-.09,0,.133,a.rad());
        draw(lod+6,ps,out,light,overlay);
        wheel(lod+7,ps,out,light,overlay,Axis.XP,0,1.033,.133,-a.c/4);
        ps.translate(-a.c*.001,0,0);
        draw(lod+8,ps,out,light,overlay);
        pivot(ps,Axis.YP,-.09,0,.133,a.tool*Math.PI/2);
        draw(lod+9,ps,out,light,overlay);
        if(lod==0)for(int i=0;i<4;i++)if(a.missing!=i)draw(64+i,ps,out,light,overlay);
        ps.popPose();
        if(a.drill)ps.translate((a.tail-665)*.001,0,0);
        draw(lod+10,ps,out,light,overlay);
        wheel(lod+11,ps,out,light,overlay,Axis.XP,0,1.13,0,-a.q/5);
        ps.translate(-a.q*.001,0,0);
        draw(lod+12,ps,out,light,overlay);
        if(a.missing!=4)draw(lod+(a.drill?14:13),ps,out,light,overlay);
        if(a.drill&&a.missing!=4&&out==null)draw(15,ps,out,light,overlay);
        if(a.drill&&a.missing!=4&&out!=null){
            float k=Cut.DIA[a.bit]/16f;
            ps.translate(0,1.13,0);ps.scale(1,k,k);ps.translate(0,-1.13,0);
            // Stretch the point and body separately while keeping the apex fixed.
            float split=(float)(.315+.008/Math.tan(Math.toRadians(59)));
            float end=(float)(.315+a.cone()*.001);
            for(int b=0;b<2;b++){
                float anchor=b==0?.315f:.405f;
                float scale=(end-anchor)/(split-anchor);
                ps.pushPose();ps.translate(anchor,0,0);ps.scale(scale,1,1);ps.translate(-anchor,0,0);
                faces(parts[lod+15],ps,out,light,overlay,b,split);
                ps.popPose();
            }
        }
        ps.popPose();
    }
    void handles(Cut s,PoseStack p,VertexConsumer o,int l,int ov){
        int fan=s.fan(),col=fan%8;
        double[] ced={-2.96,2.86,-2.52,2.44};
        wheelRad(36,p,o,l,ov,Axis.ZP,-1.09782,1.28645,0,ced[col%4]);
        wheelRad(37,p,o,l,ov,Axis.ZP,-.93854,1.2734,0,fan<8?-2.74:2.74);
        wheelRad(38,p,o,l,ov,Axis.ZP,-.8227,1.1081,0,Math.PI*(.32-.66*(col+.5)/8));
        wheelRad(39,p,o,l,ov,Axis.ZP,-1.15212,1.03415,0,s.left?-2.05:-1.15);
        wheelRad(40,p,o,l,ov,Axis.ZP,-.97836,1.0298,0,s.expanded?-1.95:-1.25);
        wheelRad(41,p,o,l,ov,Axis.ZP,-1.14488,.7427,0,switch(s.system){case 1->Math.PI/2;case 2->-Math.PI/2;case 3->Math.PI;default->0;});
        wheelRad(42,p,o,l,ov,Axis.ZP,-1.01094,.7427,0,.88-(s.rate%5)*.44);
        wheelRad(43,p,o,l,ov,Axis.ZP,-1.01094,.7427,0,s.rate%2==0?.72:-.55);
        wheelRad(44,p,o,l,ov,Axis.ZP,-.88786,.7427,0,s.shaft<4?-2.52+s.shaft*.45:1.48-(s.shaft-4)*.47);
        double clutch=!s.run?0:s.reverse?.32:-.32;
        wheelRad(45,p,o,l,ov,Axis.XP,0,.643,.286,clutch);
        wheelRad(47,p,o,l,ov,Axis.YP,-1.425,0,-.265,s.door?-1.65:0);
        wheelRad(48,p,o,l,ov,Axis.ZP,-.84,1.05,0,s.power?-.785:.785);
        wheelRad(49,p,o,l,ov,Axis.ZP,-.740888,.77924,0,s.coolant?-.55:.55);
        draw(58,p,o,l,ov);draw(60,p,o,l,ov);
        p.pushPose();
        p.translate((s.z-260)*.001,0,0);
        wheelRad(46,p,o,l,ov,Axis.XP,0,.625,.238,clutch);
        wheelRad(50,p,o,l,ov,Math.abs(s.feed)==2?Axis.XP:Axis.ZP,.115,.852,.312,s.nut()?0:-.28*Math.signum(s.feed));
        wheelRad(51,p,o,l,ov,Axis.ZP,.095,.661,0,s.nut()?-.65:.2);
        draw(55,p,o,l,ov);draw(56,p,o,l,ov);draw(57,p,o,l,ov);
        p.translate(0,0,(s.r-28)*.001);
        pivot(p,Axis.YP,-.09,0,.133,s.rad());p.translate(-s.c*.001,0,0);
        draw(59,p,o,l,ov);p.popPose();
        p.pushPose();if(s.drill)p.translate((s.tail-665)*.001,0,0);
        wheelRad(53,p,o,l,ov,Axis.YP,.555,0,.04,s.locked?.85:0);
        wheelRad(54,p,o,l,ov,Axis.ZP,.782,1.051,0,s.bodyLock?.4:0);
        p.popPose();
    }
    void wheelRad(int id,PoseStack p,VertexConsumer o,int l,int ov,Axis axis,double x,double y,double z,double angle){
        p.pushPose();pivot(p,axis,x,y,z,angle);draw(id,p,o,l,ov);p.popPose();
    }
    void pivot(PoseStack p,Axis axis,double x,double y,double z,double angle){
        p.translate(x,y,z);p.mulPose(axis.rotation((float)angle));p.translate(-x,-y,-z);
    }
    void wheel(int id,PoseStack p,VertexConsumer o,int l,int ov,Axis axis,double x,double y,double z,double turns){
        p.pushPose();pivot(p,axis,x,y,z,turns*Math.PI*2);draw(id,p,o,l,ov);p.popPose();
    }
    void part(Cut s,PoseStack p,MultiBufferSource buffers,int light,int overlay,float scale,float yaw){
        p.pushPose();
        p.mulPose(Axis.YP.rotation(yaw));
        p.scale(scale,scale,scale);
        p.translate(-s.length()*.0005,0,0);
        stock(s,p.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(TEX)),light,overlay,96);
        p.popPose();
    }
    // Revolve only profile breakpoints. Inner faces have reversed normals.
    void stock(Cut a,PoseStack.Pose p,VertexConsumer o,int l,int ov,int slices){
        if(a.solid!=null){MillView.mesh(a.solid,p,o,l,ov,true);return;}
        int last=a.out.length-1;
        for(int side=0;side<2;side++){
            int[] profile=side==0?a.out:a.in;
            int start=0;
            for(int i=1;i<=last;i++){
                if(side==0&&(a.thread[i]!=0||a.thread[i-1]!=0)){
                    if(start<i-1)ring(p,o,l,ov,slices,start*.000125f,profile[start]*1e-6f,(i-1)*.000125f,profile[i-1]*1e-6f,1);
                    helical(a,p,o,l,ov,slices,i-1,i);
                    start=i;continue;
                }
                if(i!=last&&Math.abs(profile[i-1]+profile[i+1]-2*profile[i])<=1)continue;
                if(profile[i]!=0||profile[start]!=0)
                    ring(p,o,l,ov,slices,start*.000125f,profile[start]*1e-6f,i*.000125f,profile[i]*1e-6f,side==0?1:-1);
                start=i;
            }
        }
        ring(p,o,l,ov,slices,0,a.in[0]*1e-6f,0,a.out[0]*1e-6f,1);
        ring(p,o,l,ov,slices,last*.000125f,a.out[last]*1e-6f,last*.000125f,a.in[last]*1e-6f,1);
    }
    void helical(Cut a,PoseStack.Pose p,VertexConsumer o,int l,int ov,int n,int i,int j){
        for(int k=0;k<n;k++){
            for(int v=0;v<4;v++){
                double turn=(v==0||v==3?k:k+1)/(double)n;
                float cy=(float)Math.cos(turn*Math.PI*2),sz=(float)Math.sin(turn*Math.PI*2);
                int t=v<2?i:j;
                float r=(float)(a.surface(t,turn)*1e-6);
                float slope=(float)((a.surface(i,turn)-a.surface(j,turn))/125);
                float w=(float)(1/Math.sqrt(1+slope*slope));
                o.addVertex(p,t*.000125f,r*cy,r*sz).setColor(0xffc0cbd1)
                    .setUv(.98f,.98f).setOverlay(ov).setLight(l).setNormal(p,slope*w,w*cy,w*sz);
            }
        }
    }
    void ring(PoseStack.Pose p,VertexConsumer o,int l,int ov,int n,float x,float r,float u,float h,int sign){
        float len=(float)Math.hypot(x-u,r-h);
        if(len==0)return;
        float nx=sign*(r-h)/len,nr=sign*(u-x)/len;
        int color=sign<0?0xff637681:Math.max(r,h)>.03999f?0xff929ca6:0xffd2dce2;
        for(int i=0;i<n;i++){
            for(int v=0;v<4;v++){
                double ang=2*Math.PI*(v==0||v==3?i:i+1)/n;
                float cy=(float)Math.cos(ang),sz=(float)Math.sin(ang);
                float radius=v<2?r:h;
                o.addVertex(p,v<2?x:u,radius*cy,radius*sz).setColor(color)
                    .setUv(.98f,.98f).setOverlay(ov).setLight(l).setNormal(p,nx,nr*cy,nr*sz);
            }
        }
    }
    private void draw(int id,PoseStack ps,VertexConsumer out,int light,int overlay){
        if(out==null){intersect(id,ps);return;}
        if(id==hover&&(id>=36||Wheels.axis(id)>=0))light=0xf000f0;
        faces(parts[id],ps,out,light,overlay,-1,0);
    }
    void faces(float[] a,PoseStack ps,VertexConsumer out,int light,int overlay,int section,float split){
        var pose=ps.last();
        // Minecraft's entity layer expects quads. Repeat the third corner of each triangle.
        for(int i=0;i<a.length;i+=27){
            if(section>=0&&(((a[i]+a[i+9]+a[i+18])/3<split?0:1)!=section))continue;
            for(int v=0;v<4;v++){
                int j=i+Math.min(v,2)*9;
                out.addVertex(pose,a[j],a[j+1],a[j+2]).setColor(0xff000000|(int)a[j+8])
                   .setUv(a[j+6],a[j+7]).setOverlay(overlay).setLight(light)
                   .setNormal(pose,a[j+3],a[j+4],a[j+5]);
            }
        }
    }
}
