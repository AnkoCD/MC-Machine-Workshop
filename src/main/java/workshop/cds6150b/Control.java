package workshop.cds6150b;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

record Control(BlockPos pos,int action,int value) implements CustomPacketPayload {
    static final Type<Control> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(Lathe.ID,"control"));
    static final StreamCodec<RegistryFriendlyByteBuf,Control> CODEC=StreamCodec.composite(
        BlockPos.STREAM_CODEC,Control::pos,ByteBufCodecs.VAR_INT,Control::action,ByteBufCodecs.VAR_INT,Control::value,Control::new);
    @Override public Type<Control> type(){return TYPE;}
    static void register(RegisterPayloadHandlersEvent e){
        e.registrar("7").playToServer(TYPE,CODEC,(packet,ctx)->{
            var p=ctx.player();var level=p.level();var pos=packet.pos;
            if(packet.action<0||packet.action>=Cut.Act.values().length||!p.isAlive()||p.isSpectator()
                ||!p.mayBuild()||!pos.closerToCenterThan(p.position(),7)||!level.hasChunkAt(pos)
                ||!level.mayInteract(p,pos)||!(level.getBlockEntity(pos) instanceof Lathe.Motor m))return;
            if(m.last!=level.getGameTime()){m.last=level.getGameTime();m.count=0;}
            var act=Cut.Act.values()[packet.action];
            if(++m.count<=12||act==Cut.Act.ESTOP)m.command(p,act,Math.clamp(packet.value,-1000000,1000000));
        });
    }
}
