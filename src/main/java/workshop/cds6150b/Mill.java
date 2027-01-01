package workshop.cds6150b;

import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.*;
import static workshop.cds6150b.Lathe.*;
import static workshop.cds6150b.Milling.Key.*;

final class Mill {
    static final IntegerProperty CELL=IntegerProperty.create("cell",0,59);
    static final DeferredBlock<Base> BASE=BLOCKS.register("mill",Base::new);
    static final DeferredBlock<Cell> SHELL=BLOCKS.register("mill_cell",Cell::new);
    static final DeferredItem<BlockItem> ITEM=ITEMS.registerSimpleBlockItem(BASE);
    static final DeferredItem<Item> PART=Parts.item("milled");
    static final java.util.List<DeferredItem<Item>> BITS=java.util.List.of(Parts.item("endmill"),Parts.item("slotmill"),Parts.item("facemill"),Parts.DRILL,Parts.item("ballmill"));
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Drive>> TYPE=TYPES.register("mill",()->BlockEntityType.Builder.of(Drive::new,BASE.get()).build(null));
    static void init(IEventBus bus){bus.addListener(Mill::register);}
    static final double U=.00168;
    static final int COUNT=60;
    static int cell(int i){return i==0?7:i==7?0:i;}
    static BlockPos at(BlockPos p,Direction f,int i,int sign){
        int n=cell(i);
        return p.relative(f.getCounterClockWise(),sign*(n%5-2)).relative(f,sign*(n%15/5-1)).above(n/15*sign);
    }
    static Drive find(Level level,BlockPos pos){
        var s=level.getBlockState(pos);
        if(!(s.getBlock() instanceof Cell))return null;
        return level.getBlockEntity(at(pos,s.getValue(FACE),s.getValue(CELL),-1)) instanceof Drive d?d:null;
    }
    static Billet part(ItemStack item){
        if(!item.is(PART.get()))return null;
        return Billet.load(item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag());
    }
    static ItemStack unload(Billet b){
        return product(b);
    }
    static ItemStack product(Billet b){
        if(!b.changed)return new ItemStack(Items.IRON_INGOT);
        var stack=new ItemStack(PART.get());var tag=new CompoundTag();b.save(tag);
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        stack.set(DataComponents.CUSTOM_NAME,Component.literal((b.round?"铣削轴  ":"铣削件  ")+b.size()+" mm"));
        return stack;
    }
    static class Cell extends Block {
        Cell(){
            super(Properties.of().strength(2.5f,6).sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.BLOCK));
            registerDefaultState(defaultBlockState().setValue(FACE,Direction.SOUTH).setValue(CELL,0));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACE,CELL);}
        @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.INVISIBLE;}
        @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){
            int n=cell(s.getValue(CELL));
            if(n%5==2&&n%15/5==0&&n<45)return Shapes.block();
            if(n%15==7&&n<30)return n<15?Shapes.block():box(0,0,0,16,6,16);
            return Shapes.empty();
        }
        @Override public ItemStack getCloneItemStack(LevelReader l,BlockPos pos,BlockState s){return ITEM.get().getDefaultInstance();}
        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player user,InteractionHand hand,BlockHitResult hit){
            if(stack.isEmpty())return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if(Body.fitting(stack)&&user.isShiftKeyDown()){
                if(user instanceof ServerPlayer sp)Body.fit(sp,stack);
            }else if(stack.is(Items.IRON_INGOT)||stack.is(PART.get())||stack.is(SHAFT.get())||BITS.stream().anyMatch(t->stack.is(t.get()))){
                var drive=find(l,p);if(!l.isClientSide&&drive!=null)drive.load(user,stack);
            }else return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player user,BlockHitResult hit){
            if(!user.getMainHandItem().isEmpty())return InteractionResult.PASS;
            var drive=find(l,p);
            if(l.isClientSide&&drive!=null)MillPanel.use(drive,user.isShiftKeyDown());
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moved){
            if(!s.is(next.getBlock())&&!l.isClientSide){
                Direction f=s.getValue(FACE);int id=s.getValue(CELL);
                if(id==0){
                    if(l.getBlockEntity(p) instanceof Drive d&&d.s.stock!=null)popResource(l,p,unload(d.s.stock));
                    for(int i=1;i<COUNT;i++){
                        BlockPos q=at(p,f,i,1);var b=l.getBlockState(q);
                        if(b.is(SHELL.get())&&b.getValue(FACE)==f&&b.getValue(CELL)==i)l.removeBlock(q,false);
                    }
                }else{
                    var q=at(p,f,id,-1);var b=l.getBlockState(q);
                    if(b.is(BASE.get())&&b.getValue(FACE)==f)l.removeBlock(q,false);
                }
            }
            super.onRemove(s,l,p,next,moved);
        }
    }
    static final class Base extends Cell implements EntityBlock {
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
            Direction f=ctx.getHorizontalDirection().getOpposite();Level l=ctx.getLevel();
            for(int i=1;i<COUNT;i++){
                var q=at(ctx.getClickedPos(),f,i,1);
                if(!l.isInWorldBounds(q)||!l.getWorldBorder().isWithinBounds(q)||!l.isEmptyBlock(q)
                    ||ctx.getPlayer()!=null&&!l.mayInteract(ctx.getPlayer(),q)
                    ||!l.isUnobstructed(SHELL.get().defaultBlockState().setValue(CELL,i),q,CollisionContext.empty()))return null;
            }
            return defaultBlockState().setValue(FACE,f);
        }
        @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity user,ItemStack stack){
            Direction f=s.getValue(FACE);
            for(int i=1;i<COUNT;i++)l.setBlockAndUpdate(at(p,f,i,1),SHELL.get().defaultBlockState().setValue(FACE,f).setValue(CELL,i));
        }
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Drive(p,s);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type){
            return (world,pos,state,be)->{if(be instanceof Drive d)d.step();};
        }
    }
    static final class Drive extends BlockEntity {
        final Milling s=new Milling();int commands;long last=-1;double rotation;
        Drive(BlockPos p,BlockState b){super(TYPE.get(),p,b);}
        Direction face(){return getBlockState().getValue(FACE);}
        Vec3 forward(){return Vec3.atLowerCornerOf(face().getNormal());}
        Vec3 axis(){return Vec3.atLowerCornerOf(face().getCounterClockWise().getNormal());}
        Vec3 world(double x,double h,double y){return worldPosition.getBottomCenter().add(axis().scale(x*U)).add(0,h*U,0).add(forward().scale(y*U));}
        Vec3 tip(){return world(s.cx()-s.p[0],s.table()+48+s.thickness()-s.depth(),0);}
        Vec3 local(Vec3 v){return new Vec3(v.dot(axis()),v.y,v.dot(forward())).scale(1/U);}
        void sync(){
            setChanged();level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
        void load(Player p,ItemStack stack){
            if(s.run||s.feed!=0)Body.tell(p,"请先停车");
            else if(s.missing>=0){
                if(!stack.is(BITS.get(s.missing).get())){Body.tell(p,"请补装 "+Milling.TOOLS[s.missing]);return;}
                stack.consume(1,p);s.missing=-1;s.park();s.note="刀具已装好 · 重新装夹";sync();Body.tell(p,s.note);
            }else if(s.stock!=null||!s.clear()||s.estop&&!s.repair)Body.tell(p,"请先退刀、解除急停并取件");
            else{
                Cut shaft=Parts.profile(stack);
                Billet b=shaft!=null?Billet.from(shaft):stack.is(Items.IRON_INGOT)?new Billet():part(stack);
                if(b!=null&&b.length>260){Body.tell(p,"请先锯短至 260 mm 内");return;}
                if(b==null){Body.tell(p,"需要铁锭、车削件或铣削件");return;}
                if(b.round){
                    s.park();s.p[2]=-30;s.tilt=0;s.fixture=3;if(!s.repair)s.tool=1;s.rate=9;
                }else if(s.fixture>=3)s.fixture=0;
                s.stock=b;s.head.reset();stack.consume(1,p);s.note=(b.round?"V 形支承 · 轴向 X  ":"装夹 ")+b.size()+" mm";Body.tell(p,s.note);sync();
            }
        }
        void command(ServerPlayer player,Milling.Key k,int v){
            if(k==TOUCH){
                var hit=player.pick(player.blockInteractionRange(),1,false);
                if(s.run&&!player.isShiftKeyDown()&&player.getMainHandItem().isEmpty()&&hit instanceof BlockHitResult bh&&find(level,bh.getBlockPos())==this
                    &&Rig.pick(this,player.getEyePosition(),player.getLookAngle(),player.blockInteractionRange())==TOUCH)Body.lose(player);
                return;
            }
            if(k==UNLOAD){
                if(s.run||s.feed!=0||!s.clear()||s.estop)s.note="先停车、退刀并解除急停";
                else if(s.stock!=null){player.getInventory().placeItemBackInInventory(unload(s.stock));s.stock=null;s.head.reset();if(s.fixture>=3)s.fixture=0;s.note="已取件";}
                else s.note="空夹具";
            }else s.control(k,v);
            if(k.ordinal()>=4)level.playSound(null,worldPosition,SoundEvents.LEVER_CLICK,SoundSource.BLOCKS,.45f,1);
            if(!s.note.isEmpty())Body.tell(player,s.note);
            deliver();sync();
        }
        void deliver(){
            if(!(level instanceof ServerLevel l))return;
            for(Billet b:s.loose){
                var v=world(-s.p[0],s.table()+120,235-s.p[1]);
                var e=new ItemEntity(l,v.x,v.y,v.z,product(b));e.setDefaultPickUpDelay();l.addFreshEntity(e);
            }
            s.loose.clear();
            if(!s.crash)return;
            s.crash=false;
            var pos=tip().add(forward().scale(.11));
            s.stock.changed=true;
            for(var item:new ItemStack[]{product(s.stock),new ItemStack(BITS.get(s.missing).get())}){
                var drop=new ItemEntity(l,pos.x,pos.y,pos.z,item);
                drop.setDeltaMovement(forward().scale(.46+l.random.nextDouble()*.35).add(axis().scale(l.random.nextGaussian()*.2)).add(0,l.random.nextDouble()*.22-.14,0));
                drop.getPersistentData().putInt(Incident.FLIGHT,14);drop.setPickUpDelay(16);l.addFreshEntity(drop);
            }
            s.stock=null;s.head.reset();if(s.fixture>=3)s.fixture=0;l.sendParticles(ParticleTypes.CRIT,pos.x,pos.y,pos.z,45,.11,.08,.1,.2);
            l.playSound(null,worldPosition,SoundEvents.ANVIL_LAND,SoundSource.BLOCKS,1,1.25f);
        }
        void step(){
            if(level.isClientSide){if(s.run)rotation+=spin();return;}
            if(!s.run&&s.feed==0)return;
            var l=(ServerLevel)level;
            boolean moving=s.feed!=0||s.demo!=0;double old=s.heat;
            s.tick(l.random.nextDouble());
            var pt=tip();long now=l.getGameTime();
            if(s.run){
                Vec3 top=pt.add(axis().scale(-s.sin()*.18)).add(0,s.cos()*.18,0);
                for(var player:l.getEntitiesOfClass(ServerPlayer.class,new AABB(pt,top).inflate(.48))){
                    var box=player.getBoundingBox().inflate(s.rad()*U);
                    if(box.contains(pt)||box.clip(pt,top).isPresent())Body.lose(player);
                }
                if(s.wet&&now%2==0)l.sendParticles(ParticleTypes.SPLASH,pt.x,pt.y+.04,pt.z,3,.02,.03,.02,.02);
                if(s.heat>40&&now%3==0)l.sendParticles(ParticleTypes.CRIT,pt.x,pt.y+.025,pt.z,3,.02,.01,.02,.07);
                if(s.heat>10&&now%3==0){
                    l.sendParticles(ParticleTypes.SMOKE,pt.x,pt.y,pt.z,2,.02,.02,.03,.03);
                    if(now%9==0)l.playSound(null,worldPosition,SoundEvents.GRINDSTONE_USE,SoundSource.BLOCKS,.65f,1.45f);
                }
            }
            if(moving||s.crash||s.heat!=old){
                deliver();setChanged();
                if(now%3==0||!s.run||s.feed==0&&s.demo==0)sync();
            }
        }
        double spin(){return (s.reverse?-1:1)*Math.min(1.35,Milling.RPM[s.rpm]*Math.PI/600);}
        @Override protected void saveAdditional(CompoundTag n,HolderLookup.Provider r){super.saveAdditional(n,r);s.save(n);}
        @Override protected void loadAdditional(CompoundTag n,HolderLookup.Provider r){super.loadAdditional(n,r);s.read(n);}
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider r){return saveWithoutMetadata(r);}
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    }
    record Move(BlockPos pos,int key,int value) implements CustomPacketPayload {
        static final Type<Move> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(ID,"mill_move"));
        static final StreamCodec<RegistryFriendlyByteBuf,Move> CODEC=StreamCodec.composite(BlockPos.STREAM_CODEC,Move::pos,ByteBufCodecs.VAR_INT,Move::key,ByteBufCodecs.VAR_INT,Move::value,Move::new);
        public Type<Move> type(){return TYPE;}
    }
    static void register(RegisterPayloadHandlersEvent event){
        event.registrar("7").playToServer(Move.TYPE,Move.CODEC,(msg,ctx)->{
            if(!(ctx.player() instanceof ServerPlayer p)||!p.isAlive()||p.isSpectator()||!p.mayBuild()||msg.key<0||msg.key>=Milling.Key.values().length)return;
            var l=p.level();BlockPos pos=msg.pos;
            if(!pos.closerToCenterThan(p.position(),7)||!l.hasChunkAt(pos)||!l.mayInteract(p,pos)||!(l.getBlockEntity(pos) instanceof Drive d))return;
            if(l.getGameTime()!=d.last){d.last=l.getGameTime();d.commands=0;}
            var k=Milling.Key.values()[msg.key];
            if(++d.commands<=12||k==ESTOP)d.command(p,k,Math.clamp(msg.value,-1000000,1000000));
        });
    }
}
