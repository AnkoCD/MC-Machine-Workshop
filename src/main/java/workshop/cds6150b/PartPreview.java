package workshop.cds6150b;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30;
import java.util.function.Consumer;

// Only the workpiece is supersampled. Text stays at native resolution.
final class PartPreview {
    private static TextureTarget high,half;
    static int samples,frames;
    private static TextureTarget target(TextureTarget t,int width,int height,boolean depth){
        if(t==null)t=new TextureTarget(width,height,depth,Minecraft.ON_OSX);
        else if(t.width!=width||t.height!=height)t.resize(width,height,Minecraft.ON_OSX);
        return t;
    }

    static void draw(GuiGraphics g,int x,int y,int w,int h,int bg,Consumer<PoseStack> model){
        g.flush();
        Minecraft mc=Minecraft.getInstance();
        double scale=mc.getWindow().getGuiScale();
        int width=(int)Math.round(w*scale),height=(int)Math.round(h*scale);
        // Stay within a fixed GPU budget, including very large GUI scales.
        int limit=Math.min(4096,RenderSystem.maxSupportedTextureSize());
        int factor=4;
        while(factor>1&&(width*factor>limit||height*factor>limit||
                (long)width*height*factor*factor>4200000))factor/=2;
        samples=factor*factor;
        if(factor==1||GL30.glIsEnabled(GL30.GL_SCISSOR_TEST)){
            samples=1;
            PoseStack p=g.pose();p.pushPose();p.translate(x+w*.5,y+h*.5,100);
            try{model.accept(p);g.flush();}finally{p.popPose();}
            return;
        }
        var projection=new Matrix4f(RenderSystem.getProjectionMatrix());
        var sorting=RenderSystem.getVertexSorting();
        int tex=RenderSystem.getShaderTexture(0);
        TextureTarget output;
        try{
            high=target(high,width*factor,height*factor,true);
            if(factor==4)half=target(half,width*2,height*2,false);
            high.setClearColor((bg>>16&255)/255f,(bg>>8&255)/255f,(bg&255)/255f,1);
            high.clear(Minecraft.ON_OSX);
            high.bindWrite(true);
            RenderSystem.setProjectionMatrix(new Matrix4f(projection).m00(2f/w).m11(-2f/h)
                .m30(-1).m31(1),VertexSorting.ORTHOGRAPHIC_Z);
            PoseStack pose=new PoseStack();
            pose.translate(w*.5,h*.5,500);
            model.accept(pose);
            g.bufferSource().endBatch();
            output=high;
            // A single linear lookup only sees four texels. Halve twice
            // so every one of the sixteen samples contributes to a pixel.
            if(factor==4){
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,high.frameBufferId);
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,half.frameBufferId);
                GL30.glBlitFramebuffer(0,0,high.width,high.height,0,0,half.width,half.height,
                    GL30.GL_COLOR_BUFFER_BIT,GL30.GL_LINEAR);
                output=half;
            }
            output.setFilterMode(GL30.GL_LINEAR);
        }finally{
            RenderSystem.setProjectionMatrix(projection,sorting);
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.enableDepthTest();
        }
        try{
            RenderSystem.setShaderTexture(0,output.getColorTextureId());
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            Matrix4f m=g.pose().last().pose();
            var buf=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
            buf.addVertex(m,x,y,1).setUv(0,1);
            buf.addVertex(m,x,y+h,1).setUv(0,0);
            buf.addVertex(m,x+w,y+h,1).setUv(1,0);
            buf.addVertex(m,x+w,y,1).setUv(1,1);
            BufferUploader.drawWithShader(buf.buildOrThrow());
            frames++;
        }finally{RenderSystem.setShaderTexture(0,tex);}
    }
}
