package workshop.cds6150b;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import static workshop.cds6150b.Lathe.*;
import static workshop.cds6150b.Cut.Act.*;

@EventBusSubscriber(modid=ID,value=Dist.CLIENT)
public class Wheels {
    static final String[] LABEL={"F/E/D/C 档","高低速 G/J","范围 L/H","螺纹旋向","螺距倍率","螺纹制式","进给 1–5","进给组 A/B","传动 I–VIII",
        "离合器","离合器","挂轮门","电源 QS","冷却泵","自动进给","开合螺母 · Z 进给",null,"套筒锁","尾座底座锁",
        "主轴启动","主轴停车","手动润滑","急停 / 复位","四方刀架","取件盒"};
    static int focus=-1;
    static Motor active;
    static long quiet;
    static int axis(int id){return switch(id){case 3->0;case 5->1;case 7->2;case 11->3;default->-1;};}
    static String label(int id,Cut a){
        if(id==100)return "旋转工件 · 请勿触碰";
        if(axis(id)>=0)return Panel.LABEL[axis(id)]+"  "+String.format(java.util.Locale.ROOT,"%.2f mm",a.axis(axis(id)))+" · 滚轮进给";
        if(id>=36&&id<36+LABEL.length&&LABEL[id-36]!=null)return LABEL[id-36]+(id<=38?" · "+Cut.RPM[a.speed]+" rpm":id==59?" · T"+(a.tool+1):"");
        return switch(id){
            case 1->a.loaded()?"卡盘 · 右键取件":Cut.FIX[a.fixture]+" · 切换夹具";
            case 9->"转位 · "+Cut.TOOL[a.tool];
            case 10->"尾座 · 右键装卸钻头 / 滚轮移动";
            case 12,13,14,15->"钻具 Ø"+Cut.DIA[a.bit]+" · 右键装卸 / 滚轮换径";
            case 8,6->"小拖板角度 "+(int)a.deg+"°";
            default->"瞄准手轮或拨杆操作 · 潜行右键打开面板";
        };
    }
    static int pick(Motor m,Vec3 eye,Vec3 ray){
        if(LatheRenderer.instance==null)return -1;
        int pick=LatheRenderer.instance.pick(m,eye,ray);
        if(m.sim.run&&m.sim.loaded()&&Incident.ray(m,eye,ray)<LatheRenderer.instance.distance())return 100;
        return pick;
    }
    static Motor targeted(){
        var mc=Minecraft.getInstance();
        if(mc.screen!=null||mc.player==null||mc.level==null||mc.player.isSpectator()
            ||!mc.player.getMainHandItem().isEmpty()||!(mc.hitResult instanceof BlockHitResult hit)
            ||hit.getType()!=HitResult.Type.BLOCK)return null;
        var state=mc.level.getBlockState(hit.getBlockPos());
        if(!(state.getBlock() instanceof Section))return null;
        var pos=offset(hit.getBlockPos(),state.getValue(FACE),state.getValue(PART),-1);
        return mc.level.getBlockEntity(pos) instanceof Motor m?m:null;
    }
    @SubscribeEvent public static void hover(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        active=targeted();
        if(active==null){focus=-1;return;}
        var p=mc.player;
        int next=pick(active,p.getEyePosition(),p.getLookAngle());
        if(System.nanoTime()>quiet&&(next!=focus||p.tickCount%10==0)){
            p.displayClientMessage(Component.literal(p.isShiftKeyDown()?"潜行 + 右键 · 操作面板":label(next,active.sim)),true);
        }
        focus=next;
    }
    static void use(Motor m){
        var p=Minecraft.getInstance().player;
        int id=pick(m,p.getEyePosition(),p.getLookAngle());
        if(!act(m,id,1,false))p.displayClientMessage(Component.literal(label(id,m.sim)),true);
    }
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent e){
        var mc=Minecraft.getInstance();var m=targeted();
        if(m==null||e.getScrollDeltaY()==0)return;
        int id=pick(m,mc.player.getEyePosition(),mc.player.getLookAngle());
        if(act(m,id,e.getScrollDeltaY()>0?1:-1,true))e.setCanceled(true);
    }
    static boolean act(Motor m,int id,int d,boolean scroll){
        var s=m.sim;
        Cut.Act a;
        int v=d;
        if(axis(id)>=0){
            a=Cut.Act.values()[axis(id)];
            v=d*(Screen.hasShiftDown()?10:Screen.hasControlDown()?5000:1000);
        }else{
            if(scroll&&(id==55||id==56||id==57||id==58||id==60||id==47||id==48||id==49||id==53||id==54))return false;
            a=switch(id){
                case 100->scroll?null:TOUCH;
                case 1->s.loaded()&&!scroll?UNLOAD:FIXTURE;
                case 6,8->ANGLE;
                case 9,59->TOOL;
                case 10->scroll?TAIL:DRILL;
                case 12,13,14,15->scroll?BIT:DRILL;
                case 36,37,38->GEAR;
                case 39->HAND;
                case 40->RATIO; case 41->SYSTEM;
                case 42->STEP; case 44->TRANSMISSION;
                case 43->GROUP;
                case 45,46->SPINDLE;
                case 47->DOOR;
                case 48->POWER;
                case 49->COOLANT;
                case 50->STICK; case 51->NUT;
                case 53->LOCK;
                case 54->BODY;
                case 55->START;
                case 56->STOP;
                case 57->LUBE;
                case 58->ESTOP;
                case 60->UNLOAD;
                default->null;
            };
            if(a==null)return false;
            if(a==GEAR)v=d*(id-35);
        }
        PacketDistributor.sendToServer(new Control(m.getBlockPos(),a.ordinal(),v));
        quiet=System.nanoTime()+800000000L;
        Minecraft.getInstance().player.displayClientMessage(Component.literal(label(id,s)),true);
        return true;
    }
}
