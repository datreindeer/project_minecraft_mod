package com.mechanical.client.clan;

import java.io.IOException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.mechanical.Calendar;
import com.mechanical.Mechanical;
import com.mechanical.clan.ServerListInfo;
import com.mechanical.client.CalendarHud;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * What the title screen's Multiplayer button opens: one large page for the official server (its world, tribes, players
 * and what is new in this version), with the vanilla server list (own servers and LAN) behind "Private Server".
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class OfficialServerScreen extends Screen {
    private static final String ADDRESS = "jackt.yngvehome.se";
    private static final int MAX_WIDTH = 440, CARD_BOTTOM = 232, PAD = 8, HEAD = 36, LINE = 12, REFRESH_TICKS = 200;
    private static final int TEXT = 0xFFE0D0B8, GOOD = 0xFF80D060, WARN = 0xFFE0A040, BAD = 0xFFE06050;
    /** Set while the player is in the vanilla list, so it (also after leaving one of its servers) is not replaced by this page. */
    private static boolean privateMode;

    private final Screen lastScreen;
    private final String address;
    private final ServerStatusPinger pinger = new ServerStatusPinger();
    /** What the page shows, and the ping not yet answered (null when none). */
    private ServerData data, pending;
    private FaviconTexture icon;
    private byte[] iconBytes;
    private Button join;
    private List<String> news = List.of();
    private int ticks;

    public OfficialServerScreen(Screen lastScreen, String address) {
        super(Component.translatable("gui.mechanical.official.name"));
        this.lastScreen = lastScreen;
        this.address = address;
    }

    @SubscribeEvent
    static void onOpening(ScreenEvent.Opening event) {
        if (event.getNewScreen() instanceof TitleScreen) privateMode = false;
        // exactly vanilla's class: another mod's own subclass is left alone
        else if (!privateMode && event.getNewScreen() != null && event.getNewScreen().getClass() == JoinMultiplayerScreen.class)
            event.setNewScreen(new OfficialServerScreen(new TitleScreen(), ADDRESS));
    }

    @Override
    protected void init() {
        privateMode = false;
        if (data == null) {
            data = new ServerData(title.getString(), address, ServerData.Type.OTHER);
            news = readNews();
            ping();
        }
        if (icon == null) {
            icon = FaviconTexture.forServer(minecraft.getTextureManager(), address);
            iconBytes = null;
        }
        int mid = width / 2;
        join = addRenderableWidget(Button.builder(Component.translatable("gui.mechanical.official.join"),
                b -> ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(data.ip), data, false, null))
                .bounds(mid - 100, height - 50, 200, 20).build());
        join.active = data.state() == ServerData.State.SUCCESSFUL;
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> onClose()).bounds(mid - 100, height - 26, 98, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.mechanical.official.private"), b -> {
            privateMode = true;
            minecraft.gui.setScreen(new JoinMultiplayerScreen(this));
        }).bounds(mid + 2, height - 26, 98, 20).build());
    }

    /** As vanilla's server list does it: off the render thread (the address lookup can block). */
    private void ping() {
        // a new object each time: the page keeps showing the last answer while the next one is fetched
        ServerData next = new ServerData(title.getString(), address, ServerData.Type.OTHER);
        next.setState(ServerData.State.PINGING);
        EventLoopGroupHolder group = EventLoopGroupHolder.remote(minecraft.options.useNativeTransport());
        Thread thread = new Thread(() -> {
            try {
                pinger.pingServer(next, () -> {}, () -> {
                    next.setState(next.protocol == SharedConstants.getCurrentVersion().protocolVersion()
                            ? ServerData.State.SUCCESSFUL : ServerData.State.INCOMPATIBLE);
                    minecraft.execute(() -> show(next));
                }, group);
            } catch (UnknownHostException | RuntimeException e) {
                minecraft.execute(() -> fail(next));
            }
        }, "Jackt server ping");
        thread.setDaemon(true);
        pending = next;
        thread.start();
    }

    private void show(ServerData answer) {
        data = answer;
        pending = null;
    }

    private void fail(ServerData answer) {
        answer.setState(ServerData.State.UNREACHABLE);
        show(answer);
    }

    @Override
    public void tick() {
        super.tick();
        pinger.tick();
        // a failed ping never calls back: the pinger only blanks the status (unknown host, refused); silence counts at the next refresh
        if (pending != null && pending.status == CommonComponents.EMPTY) fail(pending);
        if (++ticks % REFRESH_TICKS == 0) {
            if (pending != null) fail(pending);
            pinger.removeAll();
            ping();
        }
        join.active = data.state() == ServerData.State.SUCCESSFUL;
    }

    @Override
    public void removed() {
        pinger.removeAll();
        if (icon != null) icon.close();
        icon = null;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(lastScreen);
    }

    private List<String> readNews() {
        var resource = minecraft.getResourceManager().getResource(Identifier.fromNamespaceAndPath(Mechanical.MODID, "news.txt"));
        if (resource.isEmpty()) return List.of();
        try (var in = resource.get().open()) {
            return Arrays.stream(new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")).filter(l -> !l.isBlank()).toList();
        } catch (IOException e) {
            Mechanical.LOGGER.warn("Could not read news.txt", e);
            return List.of();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        super.extractRenderState(g, mouseX, mouseY, a);
        // the card grows with the window, in steps of whole screen pixels so the text stays sharp
        float guiScale = minecraft.getWindow().getGuiScale();
        float k = Math.max(1, (float) Math.floor(Math.min(width * 0.84F / MAX_WIDTH, (height - 58F) / CARD_BOTTOM) * guiScale) / guiScale);
        g.pose().pushMatrix();
        g.pose().scale(k, k);
        card(g, (int) (width / k), (int) ((height - 58) / k));
        g.pose().popMatrix();
    }

    /** The title and the card, in a space {@code width} wide whose lowest free row is {@code floor}. */
    private void card(GuiGraphicsExtractor g, int width, int floor) {
        g.centeredText(font, title, width / 2, 8, TEXT);
        ServerListInfo info = data.state() == ServerData.State.SUCCESSFUL ? ServerListInfo.of(data.players) : null;
        int w = Math.min(MAX_WIDTH, width - 20), x0 = (width - w) / 2, y0 = 22, y1 = Math.min(floor, CARD_BOTTOM);
        TribeTabList.frame(g, x0, y0, x0 + w, y1);
        int x = x0 + PAD, right = x0 + w - PAD, y = y0 + PAD;

        header(g, info, x, right, y);
        y += HEAD - 4;
        g.fill(x, y, right, y + 1, TribeTabList.BORDER);
        y += 5;
        if (info == null) {
            // a server that answers without the mod shows as offline: the official one always runs it
            Component state = Component.translatable("gui.mechanical.official." + switch (data.state()) {
                case INITIAL, PINGING -> "connecting";
                case INCOMPATIBLE -> "incompatible";
                default -> "offline";
            });
            g.centeredText(font, state, width / 2, (y + y1) / 2 - 4, TribeTabList.DIM);
            return;
        }

        // the news keeps the bottom of the card; a low window drops lines of it first
        int newsLines = Math.clamp((y1 - y - 80) / LINE - 1, 0, news.size());
        int bottom = newsLines == 0 ? y1 - 4 : y1 - 4 - (newsLines + 1) * LINE - 5;
        int colW = (w - 3 * PAD) / 2, x2 = x + colW + PAD;
        world(g, info, x, y, colW);
        g.fill(x2 - PAD / 2 - 1, y, x2 - PAD / 2, bottom, TribeTabList.BORDER);
        people(g, info, x2, y, colW, bottom);
        if (newsLines > 0) {
            int ny = bottom + 3;
            g.fill(x, ny, right, ny + 1, TribeTabList.BORDER);
            ny += 5;
            heading(g, Component.translatable("gui.mechanical.official.news", ServerListInfo.modVersion()), x, ny);
            for (int i = 0; i < newsLines; i++) line(g, "- " + news.get(i), x, ny += LINE, right - x, TEXT);
        }
    }

    /** Icon, the server's name, players and ping, and whether its version matches ours. */
    private void header(GuiGraphicsExtractor g, ServerListInfo info, int x, int right, int y) {
        byte[] bytes = data.getIconBytes();
        if (bytes != null && !Arrays.equals(bytes, iconBytes)) {
            iconBytes = bytes;
            try {
                icon.upload(NativeImage.read(bytes));
            } catch (IOException | RuntimeException e) {
                Mechanical.LOGGER.warn("Bad server icon", e);
            }
        }
        g.blit(RenderPipelines.GUI_TEXTURED, icon.textureLocation(), x, y - 2, 0, 0, 24, 24, 24, 24);
        String name = info == null || info.name().isBlank() ? title.getString() : info.name();
        line(g, name, x + 30, y, right - x - 30 - 90, 0xFFFFFFFF);
        if (info == null) return;
        String mine = ServerListInfo.modVersion();
        if (!info.version().isEmpty()) {
            boolean same = info.version().equals(mine);
            line(g, Component.translatable("gui.mechanical.official." + (same ? "same_version" : "other_version"), info.version(), mine).getString(),
                    x + 30, y + LINE, right - x - 30, same ? GOOD : WARN);
        }
        String ping = data.ping + " ms", count = data.players == null ? "" : data.players.online() + "/" + data.players.max();
        int px = right - font.width(ping);
        g.text(font, ping, px, y, data.ping < 150 ? GOOD : data.ping < 400 ? WARN : BAD, true);
        g.text(font, count, px - 8 - font.width(count), y, TEXT, true);
    }

    private void world(GuiGraphicsExtractor g, ServerListInfo info, int x, int y, int w) {
        heading(g, Component.translatable("gui.mechanical.official.world"), x, y);
        int age = info.age(), season = Calendar.season(info.clock());
        TribeTabList.ageIcon(g, x, y += LINE, age);
        g.text(font, TribeTabList.ageLong(age), x + TribeTabList.ICON + 3, y + 1,
                TribeTabList.AGE_COLOURS[Math.clamp(age, 0, TribeTabList.AGE_COLOURS.length - 1)], true);
        y += LINE + 2;
        // the date is one string and wraps in a narrow column
        for (var part : font.split(Calendar.describe(info.clock()), w)) {
            g.text(font, part, x, y, CalendarHud.SEASON_COLOURS[season], true);
            y += LINE;
        }
        int days = Calendar.SEASON_DAYS - Calendar.dayOfYear(info.clock()) % Calendar.SEASON_DAYS;
        Component next = Component.translatable("calendar.mechanical.season." + Calendar.SEASONS[(season + 1) % 4]);
        line(g, Component.translatable("gui.mechanical.official.next_season" + (days == 1 ? "_one" : ""), next, days).getString(), x, y, w, TEXT);
        y += LINE;
        if (info.weather() >= 0 && info.weather() < ServerListInfo.WEATHER.length) {
            line(g, Component.translatable("gui.mechanical.official.weather." + ServerListInfo.WEATHER[info.weather()]).getString(), x, y, w, TEXT);
            y += LINE;
        }
        if (info.bloodMoon()) line(g, Component.translatable("gui.mechanical.official.blood_moon").getString(), x, y, w, BAD);
    }

    /** The tribes' chips, then who is online (vanilla's player sample, which respects "allow server listings"). */
    private void people(GuiGraphicsExtractor g, ServerListInfo info, int x, int y, int w, int bottom) {
        heading(g, Component.translatable("gui.mechanical.official.tribes").append(" (" + info.tribes() + ")"), x, y);
        y += LINE;
        // room for the online heading and one line of names stays below the chips; if not all fit, one row says "+N more"
        int room = Math.max(1, (bottom - y - 2 * LINE - 2) / ServerListDetails.ROW);
        int shown = info.tribes() <= Math.min(room, info.shown().size()) ? info.tribes() : Math.min(info.shown().size(), room - 1);
        for (ServerListInfo.Tribe tribe : info.shown().subList(0, shown)) {
            ServerListDetails.tribe(g, font, tribe, x, y, w);
            y += ServerListDetails.ROW;
        }
        if (info.tribes() > shown) {
            line(g, Component.translatable("gui.mechanical.servers.more", info.tribes() - shown).getString(), x, y + 2, w, TribeTabList.DIM);
            y += ServerListDetails.ROW;
        }
        y += 2;
        heading(g, Component.translatable("gui.mechanical.official.online"), x, y);
        List<String> names = new ArrayList<>();
        for (Component player : data.playerList) names.add(player.getString());
        String list = names.isEmpty() ? Component.translatable("gui.mechanical.official.nobody").getString() : String.join(", ", names);
        for (var part : font.split(Component.literal(list), w)) {
            if ((y += LINE) + 9 > bottom) break;
            g.text(font, part, x, y, TEXT, true);
        }
    }

    private void heading(GuiGraphicsExtractor g, Component text, int x, int y) {
        g.text(font, text, x, y, TribeTabList.DIM, false);
    }

    private void line(GuiGraphicsExtractor g, String text, int x, int y, int w, int colour) {
        g.text(font, font.plainSubstrByWidth(text, w), x, y, colour, true);
    }
}
