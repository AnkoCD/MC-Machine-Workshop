package workshop.cds6150b;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import static workshop.cds6150b.Saw.*;
import workshop.cds6150b.Saw.Drive;

@EventBusSubscriber(modid=Lathe.ID,value=Dist.CLIENT)
final class SawView extends SawRig implements BlockEntityRenderer<Drive> {
    static final RenderType SURFACE=RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(Lathe.ID,"textures/mill_white.png"));
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e){e.registerBlockEntityRenderer(TYPE.get(),ctx->new SawView());
        e.registerBlockEntityRenderer(Roller.TYPE.get(),ctx->new RollView());}
    @Override public AABB getRenderBoundingBox(Drive d){return new AABB(d.getBlockPos()).inflate(12,2.6,12);}
    static final class RollView implements BlockEntityRenderer<Roller.Stand>{
        final SawView rig=new SawView();
        @Override public void render(Roller.Stand stand,float frame,PoseStack p,MultiBufferSource src,int l,int ov){
            var d=stand.linked(true);if(d==null)d=stand.linked(false);
            double phase=d==null?0:d.s.travel*K/14;
            rig.ps=p;rig.out=src.getBuffer(SURFACE);rig.light=l;rig.overlay=ov;
            p.pushPose();p.translate(.5,0,.5);p.mulPose(Axis.YP.rotationDegrees(-stand.face().toYRot()));
            p.scale((float)U,(float)U,(float)U);
            for(int side:new int[]{-1,1}){
                rig.box(96*side,129,0,21,250,42,NAVY);
                rig.box(96*side,7,0,41,14,163,INK);
                rig.box(96*side,259,0,20,33,249,BLUEGREY);
                rig.box(107*side,266,0,3,6,240,AMBER);
            }
            rig.box(0,69,0,194,21,21,IRON);
            if(d!=null&&stand.getBlockPos().equals(d.getBlockPos().relative(d.face(),2))){
                for(int side:new int[]{-1,1}){
                    rig.box(side*108,202,0,8,39,146,NAVY);
                    for(int i=0;i<8;i++)rig.box(side*113,202,16*i-56,5,20,11,i<d.s.pending()?MINT:INK);
                }
            }
            for(int k=-2;k<=2;k++){
                var old=rig.push(-91,271,k*50);
                rig.m.rotateY((float)(Math.PI/2));rig.m.rotateZ((float)phase);
                rig.drum(0,0,0,14,182,CHROME);
                rig.box(0,13.7,91,4,1,178,BLUEGREY);
                rig.drum(0,0,182,6,17,INK);rig.box(0,2,200,3,8,2,PAINT);
                rig.m=old;
            }
            p.popPose();rig.ps=null;rig.out=null;
        }
    }
    PoseStack ps;
    VertexConsumer out;
    MultiBufferSource buffers;
    int light,overlay;
    boolean hover;
    @Override public void render(Drive d,float delta,PoseStack p,MultiBufferSource src,int l,int ov){
        ps=p;buffers=src;out=src.getBuffer(SURFACE);light=l;overlay=ov;
        hover=SawPanel.active==d&&Minecraft.getInstance().screen==null&&!Minecraft.getInstance().options.hideGui;
        p.pushPose();p.translate(.5,0,.5);p.mulPose(Axis.YP.rotationDegrees(-d.face().toYRot()));
        p.scale((float)U,(float)U,(float)U);
        build(d.s,d.rotation+(d.s.run?delta*(d.s.speed+1)*.16:0));
        if(d==SawPanel.previewDrive&&d.s.stock==null){
            var ghost=SawPanel.preview;
            p.pushPose();p.translate(0,TABLE,0);
            p.mulPose(Axis.YP.rotation((float)(Math.PI/2-ghost.radians())));
            p.scale((float)K,(float)K,(float)K);
            p.translate(-ghost.offset(),0,0);
            double len=ghost.span(),w=ghost.stock.width,h=ghost.stock.height;
            int color=SawPanel.previewProblem==null?MINT:RED;
            for(int side:new int[]{-1,1}){
                for(int sign:new int[]{-1,1}){
                    box(0,(sign+1)*h/2,side*w/2,len,1.5,1.5,color);
                    box(side*len/2,h/2,sign*w/2,1.5,h,1.5,color);
                    box(side*len/2,(sign+1)*h/2,0,1.5,1.5,w,color);
                }
            }
            p.popPose();
        }
        if(d.s.stock!=null){
            p.translate(0,TABLE,0);
            p.mulPose(Axis.YP.rotation((float)(Math.PI/2-d.s.radians())));
            p.scale((float)K,(float)K,(float)K);
            p.translate(-d.s.offset(),0,0);
            if(d.s.roll!=0){
                p.translate(0,d.s.stock.height*.5,0);
                p.mulPose(Axis.XP.rotationDegrees(-d.s.roll*.1f));
                p.translate(0,-d.s.stock.height*.5,0);
            }
            MillView.draw(d.s.stock,p,src,l,ov);
        }
        p.popPose();ps=null;buffers=null;out=null;
    }
    @Override void label(String text,double x,double y,double z,float size,int color){
        var f=Minecraft.getInstance().font;ps.pushPose();
        ps.mulPose(m);ps.translate(x,y,z);ps.scale(size,-size,size);
        f.drawInBatch(text,-f.width(text)/2f,0,color,false,ps.last().pose(),buffers,Font.DisplayMode.NORMAL,0,light);
        ps.popPose();out=buffers.getBuffer(SURFACE);
    }
    @Override void face(Vector3f a,Vector3f b,Vector3f c,Vector3f d,int col){
        Vector3f n=new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        if(n.lengthSquared()<1e-9)return;
        n.normalize();
        int color=0xff000000|(hover&&part!=null&&part==SawPanel.focus?GOLD:col);
        vertex(a,n,color);vertex(b,n,color);vertex(c,n,color);vertex(d,n,color);
    }
    void vertex(Vector3f v,Vector3f n,int color){
        var pose=ps.last();
        out.addVertex(pose,v.x,v.y,v.z).setColor(color).setUv(.5f,.5f).setOverlay(overlay).setLight(light).setNormal(pose,n.x,n.y,n.z);
    }
}
