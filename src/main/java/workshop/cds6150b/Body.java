package workshop.cds6150b;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.tick.*;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import static workshop.cds6150b.Lathe.*;

@EventBusSubscriber(modid=ID)
final class Body {
    static final String KEY="cds6150b.body";
    static final int NORMAL=0, LOST=1, METAL=2;
    static final ResourceKey<DamageType> ACCIDENT=ResourceKey.create(Registries.DAMAGE_TYPE,ResourceLocation.fromNamespaceAndPath(ID,"accident"));
    static CompoundTag data(Player p){
        CompoundTag tag=p.getPersistentData();
        if(!tag.contains(KEY))tag.put(KEY,new CompoundTag());
        return tag.getCompound(KEY);
    }
    static int state(Player p){return data(p).getInt("arm");}
    static ListTag list(CompoundTag tag,String name){
        if(!tag.contains(name))tag.put(name,new ListTag());
        return tag.getList(name,Tag.TAG_COMPOUND);
    }
    static ListTag stuck(Player p){return list(data(p),"stuck");}
    record State(int id,CompoundTag state) implements CustomPacketPayload {
        static final Type<State> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(ID,"body"));
        static final StreamCodec<RegistryFriendlyByteBuf,State> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,State::id,ByteBufCodecs.COMPOUND_TAG,State::state,State::new);
        public Type<State> type(){return TYPE;}
    }
    record Pull(boolean held) implements CustomPacketPayload {
        static final Type<Pull> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(ID,"pull"));
        static final StreamCodec<RegistryFriendlyByteBuf,Pull> CODEC=StreamCodec.composite(ByteBufCodecs.BOOL,Pull::held,Pull::new);
        public Type<Pull> type(){return TYPE;}
    }
    static void register(RegisterPayloadHandlersEvent e){
        e.registrar("7").playToClient(State.TYPE,State.CODEC,(msg,ctx)->{
            if(ctx.player().level().getEntity(msg.id()) instanceof Player target){
                target.getPersistentData().put(KEY,msg.state());
                if(state(target)==LOST)target.setMainArm(HumanoidArm.LEFT);
            }
        }).playToServer(Pull.TYPE,Pull.CODEC,(msg,ctx)->{
            if(ctx.player() instanceof ServerPlayer p)hold(p,msg.held());
        });
    }
    static void hold(ServerPlayer p,boolean held){
        var tag=p.getPersistentData();
        if(!held){tag.remove("cds.pull");return;}
        if(!tag.contains("cds.pull")&&canPull(p))tag.putLong("cds.pull",p.level().getGameTime());
    }
    static boolean canPull(Player p){
        return p.isAlive()&&!p.isSpectator()&&p.isShiftKeyDown()&&p.getMainHandItem().isEmpty()
            &&!stuck(p).isEmpty()&&p.pick(p.blockInteractionRange(),1,false).getType()==HitResult.Type.MISS;
    }
    static State packet(Player p){
        CompoundTag d=data(p).copy();d.remove("return");
        return new State(p.getId(),d);
    }
    static void sync(ServerPlayer p){PacketDistributor.sendToPlayersTrackingEntityAndSelf(p,packet(p));}
    @SubscribeEvent static void track(PlayerEvent.StartTracking e){
        if(e.getEntity() instanceof ServerPlayer s&&e.getTarget() instanceof Player p)PacketDistributor.sendToPlayer(s,packet(p));
    }
    @SubscribeEvent static void login(PlayerEvent.PlayerLoggedInEvent e){
        if(e.getEntity() instanceof ServerPlayer p){p.getPersistentData().remove("cds.pull");sync(p);}
    }
    @SubscribeEvent static void respawn(PlayerEvent.PlayerRespawnEvent e){if(e.getEntity() instanceof ServerPlayer p)sync(p);}
    @SubscribeEvent static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p)sync(p);}
    static void damage(ServerPlayer p,float fraction){
        if(p.isCreative()||p.isSpectator()||!p.isAlive())return;
        var source=new DamageSource(p.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ACCIDENT));
        p.hurt(source,p.getMaxHealth()*fraction);
    }
    static void tell(Player p,String msg){p.displayClientMessage(Component.literal(msg),true);}
    static ItemStack original(Player p){
        ItemStack arm=new ItemStack(Parts.ARM.get());
        CompoundTag tag=new CompoundTag();tag.putUUID("owner",p.getUUID());
        tag.putInt("serial",data(p).getInt("serial"));
        arm.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));return arm;
    }
    static void lose(ServerPlayer p){
        int before=state(p);
        if(before==LOST||!p.isAlive()||p.isSpectator())return;
        var d=data(p);d.putBoolean("left",p.getMainArm()==HumanoidArm.LEFT);
        d.putInt("arm",LOST);d.putInt("serial",d.getInt("serial")+1);
        p.setMainArm(HumanoidArm.LEFT);p.stopUsingItem();
        ItemStack arm=before==METAL?new ItemStack(Parts.BROKEN.get()):original(p);
        Vec3 pos=p.position().add(0,1.18,0);
        ItemEntity drop=new ItemEntity(p.level(),pos.x,pos.y,pos.z,arm);
        drop.setDeltaMovement(p.getLookAngle().scale(-.22).add(.12,.38,0));drop.setDefaultPickUpDelay();
        p.level().addFreshEntity(drop);sync(p);
        if(before==NORMAL)damage(p,.5f);
        tell(p,before==METAL?"机械臂损坏 · 铁锭维修":"右臂脱落 · 捡起后潜行右键装回");
    }
    static boolean fitting(ItemStack stack){return stack.is(Parts.ARM.get())||stack.is(Parts.METAL.get())||stack.is(Parts.BROKEN.get());}
    static void fit(ServerPlayer p,ItemStack stack){
        if(state(p)!=LOST||!p.isShiftKeyDown()||!fitting(stack))return;
        if(stack.is(Parts.BROKEN.get())){tell(p,"请用铁锭修复机械臂");return;}
        boolean metal=stack.is(Parts.METAL.get());
        if(!metal){
            var t=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            if(!t.hasUUID("owner")||!p.getUUID().equals(t.getUUID("owner"))||t.getInt("serial")!=data(p).getInt("serial")){
                tell(p,"右臂不匹配");return;
            }
        }
        data(p).putInt("arm",metal?METAL:NORMAL);stack.shrink(1);
        p.setMainArm(data(p).getBoolean("left")?HumanoidArm.LEFT:HumanoidArm.RIGHT);sync(p);
        tell(p,metal?"机械臂已安装":"右臂已装回");
    }
    @SubscribeEvent static void interact(PlayerInteractEvent.RightClickItem e){
        if(blocked(e)){e.setCanceled(true);return;}
        if(e.getEntity().isShiftKeyDown()&&fitting(e.getItemStack())){
            if(e.getEntity() instanceof ServerPlayer p)fit(p,e.getItemStack());
            e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
    static boolean blocked(PlayerInteractEvent e){return e.getHand()==InteractionHand.OFF_HAND&&state(e.getEntity())==LOST;}
    @SubscribeEvent static void useBlock(PlayerInteractEvent.RightClickBlock e){if(blocked(e))e.setCanceled(true);}
    @SubscribeEvent static void useEntity(PlayerInteractEvent.EntityInteract e){if(blocked(e))e.setCanceled(true);}
    @SubscribeEvent static void useSpecific(PlayerInteractEvent.EntityInteractSpecific e){if(blocked(e))e.setCanceled(true);}
    static void attach(ServerPlayer p,ItemStack item){
        if(stuck(p).size()>=16){p.drop(item,false);damage(p,.25f);return;}
        CompoundTag entry=new CompoundTag();
        entry.put("item",item.save(p.registryAccess()));entry.putInt("spot",p.getRandom().nextInt(12));
        stuck(p).add(entry);sync(p);damage(p,.25f);
        tell(p,"异物附着 · 对空潜行长按右键拔出（损失 25%）");
    }
    static void extract(ServerPlayer p){
        if(stuck(p).isEmpty())return;
        CompoundTag entry=(CompoundTag)stuck(p).remove(0);
        p.getInventory().placeItemBackInInventory(ItemStack.parseOptional(p.registryAccess(),entry.getCompound("item")));
        sync(p);damage(p,.25f);
    }
    @SubscribeEvent static void tick(PlayerTickEvent.Post e){
        var player=e.getEntity();
        if(state(player)==LOST&&player.getMainArm()!=HumanoidArm.LEFT)player.setMainArm(HumanoidArm.LEFT);
        if(!(player instanceof ServerPlayer p)||!p.isAlive())return;
        var t=p.getPersistentData();
        if(t.contains("cds.pull")){
            long ticks=p.level().getGameTime()-t.getLong("cds.pull");
            if(!canPull(p)||ticks<0)t.remove("cds.pull");
            else if(ticks>=40){t.remove("cds.pull");extract(p);}
            else if(ticks%4==0)tell(p,"拔出 "+ticks*5/2+"% · 损失 25% · 松开取消");
        }
        if(p.tickCount%20==0){
            var queue=list(data(p),"return");
            while(!queue.isEmpty()&&p.getInventory().getFreeSlot()>=0){
                ItemStack item=ItemStack.parseOptional(p.registryAccess(),(CompoundTag)queue.remove(0));
                if(!p.getInventory().add(item)&&!item.isEmpty()){queue.add(item.save(p.registryAccess()));break;}
            }
        }
    }
    static void death(ServerPlayer p,boolean keep){
        CompoundTag d=data(p);
        ListTag queue=list(d,"return");
        if(state(p)==METAL)queue.add(new ItemStack(Parts.METAL.get()).save(p.registryAccess()));
        for(Tag entry:stuck(p))queue.add(((CompoundTag)entry).getCompound("item").copy());
        d.remove("stuck");
        if(!keep){
            for(Tag stack:queue)p.drop(ItemStack.parseOptional(p.registryAccess(),(CompoundTag)stack),true);
            queue.clear();
        }
        d.putInt("arm",keep?NORMAL:state(p)==NORMAL?NORMAL:LOST);
        if(keep)d.putInt("serial",d.getInt("serial")+1);
    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    static void died(LivingDeathEvent e){
        if(e.getEntity() instanceof ServerPlayer p)death(p,p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY));
    }
    @SubscribeEvent static void clone(PlayerEvent.Clone e){
        e.getEntity().getPersistentData().put(KEY,data(e.getOriginal()).copy());
    }
}
