package workshop.cds6150b;

import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.*;

@Mod(Lathe.ID)
public class Lathe {
    public static final String ID = "cds6150b";
    static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    static final DeferredBlock<Machine> MACHINE = BLOCKS.register("lathe", Machine::new);
    static final DeferredBlock<Section> SECTION = BLOCKS.register("section", Section::new);
    static final DeferredItem<BlockItem> ITEM = ITEMS.registerSimpleBlockItem(MACHINE);
    static final DeferredItem<Item> SHAFT = ITEMS.registerSimpleItem("shaft");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Motor>> MOTOR =
        TYPES.register("motor", () -> BlockEntityType.Builder.of(Motor::new,MACHINE.get()).build(null));

    public Lathe(IEventBus bus) {
        Mill.init(bus);
        Saw.init(bus);
        Roller.init();
        Parts.RECIPES.register(bus);bus.addListener(Body::register);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TYPES.register(bus);
        bus.addListener(Lathe::creative);bus.addListener(Control::register);
    }
    static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ITEM.get());
            event.accept(Mill.ITEM.get());
            event.accept(Saw.ITEM.get());
            event.accept(Roller.ITEM.get());
            event.accept(Saw.BAND.get());
            for(var bit:Mill.BITS)if(bit!=Parts.DRILL)event.accept(bit.get());event.accept(Parts.METAL.get());for(var tool:Parts.TOOLS)event.accept(tool.get());

        }
    }

    static final float SCALE=1.5f;
    static final DirectionProperty FACE = BlockStateProperties.HORIZONTAL_FACING;
    static final IntegerProperty PART = IntegerProperty.create("part",0,14);
    // 0 is the lower middle. 1,2 are the ends and 3..5 are the upper cells.
    static BlockPos offset(BlockPos pos,Direction face,int i,int sign) {
        int x=i<6?new int[]{0,-1,1}[i%3]:i<10?(i%2==0?-2:2):i-12;
        int y=i<6?i/3:i<10?(i-6)/2:2;
        return pos.relative(face.getCounterClockWise(),sign*x).above(sign*y);
    }
    static class Section extends Block {
        Section() {
            super(Properties.of().strength(2.5f,6).sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.BLOCK));
            registerDefaultState(defaultBlockState().setValue(FACE,Direction.SOUTH).setValue(PART,0));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACE,PART);}
        @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.INVISIBLE;}
        @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){
            int i=s.getValue(PART);
            return box(0,0,0,16,i>=10?7:16,16);
        }
        @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){
            // Keep the selection box for controls, open the working space over the ways.
            int i=s.getValue(PART);
            if(i==3)return box(0,0,0,16,5.5,16);
            if(i==12)return Shapes.empty();
            return getShape(s,l,p,c);
        }
        @Override public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state){
            return ITEM.get().getDefaultInstance();
        }
        private Motor motor(Level l,BlockPos p,BlockState s){
            return l.getBlockEntity(offset(p,s.getValue(FACE),s.getValue(PART),-1)) instanceof Motor m ? m:null;
        }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos pos,
                  Player player,InteractionHand hand,BlockHitResult hit){
            if(Body.fitting(stack)&&player.isShiftKeyDown()){
                if(player instanceof net.minecraft.server.level.ServerPlayer sp)Body.fit(sp,stack);
                return ItemInteractionResult.sidedSuccess(l.isClientSide);
            }
            Motor target=motor(l,pos,s);
            if(target!=null&&ShopParts.blade(stack)>=0){
                if(!l.isClientSide)target.refit(player,stack);
                return ItemInteractionResult.sidedSuccess(l.isClientSide);
            }
            if(!stack.is(Items.IRON_INGOT)&&!stack.is(SHAFT.get())&&!stack.is(Mill.PART.get()))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            Motor m=motor(l,pos,s);
            if(!l.isClientSide && m!=null)m.loadStock(player,stack);
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos pos,Player player,BlockHitResult hit){
            Motor m=motor(l,pos,s);
            if(!player.getMainHandItem().isEmpty())return InteractionResult.PASS;
            if(m!=null&&l.isClientSide){
                if(player.isShiftKeyDown())Panel.open(m);
                else Wheels.use(m);
            }
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moved){
            if(!s.is(next.getBlock())&&!l.isClientSide){
                Direction d=s.getValue(FACE);
                int part=s.getValue(PART);
                if(part==0){
                    if(l.getBlockEntity(p) instanceof Motor m && m.sim.loaded())popResource(l,p,m.output(m.sim));
                    for(int i=1;i<15;i++){
                        BlockPos q=offset(p,d,i,1);
                        BlockState a=l.getBlockState(q);
                        if(a.is(SECTION.get())&&a.getValue(PART)==i&&a.getValue(FACE)==d)l.removeBlock(q,false);
                    }
                }else{
                    BlockPos q=offset(p,d,part,-1);
                    BlockState a=l.getBlockState(q);
                    if(a.is(MACHINE.get())&&a.getValue(FACE)==d)l.removeBlock(q,false);
                }
            }
            super.onRemove(s,l,p,next,moved);
        }
    }
    static class Machine extends Section implements EntityBlock {
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
            Direction d=ctx.getHorizontalDirection().getOpposite();
            Level l=ctx.getLevel();
            for(int i=1;i<15;i++){
                BlockPos q=offset(ctx.getClickedPos(),d,i,1);
                if(!l.isInWorldBounds(q)||!l.getWorldBorder().isWithinBounds(q)||!l.isEmptyBlock(q)
                    ||(ctx.getPlayer()!=null&&!l.mayInteract(ctx.getPlayer(),q)))return null;
                if(!l.isUnobstructed(SECTION.get().defaultBlockState().setValue(PART,i),q,CollisionContext.empty()))return null;
            }
            return defaultBlockState().setValue(FACE,d);
        }
        @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity who,ItemStack stack){
            Direction d=s.getValue(FACE);
            for(int i=1;i<15;i++)l.setBlockAndUpdate(offset(p,d,i,1),SECTION.get().defaultBlockState().setValue(PART,i).setValue(FACE,d));
        }
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Motor(p,s);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){
            return (world,pos,state,be)->{if(be instanceof Motor m)m.step();};
        }
    }


    static class Motor extends BlockEntity {
        final Cut sim=new Cut();
        float angle,previous,lead,prevLead,rod,prevRod;
        void drive(){
            previous=angle;prevLead=lead;prevRod=rod;
            if(!sim.run)return;
            double raw=Cut.RPM[sim.speed]*Math.PI/30;
            double delta=(sim.reverse?-1:1)*(raw<=28?raw:28+Math.log1p((raw-28)*.25)*9.5)/20;
            angle+=delta;
            if(sim.left)delta=-delta;
            if(sim.screw())lead+=delta*sim.lead()/12;
            else rod+=delta*.35;
        }
        long last=-1;
        int count;
        Motor(BlockPos p,BlockState s){super(MOTOR.get(),p,s);}
        void sync(){
            setChanged();
            BlockState s=getBlockState();
            level.sendBlockUpdated(worldPosition,s,s,Block.UPDATE_CLIENTS);
        }
        void sound(SoundEvent event,float pitch){
            level.playSound(null,worldPosition,event,SoundSource.BLOCKS,.55f,pitch);
        }
        void refit(Player p,ItemStack stack){
            int i=ShopParts.blade(stack),edge=ShopParts.edge(stack);
            if(i<0)return;
            if(sim.missing>=0&&i!=sim.missing){Body.tell(p,"请先补装损坏的刀具");return;}
            if(sim.run||sim.loaded()){Body.tell(p,"请先停机卸料");return;}
            if(sim.missing<0&&edge<=sim.edges[i]){Body.tell(p,"原刀具完好 · 可装入锋利度更高的刀具");return;}
            sim.edges[i]=edge;
            stack.consume(1,p);sim.missing=-1;sim.home();
            sim.note=(i==4?"钻头":Cut.TOOL[i])+"已装好"+(edge>0?" · 锋利度 "+edge:"")+" · 请装夹工件";
            Body.tell(p,sim.note);sync();
        }
        void loadStock(Player p,ItemStack stack){
            if(sim.loaded()||sim.run||sim.missing>=0||sim.emergency&&!sim.repair){
                p.displayClientMessage(Component.literal(sim.missing>=0?"需要先补装 "+(sim.missing==4?"钻头":Cut.TOOL[sim.missing]):"请先解除急停、停机并卸下工件"),true);return;
            }
            if(stack.is(Mill.PART.get())){
                var b=Mill.part(stack);
                if(b==null||!b.toLathe(sim)){Body.tell(p,"请先锯短至 260 mm 内，四爪对角线须 ≤112 mm");return;}
                sim.home();sim.note="已恢复铣削件 · 保留槽孔";
            }else if(stack.is(SHAFT.get())){
                var tag=stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY);
                if(!sim.readPart(tag.copyTag())){
                    p.displayClientMessage(Component.literal("此物品没有加工轮廓，请用铁锭装夹"),true);return;
                }
                sim.home();sim.note="已恢复工件内外轮廓";
            }else if(stack.is(Items.IRON_INGOT))sim.blank();else return;
            if(sim.solid!=null&&!sim.solid.round){
                sim.fixture=2;sim.speed=Math.min(sim.speed,11);sim.home();
                sim.note="四爪装夹 · 工件长轴对准 Z";
            }
            stack.consume(1,p);
            sound(SoundEvents.IRON_TRAPDOOR_CLOSE,1.3f);
            p.displayClientMessage(Component.literal(sim.note+" · 潜行空手右键打开面板"),true);
            sync();
        }
        ItemStack output(Cut part){
            if(!part.changed)return new ItemStack(Items.IRON_INGOT);
            var item=new ItemStack(SHAFT.get());
            item.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE,1);
            var tag=new CompoundTag();part.writePart(tag);
            item.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag));
            item.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal(
                String.format(java.util.Locale.ROOT,"车削件  L%.2f  端径 Ø%.2f  孔 Ø%.2f",part.length(),part.out[part.out.length-1]*.002,part.in[part.in.length-1]*.002)));
            if(part.solid!=null)item.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal(
                (part.solid.round?"复合轴  ":"复合件  ")+part.solid.size()+" mm"));
            return item;
        }
        void command(Player p,Cut.Act action,int v){
            if(action==Cut.Act.TOUCH){
                if(sim.run&&sim.loaded()&&p instanceof net.minecraft.server.level.ServerPlayer sp&&p.getMainHandItem().isEmpty()&&!p.isShiftKeyDown()&&Incident.ray(this,p)<p.blockInteractionRange()&&Incident.aimed(this,p))Body.lose(sp);
                return;
            }
            if(action==Cut.Act.UNLOAD){
                if(sim.run||sim.q!=0||sim.emergency)sim.note="请解除急停、停机并退回套筒";
                else if(!sim.loaded())sim.note="卡盘为空 · 手持铁锭右键装夹";
                else {
                    p.getInventory().placeItemBackInInventory(output(sim));
                    sim.solid=null;sim.out=sim.in=sim.thread=new int[0];sim.home();sim.note="工件已放入背包";
                    sound(SoundEvents.IRON_TRAPDOOR_OPEN,1.3f);
                }
                p.displayClientMessage(Component.literal(sim.note),true);
            }else{
                sim.control(action,v);
                if(action.ordinal()>=4)sound(SoundEvents.LEVER_CLICK,sim.run?1.2f:.85f);
            }
            if(!sim.note.isEmpty())p.displayClientMessage(Component.literal(sim.note),true);
            deliver();sync();
        }
        void deliver(){
            if(sim.crash)Incident.eject(this);
            if(sim.parted!=null){
                Block.popResource(level,worldPosition.above(3),output(sim.parted));sim.parted=null;
            }
        }
        void step(){
            drive();
            if(!sim.run)return;
            if(level.isClientSide){
                if(sim.coolant&&sim.loaded()&&level.getGameTime()%2==0){
                    var d=getBlockState().getValue(FACE);
                    double a=SCALE*(.14-.35+(sim.drill?sim.length():sim.tip())*.001),b=SCALE*(.045+(sim.drill?0:sim.radius()*.001));
                    level.addParticle(net.minecraft.core.particles.ParticleTypes.SPLASH,
                        worldPosition.getX()+.5+a*d.getStepZ()+b*d.getStepX(),worldPosition.getY()+SCALE*1.16,
                        worldPosition.getZ()+.5-a*d.getStepX()+b*d.getStepZ(),0,-.02,0);
                }
            }else {
                if(sim.loaded())Incident.contact(this);
                boolean active=sim.feed!=0||sim.demo!=0;
                double old=sim.heat;
                if(active)sim.tick();
                sim.overload(level.random.nextDouble());
                if(sim.heat>0)Incident.warning(this);
                if(active||sim.crash||old!=sim.heat){
                    deliver();setChanged();
                    if(level.getGameTime()%2==0||!sim.run||!active||sim.feed==0&&sim.demo==0)sync();
                }
            }
        }
        @Override protected void saveAdditional(CompoundTag n,HolderLookup.Provider r){super.saveAdditional(n,r);sim.write(n);}
        @Override protected void loadAdditional(CompoundTag n,HolderLookup.Provider r){super.loadAdditional(n,r);sim.read(n);}
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider r){return saveWithoutMetadata(r);}
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    }
}
