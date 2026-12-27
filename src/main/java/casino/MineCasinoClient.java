package casino;

import casino.MineCasino.Evento;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public class MineCasinoClient implements ClientModInitializer {

    // -1 = inactivo
    static int t = -1, tm = -1;
    static Evento elegido;
    static String muerto = "";

    @Override
    public void onInitializeClient() {
        KeyMapping tecla = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.minecasino.panel", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (tecla.consumeClick())
                if (ClientPlayNetworking.canSend(MineCasino.Pedido.TYPE))
                    ClientPlayNetworking.send(new MineCasino.Pedido(MineCasino.ABRIR));
            if (mc.level == null) { t = -1; tm = -1; return; }
            if (t >= 0) tickRuleta();
            if (tm >= 0 && ++tm > 100) tm = -1;
        });

        ClientPlayNetworking.registerGlobalReceiver(MineCasino.Orden.TYPE, (orden, context) -> {
            if (orden.valor() == MineCasino.ABRIR) context.client().gui.setScreen(new Panel(0));
            else { elegido = Evento.values()[orden.valor()]; t = 0; }
        });

        ClientPlayNetworking.registerGlobalReceiver(MineCasino.Muerte.TYPE, (m, context) -> {
            muerto = m.nombre();
            tm = 0;
            sonar(SimpleSoundInstance.forUI(SoundEvents.SOUL_ESCAPE, 0.8f));
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("minecasino", "hud"), (g, delta) -> {
            float a = delta.getGameTimeDeltaPartialTick(false);
            if (t >= 0) dibujarRuleta(g, t + a);
            if (tm >= 0) dibujarMuerte(g, tm + a);
        });
    }

    static void sonar(SimpleSoundInstance s) { Minecraft.getInstance().getSoundManager().play(s); }

    static void tickRuleta() {
        t++;
        if (t == 25) sonar(SimpleSoundInstance.forUI(SoundEvents.LEVER_CLICK, 0.7f));
        if (t > 30 && t < 140 && t % 3 == 0) sonar(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT, 1.5f));
        if (t == 80 || t == 110 || t == 140) sonar(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL, 1.2f));
        if (t == 150) sonar(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f));
        // Contador: "pim" cada segundo
        if (t >= 220 && t < 420 && (t - 220) % 20 == 0) sonar(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1f));
        if (t == 420) sonar(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 2f));
        if (t > 460) t = -1;
    }

    static int alfa(int c, int a) { return (a << 24) | (c & 0xFFFFFF); }

    // Rectángulo con borde negro, estilo pixel art
    static void caja(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int c) {
        g.fill(x0, y0, x1, y1, 0xFF111111);
        g.fill(x0 + 2, y0 + 2, x1 - 2, y1 - 2, c);
    }

    static void texto(GuiGraphicsExtractor g, String s, float x, float y, float escala, int c) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(escala, escala);
        g.centeredText(Minecraft.getInstance().font, Component.literal(s), 0, 0, c);
        g.pose().popMatrix();
    }

    static void icono(GuiGraphicsExtractor g, Evento ev, int x, int y, float escala) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(escala, escala);
        g.item(new ItemStack(ev.icono), -8, -8);
        g.pose().popMatrix();
    }

    static void dibujarRuleta(GuiGraphicsExtractor g, float ahora) {
        int w = g.guiWidth(), h = g.guiHeight();
        if (ahora < 215) {
            // Baja desde arriba; al final vuelve a subir
            float baja = Math.min(1, ahora / 20f);
            float fuera = (1 - baja) * (1 - baja) + Math.max(0, (ahora - 200) / 15f);
            float escala = Math.min(1f, (h - 16) / 224f);
            g.pose().pushMatrix();
            g.pose().translate(w / 2f, h / 2f - fuera * h);
            g.pose().scale(escala, escala);
            maquina(g, ahora);
            g.pose().popMatrix();
        }
        // Humo
        if (ahora >= 205 && ahora < 265) {
            float p = (ahora - 205) / 60f;
            for (int i = 0; i < 45; i++) {
                double ang = i * 2.4;
                float d = 15 + p * (40 + i % 7 * 14);
                int x = w / 2 + (int) (Math.cos(ang) * d), y = h / 2 + (int) (Math.sin(ang) * d - p * 40);
                int r = 6 + i % 5 * 3 + (int) (p * 12);
                int c = alfa(i % 2 == 0 ? 0xBDBDBD : 0xEEEEEE, (int) (170 * (1 - p)));
                g.fill(x - r, y - r / 2, x + r, y + r / 2, c);
                g.fill(x - r / 2, y - r, x + r / 2, y + r, c);
            }
        }
        // Contador arriba
        if (ahora >= 220) {
            int seg = Math.max(0, (int) Math.ceil((420 - ahora) / 20f));
            g.fill(w / 2 - 80, 6, w / 2 + 80, 52, 0xB0000000);
            g.fill(w / 2 - 80, 50, w / 2 + 80, 52, elegido.color);
            texto(g, elegido.nombre, w / 2f, 11, 1, elegido.color);
            texto(g, seg > 0 ? String.valueOf(seg) : "¡YA!", w / 2f, 26, 2.5f, 0xFFFFFFFF);
        }
        // Bordes y confeti al ganar
        if (ahora >= 150 && ahora < 260) {
            for (int i = 0; i < 20; i++) {
                int c = alfa(elegido.color, 220 * (20 - i) / 20);
                g.fill(i, i, w - i, i + 1, c);
                g.fill(i, h - i - 1, w - i, h - i, c);
                g.fill(i, i + 1, i + 1, h - i - 1, c);
                g.fill(w - i - 1, i + 1, w - i, h - i - 1, c);
            }
            float tc = ahora - 150;
            for (int i = 0; i < 140; i++) {
                float y = -8 - (i * 37 % 90) + tc * (3 + i % 5);
                if (y < -8 || y > h) continue;
                int x = Math.floorMod(i * 97, w) + (int) (Math.sin(tc * 0.15f + i) * 8);
                g.fill(x, (int) y, x + 5, (int) y + 3, Evento.values()[i % Evento.values().length].color);
            }
        }
    }

    // Dibujada alrededor del punto (0,0)
    static void maquina(GuiGraphicsExtractor g, float ahora) {
        // Cúpula
        caja(g, -7, -112, 7, -98, 0xFFD94452);
        caja(g, -24, -100, 24, -90, 0xFFD6A032);
        caja(g, -48, -92, 48, -80, 0xFF8266AE);
        caja(g, -64, -82, 64, -64, 0xFF8266AE);
        for (int x = -46; x <= 40; x += 28) g.fill(x, -76, x + 9, -68, 0xFFE0B455);
        // Banda roja con luces
        caja(g, -78, -66, 78, -40, 0xFFB93A58);
        for (int i = 0; i < 9; i++) {
            int x = -68 + i * 16;
            boolean on = ((int) (ahora / 4) + i) % 2 == 0;
            g.fill(x, -56, x + 7, -49, on ? 0xFFFFF59D : 0xFFC99A36);
        }
        // Cuerpo, ventana y rodillos
        caja(g, -72, -42, 72, 40, 0xFFD6A032);
        caja(g, -62, -42, 62, 38, 0xFF5282B8);
        caja(g, -52, -32, 52, 30, 0xFFE0B455);
        Evento[] lista = Evento.values();
        for (int r = 0; r < 3; r++) {
            int x = -47 + r * 32;
            float parada = 50 + r * 30;
            float giro = Math.max(0, ahora - 30);
            float falta = Math.max(0, parada - giro) / parada;
            float pos = elegido.ordinal() - falta * falta * (36 + r * 12);
            int base = (int) Math.floor(pos);
            caja(g, x, -28, x + 30, 26, 0xFF3D4563);
            g.enableScissor(x + 2, -26, x + 28, 24);
            for (int i = -1; i <= 2; i++) {
                Evento ev = lista[Math.floorMod(base + i, lista.length)];
                icono(g, ev, x + 15, -1 - Math.round((i - (pos - base)) * 28), 1.4f);
            }
            g.disableScissor();
        }
        // Consola, botones y base
        caja(g, -84, 38, 84, 62, 0xFFE0B455);
        for (int i = 0; i < 4; i++) caja(g, -60 + i * 36, 44, -48 + i * 36, 56, 0xFFD94452);
        caja(g, -82, 60, 82, 74, 0xFF3D4563);
        caja(g, -70, 72, 70, 112, 0xFFB93A58);
        caja(g, -32, 74, 32, 100, 0xFFD6A032);
        g.fill(-18, 76, 18, 86, 0xFF2B2F47);
        // Palanca
        float p = ahora < 22 || ahora > 46 ? 0 : (float) Math.sin((ahora - 22) / 24 * Math.PI);
        int y = -28 + (int) (p * 40);
        caja(g, 72, 18, 94, 30, 0xFFD6A032);
        caja(g, 84, y, 90, 22, 0xFFBFC8DA);
        caja(g, 78, y - 12, 96, y + 4, 0xFFE4E8F0);
    }

    // # negro, w blanco, l gris claro, g gris
    static final String[] CALAVERA = {
        "....########....",
        "..##llwwwwll##..",
        ".#glwwwwwwwwlg#.",
        "#glwwwwwwwwwwlg#",
        "#glwwwwwwwwwwlg#",
        "#gl###wwww###lg#",
        "#g#####ww#####g#",
        "#g#####ww#####g#",
        "#lw###w##w###wl#",
        ".##wwww##wwww##.",
        "..#llwwwwwwll#..",
        "..#g#w#w#w#wg#..",
        "..#g########g#..",
        "..#gl#w#w#wlg#..",
        "...#llwwwwll#...",
        "....########....",
    };

    static void dibujarMuerte(GuiGraphicsExtractor g, float ahora) {
        int w = g.guiWidth(), h = g.guiHeight();
        float aparece = Math.min(1, ahora / 15f);
        float opaco = Math.min(aparece, Math.max(0, (100 - ahora) / 20f));
        if (opaco <= 0.05f) return;
        g.fill(0, 0, w, h, alfa(0, (int) (150 * opaco)));
        int px = Math.max(2, h / 40);
        int x0 = w / 2 - 8 * px, y0 = h / 2 - 12 * px - (int) (ahora * 0.15f);
        for (int f = 0; f < CALAVERA.length; f++)
            for (int c = 0; c < 16; c++) {
                char k = CALAVERA[f].charAt(c);
                if (k == '.' || f > aparece * 16) continue;
                int col = k == '#' ? 0x0D0A0B : k == 'w' ? 0xFFFFFF : k == 'l' ? 0xD6D6D6 : 0x9E9E9E;
                g.fill(x0 + c * px, y0 + f * px, x0 + (c + 1) * px, y0 + (f + 1) * px, alfa(col, (int) (255 * opaco)));
            }
        int a = Math.max(8, (int) (255 * opaco));
        texto(g, "Una alma ha sido liberada", w / 2f, h / 2f + 6 * px, 2, alfa(0x9BE7FF, a));
        texto(g, muerto, w / 2f, h / 2f + 6 * px + 24, 1.5f, alfa(0xFFFFFF, a));
    }

    // pagina 0 = bienvenida, 1 = menú, 2 = eventos
    static class Panel extends Screen {
        private final int pagina;
        Panel(int pagina) { super(Component.literal("Panel")); this.pagina = pagina; }

        private void boton(String s, int y, Runnable accion) {
            addRenderableWidget(Button.builder(Component.literal(s), b -> accion.run())
                .bounds(width / 2 - 90, height / 2 + y, 180, 20).build());
        }

        private void ir(Screen s) { Minecraft.getInstance().gui.setScreen(s); }

        @Override
        protected void init() {
            if (pagina == 0) boton("▶ Entrar", 20, () -> ir(new Panel(1)));
            if (pagina == 1) {
                boton("🎰 Eventos de máquina", -20, () -> ir(new Panel(2)));
                boton("☠ Probar animación de muerte", 6, () -> {
                    muerto = Minecraft.getInstance().player.getName().getString();
                    tm = 0;
                    onClose();
                });
                boton("Volver", 40, () -> ir(new Panel(0)));
            }
            if (pagina == 2) boton("Volver", 72, () -> ir(new Panel(1)));
        }

        private int cartaX(int i) { return width / 2 - 161 + (i % 4) * 82 + (i / 4) * 41; }
        private int cartaY(int i) { return height / 2 - 56 + (i / 4) * 60; }

        private int bajo(double mx, double my) {
            if (pagina == 2)
                for (int i = 0; i < Evento.values().length; i++)
                    if (mx >= cartaX(i) && mx < cartaX(i) + 76 && my >= cartaY(i) && my < cartaY(i) + 54) return i;
            return -1;
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
            int x0 = width / 2 - 172, x1 = width / 2 + 172, y0 = height / 2 - 92, y1 = height / 2 + 94;
            g.fillGradient(x0, y0, x1, y1, 0xEE2A1B45, 0xEE0E0A1C);
            g.fill(x0, y0, x1, y0 + 3, 0xFFFF4FD8);
            super.extractRenderState(g, mx, my, a); // botones encima del fondo
            if (pagina == 0) {
                texto(g, "¡Bienvenido!", width / 2f, height / 2f - 36, 3, 0xFFFFE082);
                texto(g, "Panel de administración", width / 2f, height / 2f - 4, 1, 0xFFB0A8C8);
                return;
            }
            texto(g, pagina == 1 ? "✦ MENÚ ✦" : "✦ EVENTOS DE MÁQUINA ✦", width / 2f, y0 + 12, 1.3f, 0xFFFFE082);
            if (pagina != 2) return;
            int sobre = bajo(mx, my);
            for (Evento ev : Evento.values()) {
                int i = ev.ordinal();
                int x = cartaX(i), y = cartaY(i) - (i == sobre ? 3 : 0);
                g.fillGradient(x, y, x + 76, y + 54, alfa(ev.color, i == sobre ? 170 : 90), 0xF0120C22);
                g.fill(x, y, x + 6, y + 54, ev.color);
                icono(g, ev, x + 41, y + 20, i == sobre ? 1.8f : 1.5f);
                texto(g, ev.corto, x + 41, y + 40, 1, 0xFFFFFFFF);
            }
            if (sobre >= 0) texto(g, Evento.values()[sobre].info, width / 2f, height / 2f + 61, 1, 0xFFD1C4E9);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent e, boolean doble) {
            int i = bajo(e.x(), e.y());
            if (e.button() == 0 && i >= 0) {
                ClientPlayNetworking.send(new MineCasino.Pedido(i));
                onClose();
                return true;
            }
            return super.mouseClicked(e, doble);
        }

        @Override public boolean isPauseScreen() { return false; }
    }
}
