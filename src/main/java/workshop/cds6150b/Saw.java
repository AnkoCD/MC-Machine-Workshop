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
import static workshop.cds6150b.SawCut.Key.*;

final class Saw {
    static final IntegerProperty CELL=IntegerProperty.create("cell",0,44);
    static final DeferredBlock<Base> BASE=BLOCKS.register("bandsaw",Base::new);
    static final DeferredBlock<Cell> SHELL=BLOCKS.register("bandsaw_cell",Cell::new);
    static final DeferredItem<BlockItem> ITEM=ITEMS.registerSimpleBlockItem(BASE);
    static final DeferredItem<Item> BAND=Parts.item("saw_band");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Drive>> TYPE=TYPES.register("bandsaw",()->BlockEntityType.Builder.of(Drive::new,BASE.get()).build(null));
    static void init(IEventBus bus){bus.addListener(Saw::register);}
    static final double U=.004, K=1.35, TABLE=285;
    static final int COUNT=45;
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
    static class Cell extends Block {
        Cell(){
            super(Properties.of().strength(2.5f,6).sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.BLOCK));
            registerDefaultState(defaultBlockState().setValue(FACE,Direction.SOUTH).setValue(CELL,0));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACE,CELL);}
        @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.INVISIBLE;}
        @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){
            int n=cell(s.getValue(CELL));
            if(n%15/5==1)return n<15?Shapes.block():n<30?box(0,0,0,16,3,16):Shapes.empty();
            if(n<15&&n%15/5==0&&Math.abs(n%5-2)==1)return Shapes.block();
            return Shapes.empty();
        }
        @Override public ItemStack getCloneItemStack(LevelReader l,BlockPos pos,BlockState s){return ITEM.get().getDefaultInstance();}
        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player user,InteractionHand hand,BlockHitResult hit){
            if(stack.isEmpty())return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if(Body.fitting(stack)&&user.isShiftKeyDown()){
                if(user instanceof ServerPlayer sp)Body.fit(sp,stack);
            }else if(stack.is(Items.IRON_INGOT)||stack.is(Items.IRON_BLOCK)||stack.is(Mill.PART.get())||stack.is(SHAFT.get())||stack.is(BAND.get())){
                var drive=find(l,p);if(!l.isClientSide&&drive!=null){
                    // The unload button never doubles as an inlet. A second
                    // click after delivery may already hold the returned item.
                    if(!stack.is(BAND.get())&&drive.s.stock==null&&
                            SawRig.pick(drive,user.getEyePosition(),user.getLookAngle(),user.blockInteractionRange())==UNLOAD){
                        Body.tell(user,"已卸料 · 瞄准床身右键装料");
                        return ItemInteractionResult.CONSUME;
                    }
                    boolean vacant=drive.s.stock==null;
                    drive.load(user,stack);
                    // Creative restores the count of the old stack after useItemOn. Move a
                    // custom billet into the saw by replacing the slot, even in creative.
                    if(vacant&&drive.s.stock!=null&&user.getAbilities().instabuild
                            &&(stack.is(Mill.PART.get())||stack.is(SHAFT.get())))
                        user.setItemInHand(hand,stack.copyWithCount(stack.getCount()-1));
                }
            }else return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player user,BlockHitResult hit){
            if(!user.getMainHandItem().isEmpty())return InteractionResult.PASS;
            var drive=find(l,p);
            if(l.isClientSide&&drive!=null)SawPanel.use(drive,user.isShiftKeyDown());
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moved){
            if(!s.is(next.getBlock())&&!l.isClientSide){
                Direction f=s.getValue(FACE);int id=s.getValue(CELL);
                if(id==0){
                    if(l.getBlockEntity(p) instanceof Drive d)d.release(null);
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
        final SawCut s=new SawCut();int commands;long last=-1;double rotation;
        Drive(BlockPos p,BlockState b){super(TYPE.get(),p,b);}
        Direction face(){return getBlockState().getValue(FACE);}
        Vec3 forward(){return Vec3.atLowerCornerOf(face().getNormal());}
        Vec3 axis(){return Vec3.atLowerCornerOf(face().getCounterClockWise().getNormal());}
        Vec3 world(double x,double h,double y){return worldPosition.getBottomCenter().add(axis().scale(x*U)).add(0,h*U,0).add(forward().scale(y*U));}
        ItemStack original=ItemStack.EMPTY;
        // A second packet from the same displayed inventory must not take the next piece.
        int revision;
        int ticket(){return ~revision;}
        void transferred(){revision=revision+1 & Integer.MAX_VALUE;}
        Vec3 local(Vec3 v){return new Vec3(v.dot(axis()),v.y,v.dot(forward())).scale(1/U);}
        Vec3 tooth(double x){return world(x,TABLE+s.height*K,0);}
        void sync(){
            setChanged();level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
        }
        // Each saw owns a single swept envelope. No chunk loads or global saved links.
        private static final java.util.Set<Drive> activeDrives=
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
        @Override public void onLoad(){
            super.onLoad();
            if(level!=null&&!level.isClientSide)activeDrives.add(this);
        }
        @Override public void setRemoved(){
            if(level!=null&&!level.isClientSide)activeDrives.remove(this);
            super.setRemoved();
        }
        AABB envelope(){
            double a=s.front()+s.kerf()*.5,b=a-s.span();
            Vec3 along=forward().scale(Math.cos(s.radians())).subtract(axis().scale(Math.sin(s.radians())));
            Vec3 origin=world(0,TABLE,0);
            var box=new AABB(origin.add(along.scale(a*K*U)),origin.add(along.scale(b*K*U)));
            double rad=.5*s.stock.width*K*U;
            return box.inflate(rad*Math.abs(along.z),.001,rad*Math.abs(along.x));
        }
        String obstruction(boolean support){
            String problem=Roller.check(this,s,support);
            if(problem!=null||s.stock==null)return problem;
            var volume=envelope();
            for(Drive d:activeDrives)if(d!=this&&d.level==level&&!d.isRemoved()&&d.s.stock!=null&&d.envelope().intersects(volume))
                return "送料路径与相邻锯床工件相交";
            return null;
        }
        void load(Player p,ItemStack stack){
            if(stack.is(BAND.get())){
                if(!s.broken){Body.tell(p,"锯带完好");return;}
                stack.consume(1,p);s.broken=false;s.heat=0;s.note="新锯带已安装 · 按急停复位";sync();Body.tell(p,s.note);return;
            }
            if(s.stock!=null||s.emergency||!s.parked()){Body.tell(p,"先卸料、抬锯并复位");return;}
            Billet b;
            if(stack.is(Items.IRON_INGOT)){
                var c=new Cut();c.blank();b=Billet.from(c);
            }else if(stack.is(Items.IRON_BLOCK))b=new Billet();
            else if(stack.is(SHAFT.get())){
                var c=Parts.profile(stack);b=c==null?null:Billet.from(c);
            }else b=Mill.part(stack);
            if(b==null||b.length<19){Body.tell(p,"需要至少 19 mm 的轴或板料");return;}
            s.mount(b);
            String obstacle=obstruction(false);
            if(obstacle!=null){s.mount(null);Body.tell(p,obstacle);return;}
            s.resetBatch();s.batchCut=s.automatic=false;
            original=stack.copyWithCount(1);stack.consume(1,p);transferred();
            String support=Roller.check(this,s,true);
            if(support!=null)s.note=support;
            sync();Body.tell(p,s.note);
        }
        static ItemStack product(Billet b){
            var stack=Mill.product(b);
            stack.set(DataComponents.CUSTOM_NAME,Component.literal((b.round?"锯切圆料  ":"锯切板料  ")+b.size()+" mm"));
            return stack;
        }
        void give(Player p,ItemStack item){
            if(p==null)Block.popResource(level,worldPosition.above(),item);
            else p.getInventory().placeItemBackInInventory(item);
        }
        void release(Player p){
            var items=new java.util.ArrayList<ItemStack>();
            for(var b:s.output)items.add(product(b));
            int queued=items.size();
            if(s.stock!=null){
                if(s.done&&s.parts().size()>1){
                    for(var part:s.parts())items.add(product(part.billet()));
                }else items.add(!s.cut&&!original.isEmpty()?original:product(s.stock));
            }
            // Detach all ownership before inventory callbacks, world drops or a second click.
            s.output.clear();s.automatic=s.batchCut=false;
            s.mount(null);original=ItemStack.EMPTY;lastSolid=null;
            if(items.isEmpty()){s.note="已是空机";return;}
            transferred();
            s.note="已清台 · 机上 "+(items.size()-queued)+" 件 · 缓存 "+queued+" 件";
            for(var item:items)give(p,item);
        }
        int slots(){return Math.min(8,Math.max(1,Roller.available(this,true)*4));}
        String support(){
            if(s.output.size()>=slots()&&s.automatic)return "出料已满或支架移除";
            return obstruction(true);
        }
        void movement(SawCut.Key key,int v){
            // Invertible moves can be rolled back without re-encoding the solid.
            int len=s.length,a=s.angle,datum=s.datum,roll=s.roll;
            double front=s.front(),travel=s.travel,opening=s.opening;
            boolean free=s.free,rear=s.keepRear,cut=s.cut;
            var b=s.stock;
            boolean movable=b!=null&&s.parked()&&!s.emergency&&!s.broken&&!s.clamped&&!s.done;
            s.command(key,v);
            if(!movable)return;
            String blocked=obstruction(false);
            if(blocked!=null){
                if(key==FLIP)b.flip();
                if(key==REVERSE)b.endForEnd();
                s.stock=b;s.roll=roll;s.length=len;s.angle=a;s.datum=datum;s.keepRear=rear;s.free=free;
                s.move(front);s.opening=opening;s.travel=travel;s.cut=cut;s.note=blocked;
            }else{
                s.batchCut=false;
                if(s.cut)original=ItemStack.EMPTY;
                if(key==STOP||key==ANGLE||key==KEEP||key==DEPTH)s.resetBatch();
            }
        }
        void command(ServerPlayer p,SawCut.Key key,int v){
            if(key==TOUCH){
                if(s.run&&!p.isShiftKeyDown()&&p.getMainHandItem().isEmpty()&&
                        SawRig.pick(this,p.getEyePosition(),p.getLookAngle(),p.blockInteractionRange())==TOUCH)Body.lose(p);
                return;
            }
            if(key==TAKE&&!s.output.isEmpty()){
                var item=product(s.output.remove());transferred();
                s.note="已取 1 件 · 缓存剩 "+s.output.size()+" 件"+(s.stock==null?"":" · 机上仍有料");
                give(p,item);
            }else if(key==UNLOAD||key==TAKE){
                if(!s.parked()||s.emergency||s.clamped)s.note="先停车、复位、抬锯并松夹";
                else if(key==UNLOAD)release(p);
                else if(s.stock==null||!s.done||s.parts().size()<2)s.note="尚未锯断";
                else if(s.parts().size()>10)s.note="分段过多 · 请全卸";
                else{
                    var parts=s.parts();
                    int keep=s.keepRear?0:parts.size()-1;
                    var item=product(parts.get(s.keepRear?parts.size()-1:0).billet());
                    for(int i=1;i<parts.size()-1;i++)s.output.add(parts.get(i).billet());
                    var rest=parts.get(keep);
                    if(s.batchCut){s.completed++;s.batchCuts++;}
                    s.automatic=s.batchCut=false;
                    original=ItemStack.EMPTY;
                    double pos=s.front()-rest.start();
                    s.next(rest.billet(),rest.start());
                    if(obstruction(false)!=null){s.move(pos);s.note="路径受阻 · 原位保留";}
                    s.note="已取 1 件 · 留余料"+(s.output.isEmpty()?"":" · 缓存 "+s.output.size()+" 件")+" · "+s.note;
                    transferred();give(p,item);
                }
            }else if(key==CYCLE){
                Batch.start(s,slots(),this::support);transferred();
                if(s.stock==null)original=ItemStack.EMPTY;
            }else if((key==START||(key==VISE||key==JAW&&v>0)&&!s.clamped)&&support()!=null)s.note=support();
            else if(switch(key){
                case STOP,ANGLE,REVERSE,FLIP,QUARTER,ROLL,PUSH,ALIGN,KEEP,DATUM,MODE,DEPTH->true;
                default->false;
            })movement(key,v);
            else s.command(key,v);
            level.playSound(null,worldPosition,SoundEvents.LEVER_CLICK,SoundSource.BLOCKS,.5f,key==START?.75f:1.1f);
            sync();Body.tell(p,s.note);
        }
        void step(){
            if(level.isClientSide){if(s.run)rotation+=(s.speed+1)*.16;return;}
            if(!s.run&&!s.raising)return;
            if(s.run&&s.automatic&&s.stock==null){Batch.stop(s,"原料缺失");sync();return;}
            var l=(ServerLevel)level;long now=l.getGameTime();boolean was=s.run;
            if(s.run||s.automatic){
                String error=support();
                if(error!=null){Batch.stop(s,error);sync();return;}
            }
            boolean chips=s.tick();
            if(s.broken||!s.run&&!s.raising&&!s.parked())s.automatic=false;
            if(s.automatic&&s.parked()){
                Batch.advance(s,slots(),this::support);transferred();
                original=ItemStack.EMPTY;sync();return;
            }
            if(s.cut)original=ItemStack.EMPTY;
            if(was){
                Vec3 a=tooth(-133),b=tooth(133);
                for(var player:l.getEntitiesOfClass(ServerPlayer.class,new AABB(a,b).inflate(.04))){
                    var box=player.getBoundingBox().inflate(.016);
                    if(box.contains(a)||box.clip(a,b).isPresent())Body.lose(player);
                }
                Vec3 pt=tooth(0);
                if(chips&&now%2==0){
                    l.sendParticles(ParticleTypes.CRIT,pt.x,pt.y+.015,pt.z+.095,3,.105,.02,.07,.045);
                    if(s.water)l.sendParticles(ParticleTypes.SPLASH,pt.x,pt.y+.02,pt.z,4,.125,.03,.06,.02);
                }
                if(now%12==0)l.playSound(null,worldPosition,SoundEvents.GRINDSTONE_USE,SoundSource.BLOCKS,chips?.52f:.2f,.65f+s.speed*.26f);
                if(s.broken)l.playSound(null,worldPosition,SoundEvents.ITEM_BREAK,SoundSource.BLOCKS,1,.8f);
                if(s.done)l.playSound(null,worldPosition,SoundEvents.ANVIL_LAND,SoundSource.BLOCKS,.38f,1.45f);
            }
            if(now%3==0||s.run!=was||!s.run&&!s.raising)sync();else setChanged();
        }
        @Override protected void saveAdditional(CompoundTag n,HolderLookup.Provider r){
            super.saveAdditional(n,r);s.save(n);n.putInt("SawRevision",revision);
            if(!original.isEmpty())n.put("Input",original.save(r));
        }
        @Override protected void loadAdditional(CompoundTag n,HolderLookup.Provider r){
            super.loadAdditional(n,r);s.read(n);revision=n.getInt("SawRevision");
            if(!n.getBoolean("Live9"))lastSolid=null;
            if(n.getBoolean("Auto9")){
                if(n.getBoolean("Live9"))s.automatic=true;
                else{s.run=s.automatic=false;s.note="批量已暂停 · 确认后继续";}
            }
            original=ItemStack.parseOptional(r,n.getCompound("Input"));
        }
        // Chunk snapshots always include the solid. On a reliable ordered connection the
        // client only needs the deepest blade position between full snapshots.
        private Billet lastSolid;
        private int lastVersion;
        private double lastHeight;
        CompoundTag frame(boolean incremental){
            var n=new CompoundTag();
            boolean same=incremental&&s.stock!=null&&s.stock==lastSolid;
            boolean changed=same&&s.stock.version!=lastVersion;
            boolean descending=changed&&s.run&&s.height<lastHeight;
            s.save(n,true,same&&(!changed||descending));n.putInt("SawRevision",revision);
            if(descending)n.putBoolean("Sweep9",true);
            if(incremental){
                lastSolid=s.stock;lastVersion=s.stock==null?0:s.stock.version;lastHeight=s.height;
            }
            return n;
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider r){return frame(false);}
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){
            return ClientboundBlockEntityDataPacket.create(this,(be,r)->frame(true));
        }
    }
    record Move(BlockPos pos,int key,int value) implements CustomPacketPayload {
        static final Type<Move> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(ID,"bandsaw_move"));
        static final StreamCodec<RegistryFriendlyByteBuf,Move> CODEC=StreamCodec.composite(BlockPos.STREAM_CODEC,Move::pos,ByteBufCodecs.VAR_INT,Move::key,ByteBufCodecs.VAR_INT,Move::value,Move::new);
        public Type<Move> type(){return TYPE;}
    }
    static void register(RegisterPayloadHandlersEvent event){
        event.registrar("9").playToServer(Move.TYPE,Move.CODEC,(msg,ctx)->{
            if(!(ctx.player() instanceof ServerPlayer p)||!p.isAlive()||p.isSpectator()||!p.mayBuild()||msg.key<0||msg.key>=SawCut.Key.values().length)return;
            var l=p.level();BlockPos pos=msg.pos;
            if(!pos.closerToCenterThan(p.position(),7)||!l.hasChunkAt(pos)||!l.mayInteract(p,pos)||!(l.getBlockEntity(pos) instanceof Drive d))return;
            if(l.getGameTime()!=d.last){d.last=l.getGameTime();d.commands=0;}
            var k=SawCut.Key.values()[msg.key];
            if((k==TAKE||k==UNLOAD)&&msg.value<0&&msg.value!=d.ticket())return;
            if(++d.commands<=12||k==ESTOP)d.command(p,k,Math.clamp(msg.value,-1000000,1000000));
        });
    }
}
