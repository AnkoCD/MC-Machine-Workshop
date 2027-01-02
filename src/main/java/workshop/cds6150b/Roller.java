package workshop.cds6150b;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.*;
import static workshop.cds6150b.Lathe.*;

// Rails have no inventory. Each cut and every pending pickup lives on the saw.
final class Roller extends Block implements EntityBlock {
    static final DeferredBlock<Roller> BASE=BLOCKS.register("roller",Roller::new);
    static final DeferredItem<BlockItem> ITEM=ITEMS.registerSimpleBlockItem(BASE);
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Stand>> TYPE=TYPES.register("roller",
        ()->BlockEntityType.Builder.of(Stand::new,BASE.get()).build(null));
    static void init(){}
    Roller(){
        super(Properties.of().strength(2,6).sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.BLOCK));
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.SOUTH));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACE);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){return defaultBlockState().setValue(FACE,ctx.getHorizontalDirection().getOpposite());}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.INVISIBLE;}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){
        return s.getValue(FACE).getAxis()==Direction.Axis.Z?box(1,0,0,15,18,16):box(0,0,1,16,18,15);
    }
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState state){return new Stand(p,state);}
    static final class Stand extends BlockEntity {
        Stand(BlockPos p,BlockState s){super(TYPE.get(),p,s);}
        Direction face(){return getBlockState().getValue(FACE);}
        Saw.Drive linked(boolean output){
            Direction dir=output?face().getOpposite():face();
            for(int i=1;i<=11;i++){
                BlockPos q=worldPosition.relative(dir,i);
                if(!level.hasChunkAt(q))return null;
                var state=level.getBlockState(q);
                if(!state.is(BASE.get())){
                    var d=Saw.find(level,q);
                    return d!=null&&d.face()==face()&&q.equals(d.getBlockPos().relative(dir.getOpposite()))?d:null;
                }
                if(state.getValue(FACE)!=face())return null;
            }
            return null;
        }
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level l,BlockPos pos,Player p,BlockHitResult hit){
        if(l.isClientSide)SawPanel.pickupPressed();
        if(p instanceof ServerPlayer sp&&sp.isAlive()&&!p.isSpectator()&&p.mayBuild()&&l.mayInteract(p,pos)&&l.getBlockEntity(pos) instanceof Stand r){
            var d=r.linked(true);
            if(d!=null&&l.mayInteract(p,d.getBlockPos()))d.command(sp,SawCut.Key.TAKE,1);
            else Body.tell(p,"请在出料侧连续铺设与锯床同向的滚筒架");
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    static int need(double mm){return Math.max(0,(int)Math.ceil(mm*Saw.K*Saw.U-1.5-1e-7));}
    static int available(Saw.Drive d,boolean front){
        var l=d.getLevel();var dir=front?d.face():d.face().getOpposite();
        for(int i=2;i<=12;i++){
            var q=d.getBlockPos().relative(dir,i);
            if(!l.hasChunkAt(q)||!l.isEmptyBlock(q.above()))return i-2;
            var state=l.getBlockState(q);
            if(!state.is(BASE.get())||state.getValue(FACE)!=d.face())return i-2;
        }
        return 11;
    }
    static String check(Saw.Drive d,SawCut s,boolean requireSupport){
        if(s.stock==null)return null;
        double tip=s.front()+s.kerf()*.5;
        double far=s.span()-tip;
        if(s.angle!=0&&Math.max(tip,far)+s.stock.width*.5*Math.abs(Math.sin(s.radians()))>277.77)
            return "斜切超出转台，请先直切缩短";
        for(boolean out:new boolean[]{true,false}){
            var dir=out?d.face():d.face().getOpposite();
            int n=need(out?tip:far),missing=0;
            String side=out?"出料":"进料";
            for(int i=2;i<=n+1;i++){
                var q=d.getBlockPos().relative(dir,i);var l=d.getLevel();
                if(!l.hasChunkAt(q)||!l.getWorldBorder().isWithinBounds(q))return side+"侧区块未加载或超界";
                if(!l.isEmptyBlock(q.above()))return side+"侧第 "+(i-1)+" 节上方被挡";
                var block=l.getBlockState(q);
                if(!block.is(BASE.get())||block.getValue(FACE)!=d.face())missing++;
            }
            if(missing>0&&requireSupport)return side+"侧缺 "+missing+" 节同向滚筒架";
        }
        return null;
    }
}
