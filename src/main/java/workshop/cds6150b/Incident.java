package workshop.cds6150b;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import static workshop.cds6150b.Lathe.*;

@EventBusSubscriber(modid=ID)
final class Incident {
    static final String FLIGHT="cds6150b.flight";
    static Vec3 axis(Motor m){
        Direction d=m.getBlockState().getValue(FACE);
        return new Vec3(d.getStepZ(),0,-d.getStepX());
    }
    static Vec3 front(Motor m){return Vec3.atLowerCornerOf(m.getBlockState().getValue(FACE).getNormal());}
    static Vec3 origin(Motor m){
        return m.getBlockPos().getBottomCenter().add(axis(m).scale(-.21*SCALE))
            .add(front(m).scale(.045*SCALE)).add(0,1.131*SCALE,0);
    }
    static boolean aimed(Motor m,Player p){
        var hit=(BlockHitResult)p.pick(p.blockInteractionRange(),1,false);
        if(hit.getType()!=HitResult.Type.BLOCK)return false;
        BlockPos pos=hit.getBlockPos();
        var block=p.level().getBlockState(pos);
        return block.getBlock() instanceof Section&&offset(pos,block.getValue(FACE),block.getValue(PART),-1).equals(m.getBlockPos());
    }
    static double ray(Motor m,Player p){return ray(m,p.getEyePosition(),p.getLookAngle());}
    // Intersect axial slices, including the open bore. A miss must not select the workpiece.
    static double ray(Motor m,Vec3 eye,Vec3 look){
        Cut s=m.sim;
        Vec3 v=eye.subtract(origin(m)),axis=axis(m),front=front(m);
        double x=v.dot(axis),z=v.dot(front),dx=look.dot(axis),dz=look.dot(front);
        double a=dz*dz+look.y*look.y,b=z*dz+v.y*look.y,c=z*z+v.y*v.y;
        double best=Double.POSITIVE_INFINITY;
        for(int i=0;i<s.out.length;i++){
            double mid=i*.000125*SCALE,lo=Math.max(0,mid-.0000625*SCALE),hi=Math.min(s.length()*.001*SCALE,mid+.0000625*SCALE);
            double t=0,end=Math.min(best,7);
            if(Math.abs(dx)<1e-8){if(x<lo||x>hi)continue;}
            else {double u=(lo-x)/dx,w=(hi-x)/dx;t=Math.max(t,Math.min(u,w));end=Math.min(end,Math.max(u,w));}
            if(t>end)continue;
            double r=s.out[i]*1e-6*SCALE,h=s.in[i]*1e-6*SCALE;
            if(a<1e-12){if(c<=r*r&&c>=h*h)best=t;continue;}
            double disc=b*b-a*(c-r*r);
            if(disc<0)continue;
            t=Math.max(t,(-b-Math.sqrt(disc))/a);end=Math.min(end,(-b+Math.sqrt(disc))/a);
            if((a*t+2*b)*t+c<h*h)t=(-b+Math.sqrt(Math.max(0,b*b-a*(c-h*h))))/a;
            if(t<=end)best=t;
        }
        return best;
    }
    static boolean touches(Motor m,AABB body){
        Vec3 off=body.getCenter().subtract(origin(m));
        double x=off.dot(axis(m)),z=off.dot(front(m)),w=body.getXsize()/2;
        double dist=Math.hypot(Math.max(0,Math.abs(z)-w),Math.max(0,Math.abs(off.y)-body.getYsize()/2));
        int lo=Math.max(0,(int)Math.floor((x-w)*8000/SCALE)),hi=Math.min(m.sim.out.length-1,(int)Math.ceil((x+w)*8000/SCALE));
        for(int i=lo;i<=hi;i++)if(dist<=m.sim.out[i]*1e-6*SCALE)return true;
        return false;
    }
    static void contact(Motor m){
        for(Player p:m.getLevel().getEntitiesOfClass(Player.class,new AABB(m.getBlockPos()).inflate(1.4)))
            if(p instanceof ServerPlayer sp&&touches(m,p.getBoundingBox())){
                long last=p.getPersistentData().getLong("cds.contact");
                long now=m.getLevel().getGameTime();
                p.getPersistentData().putLong("cds.contact",now);
                if(last!=now-1&&last!=now)Body.lose(sp);
            }
    }
    static void eject(Motor m){
        Cut s=m.sim;
        s.crash=false;
        Vec3 pos=origin(m).add(axis(m).scale(s.length()*.00075));
        s.changed=true;
        ItemStack part=m.output(s);
        s.solid=null;s.out=s.in=s.thread=new int[0];
        ServerLevel l=(ServerLevel)m.getLevel();
        for(int i=0;i<2;i++){
            ItemEntity entity=new ItemEntity(l,pos.x,pos.y,pos.z,i==0?part:new ItemStack(Parts.tool(s.missing)));
            var random=l.random;
            entity.setDeltaMovement(front(m).scale(.48+random.nextDouble()*.38).add(axis(m).scale(random.nextGaussian()*.27))
                .add(0,random.nextDouble()*.28-.07,0));
            entity.getPersistentData().putInt(FLIGHT,14);
            entity.setPickUpDelay(16);l.addFreshEntity(entity);
        }
        l.sendParticles(ParticleTypes.CRIT,pos.x,pos.y,pos.z,45,.12,.09,.09,.23);
        m.sound(SoundEvents.ANVIL_LAND,1.4f);
    }
    @SubscribeEvent static void fly(EntityTickEvent.Post e){
        if(!(e.getEntity() instanceof ItemEntity item)||item.level().isClientSide||!item.isAlive())return;
        var data=item.getPersistentData();
        int life=data.getInt(FLIGHT);
        if(life<=0)return;
        Vec3 from=new Vec3(item.xo,item.yo,item.zo),to=item.position();
        travel(item,from,to);
    }
    static void travel(ItemEntity item,Vec3 from,Vec3 to){
        var data=item.getPersistentData();
        int life=data.getInt(FLIGHT);
        if(life<=0||!item.isAlive())return;
        ServerPlayer target=null;
        double nearest=Double.MAX_VALUE;
        Vec3 stop=null;
        if(data.getBoolean("BD16")){
            var wall=item.level().clip(new net.minecraft.world.level.ClipContext(from,to,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,item));
            if(wall.getType()==HitResult.Type.BLOCK&&(stop==null||from.distanceToSqr(wall.getLocation())<from.distanceToSqr(stop)))stop=wall.getLocation();
            if(stop!=null)nearest=from.distanceToSqr(stop);
        }
        for(ServerPlayer p:item.level().getEntitiesOfClass(ServerPlayer.class,new AABB(from,to).inflate(.2))){
            if(!p.isAlive()||p.isSpectator())continue;
            AABB hit=p.getBoundingBox().inflate(.08);
            Vec3 at=hit.contains(from)?from:hit.clip(from,to).orElse(null);
            if(at!=null&&from.distanceToSqr(at)<nearest){target=p;nearest=from.distanceToSqr(at);}
        }
        if(target!=null){
            data.remove(FLIGHT);
            if(data.getBoolean("Scrap")){
                item.setDeltaMovement(Vec3.ZERO);Body.damage(target,.25f);return;
            }
            ItemStack stack=item.getItem().copy();item.discard();Body.attach(target,stack);
        }else if(stop!=null){
            data.remove(FLIGHT);item.setPos(stop);item.setDeltaMovement(Vec3.ZERO);
        }else if(life<=1||item.onGround()||item.horizontalCollision)data.remove(FLIGHT);
        else data.putInt(FLIGHT,life-1);
    }
    static void warning(Motor m){
        ServerLevel l=(ServerLevel)m.getLevel();
        Cut s=m.sim;
        long t=l.getGameTime();
        Vec3 at=origin(m).add(axis(m).scale((s.drill?s.length():s.tip())*.001*SCALE));
        if(t%9==0)m.sound(SoundEvents.GRINDSTONE_USE,1.25f+(float)s.heat*.006f);
        if(t%3==0&&s.heat>18)l.sendParticles(ParticleTypes.SMOKE,at.x,at.y,at.z,2,.02,.02,.02,.03);
        if(t%2==0&&s.heat>40)l.sendParticles(ParticleTypes.ELECTRIC_SPARK,at.x,at.y,at.z,4,.04,.02,.04,.1);
    }
}
