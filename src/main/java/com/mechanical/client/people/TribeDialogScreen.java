package com.mechanical.client.people;

import java.util.ArrayList;
import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mechanical.Coins;
import com.mechanical.client.ui.HideUi;
import com.mechanical.people.Capling;
import com.mechanical.people.CorruptWatcher;
import com.mechanical.people.SpawnSpirit;
import com.mechanical.people.StoneWatcher;
import com.mechanical.people.Tribe;
import com.mechanical.people.TribeDialog;
import com.mechanical.people.Tribesperson;
import com.mechanical.people.TownWizard;
import com.mechanical.people.Wizard;
import com.mechanical.village.TownMayor;
import com.mechanical.village.TownWorker;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.locale.Language;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * What someone being talked to says: a hide panel top left with a live 3D portrait, their name, side and standing, the
 * words typed out with a low murmur, and the answers as a numbered list under it (click or 1-9). The panel slides in from
 * the left and the world behind stays sharp. A click on an answer goes to the server (TribeDialog.Answer) and closes the
 * screen; the server decides.
 */
public class TribeDialogScreen extends Screen {
    private static final int X = 8, Y = 18, PORTRAIT_W = 68, PORTRAIT_H = 88, TEXT_X = 84, LINE = 10, HEAD = 37, ROW = 18, STEP = 20;
    private static final long SLIDE_MS = 220;
    /** Letters per millisecond: with the murmur, and at the pace of a spoken line. */
    private static final float CHARS_PER_MS = 0.055F, VOICED_CHARS_PER_MS = 0.011F;

    private final TribeDialog.Open open;
    private final List<Answer> answers = new ArrayList<>();
    private final List<FormattedCharSequence> lines = new ArrayList<>();
    private List<FormattedCharSequence> names = List.of();
    private int panelW, panelH, textTop, perPage, page, columns;
    private long opened, pageStart, lastBlip;

    private Voices voice;
    private float voicedPace = VOICED_CHARS_PER_MS;
    private boolean hurried; // the player clicked ahead: pages are theirs to turn

    public TribeDialogScreen(TribeDialog.Open open) {
        super(open.name());
        this.open = open;
    }

