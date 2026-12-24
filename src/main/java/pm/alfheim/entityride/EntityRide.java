package pm.alfheim.entityride;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.network.play.client.C17PacketCustomPayload;

/**
 * Boats, carrot-steered pigs and saddled horses are moved by their rider's own client, as since
 * Minecraft 1.9, on servers that offer it (RustBukkit). On any other server the mod sends nothing
 * and changes nothing.
 *
 * <p>The messages on {@link #CHANNEL} are described in RustBukkit's rust/ENTITYRIDE.md.
 */
@Mod(modid = "entityride", name = "Alfheim EntityRide", version = EntityRide.VERSION, acceptableRemoteVersions = "*")
public final class EntityRide {
    static final String VERSION = "1.2";
    private static final String CHANNEL = "RB|EntityRide";
    private static final int PROTOCOL = 1;

    // to the server
    private static final int HELLO = 0, MOVE = 1, READY = 2;
    // from the server (and HELLO)
    private static final int CONTROL = 1, RELEASE = 2, PARAMS = 3, PUSH = 4;

    private final Queue<ByteBuf> inbox = new ConcurrentLinkedQueue<ByteBuf>();
    private WorldClient world;
    private boolean greeted, offered;
    private Driver driver;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (event.getSide().isClient()) {
            NetworkRegistry.INSTANCE.newEventDrivenChannel(CHANNEL).register(this);
            FMLCommonHandler.instance().bus().register(this);
        }
    }

    @SubscribeEvent
    public void received(FMLNetworkEvent.ClientCustomPacketEvent event) {
        inbox.add(event.packet.payload().copy());
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld != world) {
            // joined, or changed dimension or (behind a proxy) server: whatever held is over
            world = mc.theWorld;
            greeted = false;
            driver = null;
        }
        if (world == null || mc.thePlayer == null) {
            inbox.clear();
            offered = false;
            return;
        }
        if (!greeted) {
            // the brand comes right after the login; a proxy may add its own name to it
            String brand = mc.thePlayer.getClientBrand();
            if (brand != null && brand.contains("RustBukkit")) {
                greeted = true;
                send(Unpooled.buffer(2).writeByte(HELLO).writeByte(PROTOCOL));
            }
        }
        for (ByteBuf b; (b = inbox.poll()) != null; ) {
            try {
                handle(b);
            } catch (IndexOutOfBoundsException shortMessage) {
                // not one of ours after all
            }
        }
        if (driver != null) {
            if (driver.lost(mc.thePlayer)) {
                driver = null;
            } else if (driver.tick(mc.thePlayer)) {
                send(driver.position(Unpooled.buffer(37).writeByte(MOVE)));
            }
        }
    }

    private void handle(ByteBuf b) {
        int kind = b.readUnsignedByte();
        if (kind == HELLO) {
            offered = b.readUnsignedByte() == PROTOCOL;
            return;
        }
        if (!offered) {
            return;
        }
        int epoch = b.readInt();
        if (kind == CONTROL) {
            driver = new Driver(epoch, b, driver);
        } else if (kind == RELEASE) {
            if (driver != null) {
                driver.release();
                driver = null;
            }
            send(Unpooled.buffer(1).writeByte(READY));
        } else if (driver != null && driver.epoch == epoch) {
            if (kind == PARAMS) {
                driver.readParams(b);
            } else if (kind == PUSH) {
                driver.push(b.readDouble(), b.readDouble(), b.readDouble());
            }
        }
    }

    private static void send(ByteBuf b) {
        byte[] data = new byte[b.readableBytes()];
        b.readBytes(data);
        Minecraft.getMinecraft().thePlayer.sendQueue.addToSendQueue(new C17PacketCustomPayload(CHANNEL, data));
    }
}
