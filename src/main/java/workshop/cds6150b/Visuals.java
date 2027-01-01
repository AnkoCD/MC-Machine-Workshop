package workshop.cds6150b;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.extensions.common.*;
import net.neoforged.neoforge.network.PacketDistributor;
import static workshop.cds6150b.Lathe.*;

@EventBusSubscriber(modid=ID,value=Dist.CLIENT)
public final class Visuals {
    @SubscribeEvent public static void extensions(RegisterClientExtensionsEvent e){
        e.registerItem(new IClientItemExtensions(){
            private BlockEntityWithoutLevelRenderer renderer;
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer(){
                var mc=Minecraft.getInstance();
                if(renderer==null)renderer=new BlockEntityWithoutLevelRenderer(mc.getBlockEntityRenderDispatcher(),mc.getEntityModels()){
                    @Override public void renderByItem(ItemStack stack,ItemDisplayContext ctx,PoseStack ps,MultiBufferSource buffers,int light,int overlay){
                        Billet billet=MillView.preview(stack);
                        if(billet!=null){
                            ps.pushPose();ps.translate(.5,.5,.5);
                            ps.mulPose(Axis.XP.rotation(.54f));ps.mulPose(Axis.YP.rotation(-.48f));
                            MillView.centered(billet,ps,buffers,light,overlay,ctx==ItemDisplayContext.GUI?.82f:ctx==ItemDisplayContext.GROUND?.46f:.64f);
                            ps.popPose();return;
                        }
                        Cut s=Parts.profile(stack);
                        if(s==null||LatheRenderer.instance==null)return;
                        ps.pushPose();
                        ps.translate(.5,.5,.5);
                        boolean gui=ctx==ItemDisplayContext.GUI;
                        if(gui)ps.mulPose(Axis.ZP.rotation(.55f));
                        float k=gui?(float)(.95/Math.max(.11,s.length()*.001)):ctx==ItemDisplayContext.GROUND?1.5f:2.3f;
                        LatheRenderer.instance.part(s,ps,buffers,light,overlay,k,gui?-.48f:-.25f);
                        ps.popPose();
                    }
                };
                return renderer;
            }
        },java.util.stream.Stream.of(SHAFT.get(),Mill.PART.get()).toArray(Item[]::new));
    }
    @SubscribeEvent public static void stockTip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent e){
        var stack=e.getItemStack();
        var data=stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if(data!=null&&(stack.is(Mill.PART.get())||stack.is(SHAFT.get())||ShopParts.blade(stack)>=0)){
            var detail=ShopParts.detail(data.copyTag().getCompound("Craft12"));
            if(!detail.isBlank())e.getToolTip().add(net.minecraft.network.chat.Component.literal(detail));
        }
    }
    @SubscribeEvent public static void preview(RenderTooltipEvent.Pre event){
        if(!Screen.hasShiftDown()||LatheRenderer.instance==null)return;
        Billet billet=MillView.preview(event.getItemStack());
        if(billet!=null){
            event.setCanceled(true);MillView.card(event.getGraphics(),billet,event.getX(),event.getY());return;
        }
        Cut s=Parts.profile(event.getItemStack());
        if(s==null)return;
        event.setCanceled(true);
        card(event.getGraphics(),s,event.getX(),event.getY());
    }
    static void card(GuiGraphics g,Cut s,int mx,int my){
        int w=206,h=128;
        int x=Math.max(1,mx+16+w<g.guiWidth()?mx+14:mx-w-9);
        int y=Math.max(1,Math.min(g.guiHeight()-h-1,my-h/2));
        var font=Minecraft.getInstance().font;
        g.flush();
        PoseStack p=g.pose();p.pushPose();p.translate(x,y,405);
        g.fill(0,0,w,h,0xff10242f);g.fill(0,0,w,2,Panel.ACC);g.fill(6,22,w-6,94,0xff09171e);
        g.drawString(font,"CDS6150B   /   车削件",9,8,Panel.ACC,false);
        g.drawString(font,"L "+s.length()+" mm",126,8,Panel.FG,false);

        String label=(Parts.sleeve(s)?"通孔轴套  ":s.depth()>0?"盲孔  ":"实心  ")+(Parts.stepped(s)?"台阶轴  ":"")+
            (java.util.Arrays.stream(s.thread).anyMatch(v->v!=0)?"螺纹":"");
        g.drawString(font,label,9,100,Panel.GOLD,false);
        g.drawString(font,"端径 Ø"+s.out[s.out.length-1]*.002+"   孔 Ø"+s.in[s.in.length-1]*.002+"   mm",9,114,Panel.FG,false);
        PartPreview.draw(g,6,22,w-12,72,0xff09171e,pose->{
            pose.scale(1,-1,1);
            pose.mulPose(Axis.XP.rotation(.23f));
            float spin=(float)Math.sin(net.minecraft.Util.getMillis()*.00086);
            double diameter=java.util.Arrays.stream(s.out).max().orElse(0)*.002;
            double maxHeight=diameter+Math.sin(.23)*Math.sin(.95)*s.length();
            double fit=Math.min(68000/maxHeight,188000/Math.hypot(s.length(),diameter));
            LatheRenderer.instance.part(s,pose,g.bufferSource(),0xf000f0,OverlayTexture.NO_OVERLAY,
                (float)Math.min(fit,Math.min(780,171/(s.length()*.001+.025))),-.55f+.4f*spin);
        });
        p.popPose();
    }
    static boolean held,latch;
    @SubscribeEvent public static void input(ClientTickEvent.Post e){
        Minecraft mc=Minecraft.getInstance();
        if(mc.player==null){held=latch=false;return;}
        boolean down=mc.options.keyUse.isDown()&&mc.screen==null;
        if(!down)latch=false;
        if(down&&!latch){
            latch=true;
            if(mc.hitResult!=null&&mc.hitResult.getType()==HitResult.Type.MISS&&Body.canPull(mc.player)){
                PacketDistributor.sendToServer(new Body.Pull(true));held=true;
            }
        }
        if(held&&(!down||!Body.canPull(mc.player))){
            PacketDistributor.sendToServer(new Body.Pull(false));held=false;
        }
    }
    @SubscribeEvent public static void offhand(RenderHandEvent e){
        var p=Minecraft.getInstance().player;
        if(p!=null&&Body.state(p)==Body.LOST&&e.getHand()==InteractionHand.OFF_HAND)e.setCanceled(true);
    }
    @SubscribeEvent public static void arm(RenderArmEvent e){
        if(e.getArm()!=HumanoidArm.RIGHT)return;
        int mode=Body.state(e.getPlayer());
        if(mode==Body.NORMAL)return;
        e.setCanceled(true);
        if(mode==Body.METAL){
            var ps=e.getPoseStack();ps.pushPose();
            ps.translate(-.31,.38,0);
            draw(new ItemStack(Parts.METAL.get()),ps,e.getMultiBufferSource(),e.getPackedLight());
            ps.popPose();
        }
    }
    static void draw(ItemStack stack,PoseStack ps,MultiBufferSource out,int light){
        var mc=Minecraft.getInstance();
        mc.getItemRenderer().renderStatic(stack,ItemDisplayContext.NONE,light,OverlayTexture.NO_OVERLAY,ps,out,mc.level,0);
    }
    @SubscribeEvent public static void before(RenderLivingEvent.Pre<?,?> e){
        if(e.getEntity() instanceof AbstractClientPlayer p&&e.getRenderer().getModel() instanceof PlayerModel<?> model){
            if(Body.state(p)!=Body.NORMAL){model.rightArm.visible=false;model.rightSleeve.visible=false;}
        }
    }
    @SubscribeEvent public static void layers(EntityRenderersEvent.AddLayers e){
        for(var skin:e.getSkins()){
            PlayerRenderer renderer=e.getSkin(skin);
            if(renderer!=null)renderer.addLayer(new GearLayer(renderer));
        }
    }
    static class GearLayer extends RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>>{
        GearLayer(PlayerRenderer r){super(r);}
        @Override public void render(PoseStack p,MultiBufferSource out,int light,AbstractClientPlayer player,float a,float b,float partial,float d,float f,float g){
            if(player.isInvisible())return;
            var model=getParentModel();
            if(Body.state(player)==Body.METAL){
                p.pushPose();model.rightArm.translateAndRotate(p);p.translate(-.063,.25,0);p.mulPose(Axis.ZP.rotationDegrees(180));
                draw(new ItemStack(Parts.METAL.get()),p,out,light);p.popPose();
            }
            var items=Body.stuck(player);
            for(int i=0;i<items.size();i++){
                CompoundTag tag=items.getCompound(i);
                ItemStack item=ItemStack.parseOptional(player.registryAccess(),tag.getCompound("item"));
                int spot=tag.getInt("spot");
                p.pushPose();
                var part=switch(spot%6){
                    case 0->model.head;case 1->model.leftArm;case 2->model.leftLeg;case 3->model.rightLeg;
                    default->model.body;
                };
                part.translateAndRotate(p);
                p.translate((spot%2==0?-.055:.055),spot%6==0?-.21:.17+(spot%3)*.15,spot<6?-.18:.18);
                p.mulPose(Axis.YP.rotation(1.18f));p.mulPose(Axis.ZP.rotation(.33f*i));
                if(!item.is(SHAFT.get())&&!item.is(Mill.PART.get())){p.mulPose(Axis.ZP.rotation(1.57f));p.scale(.56f,.56f,.56f);}
                draw(item,p,out,light);p.popPose();
            }
        }
    }
}