    @Override
    protected void init() {
        if (opened == 0) {
            opened = pageStart = Util.getMillis();
            // some speakers share words with others of their kind, each in a voice of their own
            var speaker = minecraft.level == null ? null : minecraft.level.getEntity(open.entity());
            voice = Voices.play(open.text(), Voices.who(speaker));
            if (speaker instanceof Capling) voicedPace = 0.015F; // they chatter faster
        }
        panelW = Math.min(280, width - X * 2);
        int textW = panelW - TEXT_X - 8;
        names = font.split(open.name(), textW);
        lines.clear();
        lines.addAll(font.split(open.text(), textW));
        answers.clear();
        if (has(TribeDialog.TRADE)) add("gui.mechanical.tribe_dialog.trade", Coins.SILVER_COIN.get(), TribeDialog.CHOOSE_TRADE);
        if (has(TribeDialog.YES_NO)) {
            add("gui.mechanical.tribe_dialog.yes", Items.CAMPFIRE, TribeDialog.CHOOSE_YES);
            add("gui.mechanical.tribe_dialog.no", Items.BARRIER, TribeDialog.CHOOSE_NO);
        }
        if (has(TribeDialog.ROAD)) add("gui.mechanical.tribe_dialog.road", Items.IRON_SHOVEL, TribeDialog.CHOOSE_ROAD);
        if (has(TribeDialog.UPGRADE)) add("gui.mechanical.tribe_dialog.upgrade", Items.STONE_BRICKS, TribeDialog.CHOOSE_UPGRADE);
        if (has(TribeDialog.QUEST)) add("talk.mechanical.button.quest", Items.WRITABLE_BOOK, TribeDialog.CHOOSE_QUEST);
        if (has(TribeDialog.HIRE)) add("gui.mechanical.tribe_dialog.hire", Items.IRON_SWORD, TribeDialog.CHOOSE_HIRE);
        if (has(TribeDialog.PAY)) add("gui.mechanical.tribe_dialog.pay", Coins.GOLD_COIN.get(), TribeDialog.CHOOSE_PAY);
        if (has(TribeDialog.HOME)) add("gui.mechanical.tribe_dialog.home", Items.BED.red(), TribeDialog.CHOOSE_HOME);
        if (has(TribeDialog.TELEPORT)) add("gui.mechanical.tribe_dialog.teleport", Items.ENDER_PEARL, TribeDialog.CHOOSE_TELEPORT);
        if (has(TribeDialog.GUILD)) add("gui.mechanical.tribe_dialog.guild", Items.BOOK, TribeDialog.CHOOSE_GUILD);
        if (has(TribeDialog.JOIN)) add("gui.mechanical.tribe_dialog.join", Items.BANNER.white(), TribeDialog.CHOOSE_JOIN);
        if (has(TribeDialog.BUY)) add("gui.mechanical.tribe_dialog.buy", Coins.GOLD_COIN.get(), TribeDialog.CHOOSE_BUY);
        if (has(TribeDialog.CAPITAL)) add("gui.mechanical.tribe_dialog.capital", Items.COMPASS, TribeDialog.CHOOSE_CAPITAL);
        if (has(TribeDialog.JOIN_GUILD)) add("gui.mechanical.tribe_dialog.join_guild", Items.BOW, TribeDialog.CHOOSE_JOIN_GUILD);
        if (has(TribeDialog.SHOP)) add("gui.mechanical.tribe_dialog.shop", Coins.SILVER_COIN.get(), TribeDialog.CHOOSE_SHOP);
        if (has(TribeDialog.TRIAL)) add("gui.mechanical.tribe_dialog.trial", Items.TARGET, TribeDialog.CHOOSE_TRIAL);
        if (has(TribeDialog.TRAIN)) add("gui.mechanical.tribe_dialog.train", Items.HAY_BLOCK, TribeDialog.CHOOSE_TRAIN);
        if (has(TribeDialog.AUDIENCE)) add("gui.mechanical.tribe_dialog.audience", Items.GOLDEN_HELMET, TribeDialog.CHOOSE_AUDIENCE);
        if (has(TribeDialog.MEND)) add("gui.mechanical.tribe_dialog.mend", Items.ANVIL, TribeDialog.CHOOSE_MEND);
        if (has(TribeDialog.REINFORCE)) add("gui.mechanical.tribe_dialog.reinforce", Items.IRON_INGOT, TribeDialog.CHOOSE_REINFORCE);
        if (has(TribeDialog.HIRE_HORSE)) add("gui.mechanical.tribe_dialog.hire_horse", Items.SADDLE, TribeDialog.CHOOSE_HIRE_HORSE);
        if (has(TribeDialog.RENT_BED)) add("gui.mechanical.tribe_dialog.rent_bed", Items.BED.white(), TribeDialog.CHOOSE_RENT_BED);
        if (has(TribeDialog.VAULT)) add("gui.mechanical.tribe_dialog.vault", Items.CHEST, TribeDialog.CHOOSE_VAULT);
        if (has(TribeDialog.EXCHANGE)) add("gui.mechanical.tribe_dialog.exchange", Coins.GOLD_COIN.get(), TribeDialog.CHOOSE_EXCHANGE);
        if (has(TribeDialog.RUMOUR)) add("gui.mechanical.tribe_dialog.rumour", Items.WRITABLE_BOOK, TribeDialog.CHOOSE_RUMOUR);
        if (has(TribeDialog.NOTICE)) add("gui.mechanical.tribe_dialog.notice", com.mechanical.village.TownNotices.POSTED_NOTICE.get(), TribeDialog.CHOOSE_NOTICE);
        if (has(TribeDialog.REQUEST)) add("gui.mechanical.tribe_dialog.request", Items.BUNDLE, TribeDialog.CHOOSE_REQUEST);
        if (has(TribeDialog.WATCH_PAY)) add("gui.mechanical.tribe_dialog.watch_pay", Coins.SILVER_COIN.get(), TribeDialog.CHOOSE_WATCH_PAY);
        add("gui.mechanical.tribe_dialog.farewell", Items.OAK_DOOR, -1);

        // a long list goes in two columns; words that still don't fit are paged
        columns = answers.size() * STEP > height / 2 - 20 ? 2 : 1;
        int listH = (answers.size() + columns - 1) / columns * STEP;
        textTop = HEAD + (names.size() - 1) * LINE;
        perPage = Math.max(3, (height - Y - 8 - listH - 3 - textTop - 8) / LINE);
        panelH = Math.max(PORTRAIT_H + 16, textTop + Math.min(perPage, lines.size()) * LINE + 8);
        page = Math.min(page, pages() - 1);
        int rowW = columns == 1 ? Math.min(190, panelW) : (panelW - 6) / 2;
        for (int i = 0; i < answers.size(); i++) {
            Answer b = answers.get(i);
            b.number = i + 1;
            b.baseX = X + (i % columns) * (rowW + 2);
            b.setRectangle(rowW, ROW, b.baseX, Y + panelH + 3 + i / columns * STEP);
            addRenderableWidget(b);
        }
    }

    private boolean has(int bit) {
        return (open.buttons() & bit) != 0;
    }

