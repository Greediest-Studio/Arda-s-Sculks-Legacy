package sculk.of.ixra.combat;

import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.Vec3d;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.*;
import net.minecraftforge.fml.relauncher.Side;

/** Single-particle packets preserve the upstream positions without extending FFD's beam length. */
@Mod.EventBusSubscriber(modid="sculks_of_arda")
public final class LegacyParticles {
    private LegacyParticles(){ }
    public static void register(){LegacyCombat.NETWORK.registerMessage(Handler.class,Message.class,1,Side.CLIENT);}
    public static void sonic(World world,Vec3d position){spawn(world,position,false);}
    public static void radioactiveSonic(World world,Vec3d position){spawn(world,position,true);}
    private static void spawn(World world,Vec3d position,boolean radioactive){
        if(!world.isRemote)LegacyCombat.NETWORK.sendToAllAround(new Message(world.provider.getDimension(),position,radioactive),new NetworkRegistry.TargetPoint(world.provider.getDimension(),position.x,position.y,position.z,64));
    }
    /** Preserve the source's registered particle name in the legacy /particle command. */
    @SubscribeEvent public static void command(CommandEvent event){
        String[] args=event.getParameters();
        if(!event.getCommand().getName().equals("particle")||args.length==0||!args[0].equals("sculks_of_arda:radioactive_sonic_boom")||!(event.getSender().getEntityWorld() instanceof WorldServer))return;
        event.setCanceled(true);
        try{
            if(args.length<8)throw new WrongUsageException("commands.particle.usage");
            WorldServer world=(WorldServer)event.getSender().getEntityWorld();Vec3d origin=event.getSender().getPositionVector();
            double x=CommandBase.parseDouble(origin.x,args[1],true),y=CommandBase.parseDouble(origin.y,args[2],true),z=CommandBase.parseDouble(origin.z,args[3],true);
            double dx=CommandBase.parseDouble(args[4]),dy=CommandBase.parseDouble(args[5]),dz=CommandBase.parseDouble(args[6]);CommandBase.parseDouble(args[7]);
            int count=args.length>8?CommandBase.parseInt(args[8],0):0;boolean force=args.length>9&&args[9].equals("force");
            EntityPlayerMP player=args.length>10?CommandBase.getPlayer(world.getMinecraftServer(),event.getSender(),args[10]):null;
            for(int i=0;i<Math.max(1,count);i++){
                Vec3d point=count==0?new Vec3d(x,y,z):new Vec3d(x+world.rand.nextGaussian()*dx,y+world.rand.nextGaussian()*dy,z+world.rand.nextGaussian()*dz);
                Message message=new Message(world.provider.getDimension(),point,true);
                if(player==null)LegacyCombat.NETWORK.sendToAllAround(message,new NetworkRegistry.TargetPoint(world.provider.getDimension(),point.x,point.y,point.z,force?512:32));
                else if(player.dimension==world.provider.getDimension()&&player.getDistanceSq(point.x,point.y,point.z)<(force?512D*512:32D*32))LegacyCombat.NETWORK.sendTo(message,player);
            }
            CommandBase.notifyCommandListener(event.getSender(),event.getCommand(),"commands.particle.success",args[0],Math.max(1,count));
        }catch(CommandException error){event.setException(error);}
    }
    public static final class Message implements IMessage{
        public int dimension;public double x,y,z;public boolean radioactive;
        public Message(){ }
        Message(int dimension,Vec3d point,boolean radioactive){this.dimension=dimension;x=point.x;y=point.y;z=point.z;this.radioactive=radioactive;}
        @Override public void fromBytes(ByteBuf bytes){dimension=bytes.readInt();x=bytes.readDouble();y=bytes.readDouble();z=bytes.readDouble();radioactive=bytes.readBoolean();}
        @Override public void toBytes(ByteBuf bytes){bytes.writeInt(dimension);bytes.writeDouble(x);bytes.writeDouble(y);bytes.writeDouble(z);bytes.writeBoolean(radioactive);}
    }
    public static final class Handler implements IMessageHandler<Message,IMessage>{
        @Override public IMessage onMessage(Message message,MessageContext context){
            if(!Double.isFinite(message.x)||!Double.isFinite(message.y)||!Double.isFinite(message.z))return null;
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(()->{
                try{Class.forName("sculk.of.ixra.client.entity.LegacyParticleClient").getMethod("receive",Message.class).invoke(null,message);}
                catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot spawn sculk particle",error);}
            });return null;
        }
    }
}
