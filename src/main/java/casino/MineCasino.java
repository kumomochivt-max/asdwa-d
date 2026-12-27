package casino;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import io.netty.buffer.ByteBuf;

public class MineCasino implements ModInitializer {

    // Cambia aquí tus eventos: nombre, objeto y color
    public enum Evento {
        PVP("Torneo PvP", "PvP", "Combate entre jugadores. ¡Solo uno gana!", Items.REDSTONE_BLOCK, 0xFFFF5252),
        TESORO("Búsqueda del tesoro", "Tesoro", "Encuentra el botín escondido.", Items.GOLD_BLOCK, 0xFFFFC107),
        PARKOUR("Carrera de parkour", "Parkour", "Salta y llega primero a la meta.", Items.EMERALD_BLOCK, 0xFF00C853),
        SPLEEF("Spleef", "Spleef", "Rompe el suelo de tus rivales.", Items.DIAMOND_BLOCK, 0xFF26C6DA),
        CONSTRUCCION("Concurso de construcción", "Construcción", "Construye el mejor diseño.", Items.LAPIS_BLOCK, 0xFF536DFE),
        JEFE("Invasión del jefe", "Jefe", "Sobrevivan todos juntos al jefe.", Items.AMETHYST_BLOCK, 0xFFE040FB),
        CREEPERS("Creepers cargados", "Creepers", "Cuidado: creepers con carga eléctrica.", Items.CREEPER_HEAD, 0xFF76FF03);

        public final String nombre, corto, info;
        public final Item icono;
        public final int color;
        Evento(String n, String k, String d, Item i, int c) { nombre = n; corto = k; info = d; icono = i; color = c; }
    }

    public static final int ABRIR = -1;
    public static final int DURACION = 210; // ticks

    // Cliente -> servidor: ABRIR o el número del evento elegido
    public record Pedido(int valor) implements CustomPacketPayload {
        public static final Type<Pedido> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("minecasino", "pedido"));
        public static final StreamCodec<ByteBuf, Pedido> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, Pedido::valor, Pedido::new);
        @Override public Type<Pedido> type() { return TYPE; }
    }

    // Servidor -> cliente: ABRIR el panel o girar hacia un evento
    public record Orden(int valor) implements CustomPacketPayload {
        public static final Type<Orden> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("minecasino", "orden"));
        public static final StreamCodec<ByteBuf, Orden> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, Orden::valor, Orden::new);
        @Override public Type<Orden> type() { return TYPE; }
    }

    public record Muerte(String nombre) implements CustomPacketPayload {
        public static final Type<Muerte> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("minecasino", "muerte"));
        public static final StreamCodec<ByteBuf, Muerte> CODEC =
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Muerte::nombre, Muerte::new);
        @Override public Type<Muerte> type() { return TYPE; }
    }

    private Evento actual;
    private int restante;

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(Pedido.TYPE, Pedido.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Orden.TYPE, Orden.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(Pedido.TYPE, (pedido, context) -> {
            ServerPlayer jugador = context.player();
            // Solo admins (OP): se comprueba siempre en el servidor
            if (!jugador.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return;
            int v = pedido.valor();
            if (v == ABRIR) {
                ServerPlayNetworking.send(jugador, new Orden(ABRIR));
            } else if (actual == null && v >= 0 && v < Evento.values().length) {
                actual = Evento.values()[v];
                restante = DURACION + 200; // animación + contador
                for (ServerPlayer p : PlayerLookup.all(context.server()))
                    if (ServerPlayNetworking.canSend(p, Orden.TYPE))
                        ServerPlayNetworking.send(p, new Orden(v));
            }
        });

        // Anuncia al terminar la ruleta y bloquea otro giro durante el contador
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (actual == null) return;
            restante--;
            if (restante == 200) {
                int rgb = actual.color & 0xFFFFFF;
                server.getPlayerList().broadcastSystemMessage(
                    Component.literal("[Evento] " + actual.nombre + ": " + actual.info)
                        .withStyle(e -> e.withColor(rgb)), false);
            }
            if (restante <= 0) actual = null;
        });

        // Animación de muerte para todos
        PayloadTypeRegistry.clientboundPlay().register(Muerte.TYPE, Muerte.CODEC);
        ServerLivingEntityEvents.AFTER_DEATH.register((entidad, causa) -> {
            if (!(entidad instanceof ServerPlayer muerto)) return;
            Muerte aviso = new Muerte(muerto.getName().getString());
            for (ServerPlayer p : PlayerLookup.all(muerto.level().getServer()))
                if (ServerPlayNetworking.canSend(p, Muerte.TYPE))
                    ServerPlayNetworking.send(p, aviso);
        });

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> actual = null);
    }
}