    private void add(String key, ItemLike icon, int choice) {
        answers.add(new Answer(Component.translatable(key), new ItemStack(icon), choice < 0 ? b -> onClose() : b -> {
            ClientPacketDistributor.sendToServer(new TribeDialog.Answer(open.entity(), choice));
            onClose();
        }));
    }

    private int pages() {
        return Math.max(1, (lines.size() + perPage - 1) / perPage);
    }

    private int pageChars() {
        int n = 0;
        for (int i = page * perPage; i < Math.min(lines.size(), (page + 1) * perPage); i++) n += length(lines.get(i));
        return n;
    }

    private static int length(FormattedCharSequence line) {
        int[] n = {0};
        line.accept((i, style, c) -> ++n[0] > 0);
        return n[0];
    }

    private int typed() {
        return (int) Math.max(0, (Util.getMillis() - pageStart - (page == 0 ? SLIDE_MS / 2 : 0)) * (voice == null ? CHARS_PER_MS : voicedPace));
    }

    /** Show the rest of this page at once, or turn to the next. */
    private boolean advance() {
        hurried = true;
        if (typed() < pageChars()) pageStart = Util.getMillis() - 600_000;
        else if (page + 1 < pages()) {
            page++;
            pageStart = Util.getMillis();
        } else return false;
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return super.mouseClicked(event, doubleClick) || advance();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int n = event.key() - InputConstants.KEY_1;
        if (n >= 0 && n < Math.min(9, answers.size())) {
            answers.get(n).onPress(event);
            return true;
        }
        if (getFocused() == null && event.isSelection() && advance()) return true;
        return super.keyPressed(event);
    }

    private int slide() {
        float t = 1.0F - Mth.clamp((Util.getMillis() - opened) / (float) SLIDE_MS, 0.0F, 1.0F);
        return -Math.round(t * t * t * (panelW + X));
    }

    /** No blur: the world and whoever is talking stay sharp, only a shade from the left. */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        int w = Math.min(width, panelW + 90);
        for (int i = 0; i < w; i += 4) graphics.fill(i, 0, Math.min(w, i + 4), height, (int) (110 * (1.0F - i / (float) w)) << 24);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        int x = X + slide(), typed = typed(), total = pageChars();
        boolean talking = typed < total;
        HideUi.panel(graphics, x, Y, panelW, panelH);
        portrait(graphics, x + 8, Y + 8, mouseX, mouseY, talking);

        int tx = x + TEXT_X, y = Y + 10;
        for (FormattedCharSequence line : names) {
            graphics.text(font, line, tx, y, HideUi.NAME);
            y += LINE;
        }
        if (!open.side().getString().isEmpty()) {
            Component mood = Tribe.standing(open.standing());
            int moodX = x + panelW - 9 - font.width(mood);
            FormattedText side = font.substrByWidth(open.side(), Math.max(0, moodX - tx - 6));
            graphics.text(font, Language.getInstance().getVisualOrder(side), tx, y + 1, HideUi.DIM);
            graphics.text(font, mood, moodX, y + 1, open.standing() < 0 ? HideUi.BAD : open.standing() < Tribe.FRIENDLY ? HideUi.LABEL : HideUi.GOOD);
        }
        HideUi.seam(graphics, tx, Y + textTop - 6, panelW - TEXT_X - 8);

        int left = typed;
        y = Y + textTop;
        for (int i = page * perPage; i < Math.min(lines.size(), (page + 1) * perPage) && left > 0; i++) {
            FormattedCharSequence line = lines.get(i);
            int limit = left;
            graphics.text(font, sink -> {
                int[] n = {0};
                line.accept((at, style, c) -> n[0]++ < limit && sink.accept(at, style, c));
                return true;
            }, tx, y, HideUi.TEXT);
            left -= length(line);
            y += LINE;
        }
        if (!talking && page + 1 < pages() && Util.getMillis() / 400 % 2 == 0) graphics.text(font, "▼", x + panelW - 14, Y + panelH - 14, HideUi.GOLD);
        if (voice == null && talking && typed > 0) murmur();

        for (Answer b : answers) b.setX(b.baseX + slide());
        super.extractRenderState(graphics, mouseX, mouseY, a);
    }

    /** Townsfolk say "hrmm" like any villager, each in their own pitch; everyone else murmurs low. */
    private void murmur() {
        var speaker = minecraft.level == null ? null : minecraft.level.getEntity(open.entity());
        boolean townsfolk = speaker instanceof Villager || speaker instanceof TownMayor || speaker instanceof TownWorker || speaker instanceof TownWizard;
        if (Util.getMillis() - lastBlip <= (townsfolk ? 1100 : 90)) return;
        lastBlip = Util.getMillis();
        float wobble = (float) Math.random();
        if (!townsfolk) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F + wobble * 0.35F, 0.12F));
            return;
        }
        // the mood is read from the lang keys of what is said
        String words = open.text().toString();
        var sound = words.contains(".refuse") || words.contains(".poor") ? SoundEvents.VILLAGER_NO
                : words.contains(".sold") ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_AMBIENT;
        float pitch = speaker instanceof Villager v && v.isBaby() ? 1.5F : speaker instanceof TownWizard ? 0.7F
                : speaker instanceof TownMayor ? 0.8F : 0.9F + speaker.getId() % 5 * 0.05F;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch + wobble * 0.06F, 0.8F));
    }

    /** The speaker's head and shoulders, live: looks toward the mouse and nods while talking. */
    private void portrait(GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY, boolean talking) {
        HideUi.inset(graphics, x, y, PORTRAIT_W, PORTRAIT_H);
        if (minecraft.level == null || !(minecraft.level.getEntity(open.entity()) instanceof LivingEntity speaker)) return;
        int glow = glow(speaker);
        for (int i = 0; i < 12; i++) graphics.fill(x + 3 + i * 2, y + 3 + i * 3, x + PORTRAIT_W - 3 - i * 2, y + PORTRAIT_H - 3 - i * 2, 0x0A000000 | glow);

        EntityRenderState state = minecraft.getEntityRenderDispatcher().getRenderer(speaker).createRenderState(speaker, 1.0F);
        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.nameTag = null;
        float lookX = (float) Math.atan((x + PORTRAIT_W / 2.0F - mouseX) / 120.0F), lookY = (float) Math.atan((y + 30 - mouseY) / 120.0F);
        float nod = talking ? Mth.sin(Util.getMillis() / 90.0F) * 4.0F : 0.0F;
        float tall = speaker.getBbHeight();
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180.0F + 18.0F + lookX * 10.0F;
            living.yRot = lookX * 22.0F - 6.0F;
            living.xRot = -lookY * 15.0F + nod;
            living.boundingBoxWidth /= living.scale;
            living.boundingBoxHeight /= living.scale;
            living.scale = 1.0F;
        }
        // frame from just above the head (a town wizard's hat stands a block higher) down over the shoulders
        float top = tall + (speaker instanceof TownWizard ? 1.1F : speaker instanceof Wizard ? 0.65F : speaker instanceof Tribesperson ? 0.32F : 0.22F);
        float span = Mth.clamp(top * 0.62F, 0.6F, 2.0F);
        graphics.entity(state, (PORTRAIT_H - 6) / span, new Vector3f(0.0F, top - span / 2.0F, 0.0F), new Quaternionf().rotateZ(Mth.PI), null,
                x + 3, y + 3, x + PORTRAIT_W - 3, y + PORTRAIT_H - 3);
    }

    private static int glow(LivingEntity speaker) {
        if (speaker instanceof Wizard) return 0x6080DC;
        if (speaker instanceof CorruptWatcher) return 0x9A40C8;
        if (speaker instanceof StoneWatcher) return 0x50B8B0;
        if (speaker instanceof SpawnSpirit) return 0xD8ECFF;
        if (speaker instanceof Capling || speaker instanceof Tribesperson t && t.role().oak()) return 0x68B850;
        return 0xD89848;
    }

    /** Spoken words go on by themselves, and the pages turn with them. */
    @Override
    public void tick() {
        if (voice == null) return;
        voice.tick();
        if (!hurried && page + 1 < pages() && typed() > pageChars() + 12) {
            page++;
            pageStart = Util.getMillis();
        }
    }

    @Override
    public void removed() {
        if (voice != null) voice.stop();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** One line of the list under the panel: number, icon, words; the one under the mouse or in focus steps out. */
    private final class Answer extends Button {
        private final ItemStack icon;
        private int number, baseX;

        private Answer(Component words, ItemStack icon, OnPress press) {
            super(0, 0, 0, ROW, words, press, DEFAULT_NARRATION);
            this.icon = icon;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
            boolean on = isHoveredOrFocused();
            int x = getX() + (on ? 4 : 0), y = getY();
            HideUi.row(graphics, x, y, getWidth(), ROW, on, true);
            if (number <= 9) graphics.text(font, Integer.toString(number), x + 7, y + 5, HideUi.GOLD);
            graphics.fill(x + 17, y + 4, x + 18, y + 14, HideUi.DARK);
            graphics.pose().pushMatrix();
            graphics.pose().translate(x + 22, y + 3);
            graphics.pose().scale(0.75F);
            graphics.item(icon, 0, 0);
            graphics.pose().popMatrix();
            graphics.enableScissor(x + 38, y, x + getWidth() - 3, y + ROW);
            graphics.text(font, getMessage(), x + 39, y + 5, on ? 0xFFFFFFFF : HideUi.TEXT);
            graphics.disableScissor();
        }
    }
}
