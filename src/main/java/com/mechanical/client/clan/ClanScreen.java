package com.mechanical.client.clan;

import java.util.UUID;

import com.mechanical.clan.ClanNetwork;
import com.mechanical.clan.ClanNetwork.Entry;
import com.mechanical.clan.ClanNetwork.Row;
import com.mechanical.clan.ClanNetwork.View;
import com.mechanical.clan.Clans;
import com.mechanical.client.ui.HideUi;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * The tribe page (G; your standing with the NPC peoples is the Relations screen, J). Without a tribe: found one by a free Fire Pit, or answer invitations. In a tribe: the members with
 * their rank and buttons for what your rank allows, inviting, the running vote or starting one, leaving. A party (started anywhere)
 * has the same page without ranks and votes; there an invitation, or founding a tribe by a Fire Pit, takes the vote's place. Every button
 * sends a {@link ClanNetwork.Action}; the server checks it and sends back a fresh {@link View}, which rebuilds the page.
 */
public class ClanScreen extends Screen {
    private static final int W = 320, PAD = 10, ROW = 20, ROWS = 7, BTN = 20;
    private static final int BORDER = HideUi.EDGE, TITLE = HideUi.NAME, TEXT = HideUi.TEXT, DIM = HideUi.DIM, ONLINE = HideUi.GOOD;
    private View view;
    private int top, panelH, page, invitePick;
    private String typedName = "";
    private EditBox nameBox;

    public ClanScreen(View view) {
        super(Component.translatable("gui.mechanical.clan.title"));
        this.view = view;
    }

    void update(View view) {
        this.view = view;
        rebuildWidgets();
    }

    private void send(int action, UUID target, String text) {
        ClientPacketDistributor.sendToServer(new ClanNetwork.Action(action, target, text));
    }

    private void send(int action, UUID target) {
        send(action, target, "");
    }

    private Button button(String key, int x, int y, int w, Button.OnPress press) {
        Button b = Button.builder(Component.translatable(key), press).bounds(x, y, w, BTN).build();
        addRenderableWidget(b);
        return b;
    }

    /** A small one-symbol button with a tooltip. */
    private void icon(String symbol, String tip, int x, int y, Button.OnPress press) {
        addRenderableWidget(Button.builder(Component.literal(symbol), press).bounds(x, y, BTN, BTN)
                .tooltip(Tooltip.create(Component.translatable(tip))).build());
    }

    @Override
    protected void init() {
        panelH = view.inClan() ? PAD + 14 + ROWS * ROW + 4 + BTN + 4 + 12 + BTN + 4 + BTN + PAD : PAD + 14 + 24 + BTN + 8 + Math.max(1, view.invites().size()) * ROW + 12 + BTN + 4 + PAD;
        top = (this.height - panelH) / 2;
        int left = (width - W) / 2, x = left + PAD, inner = W - 2 * PAD;
        if (!view.inClan()) {
            int y = top + PAD + 14 + 12;
            if (view.canPit()) foundRow(x, y, inner);
            y += BTN + 8 + 12;
            for (Entry invite : view.invites()) {
                answerRow(invite, x, y, inner);
                y += ROW;
            }
            button("gui.mechanical.clan.party", x, top + panelH - PAD - BTN, inner, b -> send(ClanNetwork.PARTY, ClanNetwork.NONE))
                    .setTooltip(Tooltip.create(Component.translatable("gui.mechanical.clan.party_tip")));
            return;
        }
        boolean leader = view.myRank() == Clans.LEADER, elder = view.myRank() == Clans.ELDER;
        // the tribe's colour (its pennant on the Tab list): the leader clicks through the 16 dye colours
        if (leader) addRenderableWidget(Button.builder(Component.empty(), b -> send(ClanNetwork.COLOUR, ClanNetwork.NONE, String.valueOf((view.colour() + 1) % 16)))
                .bounds(x + inner - 16, top + 3, 16, 16).tooltip(Tooltip.create(Component.translatable("gui.mechanical.clan.colour", colourName()))).build());
        int pages = Math.max(1, (view.members().size() + ROWS - 1) / ROWS);
        page = Math.min(page, pages - 1);
        int y = top + PAD + 14;
        for (int i = page * ROWS; i < Math.min(view.members().size(), (page + 1) * ROWS); i++) {
            Row r = view.members().get(i);
            int bx = x + inner - BTN;
            if (leader && r.rank() != Clans.LEADER) {
                icon("✕", "gui.mechanical.clan.kick", bx, y, b -> send(ClanNetwork.KICK, r.id()));
                bx -= BTN + 2;
                icon("★", view.party() ? "gui.mechanical.clan.party_hand_over" : "gui.mechanical.clan.hand_over", bx, y, b -> send(ClanNetwork.HAND_OVER, r.id()));
                bx -= BTN + 2;
                if (!view.party() && r.rank() != Clans.NEWCOMER) icon("-", "gui.mechanical.clan.demote", bx, y, b -> send(ClanNetwork.DEMOTE, r.id()));
                bx -= BTN + 2;
                if (!view.party() && r.rank() != Clans.ELDER) icon("+", "gui.mechanical.clan.promote", bx, y, b -> send(ClanNetwork.PROMOTE, r.id()));
            } else if (elder && r.rank() == Clans.NEWCOMER) {
                icon("✕", "gui.mechanical.clan.kick", bx, y, b -> send(ClanNetwork.KICK, r.id()));
            }
            if (view.canLeaderVote() && view.voteKind() < 0 && r.rank() != Clans.LEADER)
                icon("⚑", "gui.mechanical.clan.propose_leader", x + inner - 5 * (BTN + 2) + 2, y, b -> send(ClanNetwork.VOTE_LEADER, r.id()));
            y += ROW;
        }
        if (pages > 1) {
            icon("▲", "gui.mechanical.clan.page_up", left - BTN - 2, top + PAD + 14, b -> { page = Math.max(0, page - 1); rebuildWidgets(); });
            icon("▼", "gui.mechanical.clan.page_down", left - BTN - 2, top + PAD + 14 + BTN + 2, b -> { page = Math.min(pages - 1, page + 1); rebuildWidgets(); });
        }
        y = top + PAD + 14 + ROWS * ROW + 4;
        // invite: pick an online player without a tribe, then invite (the server lists none if you may not)
        if (!view.invitable().isEmpty()) {
            invitePick = Math.floorMod(invitePick, view.invitable().size());
            Entry pick = view.invitable().get(invitePick);
            addRenderableWidget(Button.builder(Component.literal(pick.name()), b -> { invitePick++; rebuildWidgets(); })
                    .bounds(x, y, inner - 84, BTN).tooltip(Tooltip.create(Component.translatable("gui.mechanical.clan.pick"))).build());
            button("gui.mechanical.clan.invite", x + inner - 80, y, 80, b -> send(ClanNetwork.INVITE, pick.id()));
        }
        y += BTN + 4 + 12;
        if (view.party()) {
            if (!view.invites().isEmpty()) answerRow(view.invites().getFirst(), x, y, inner);
            else if (view.canPit()) foundRow(x, y, inner);
        } else if (view.voteKind() >= 0) {
            boolean mayVote = !(view.voteKind() == Clans.VOTE_LEADER && leader);
            if (mayVote) {
                button(view.myBallot() == 1 ? "gui.mechanical.clan.yes_chosen" : "gui.mechanical.clan.yes", x, y, inner / 2 - 2, b -> send(ClanNetwork.YES, ClanNetwork.NONE));
                button(view.myBallot() == 0 ? "gui.mechanical.clan.no_chosen" : "gui.mechanical.clan.no", x + inner / 2 + 2, y, inner / 2 - 2, b -> send(ClanNetwork.NO, ClanNetwork.NONE));
            }
        } else {
            if (view.hasPit()) button("gui.mechanical.clan.vote_move", x, y, inner / 2 - 2, b -> send(ClanNetwork.VOTE_MOVE, ClanNetwork.NONE));
            button("gui.mechanical.clan.vote_disband", x + inner / 2 + 2, y, inner / 2 - 2, b -> send(ClanNetwork.VOTE_DISBAND, ClanNetwork.NONE));
        }
        y += BTN + 4;
        if (view.canPit() && !view.party()) button("gui.mechanical.clan.claim_pit", x, y, inner / 2 - 2, b -> send(ClanNetwork.CLAIM_PIT, ClanNetwork.NONE));
        Button leave = button(view.party() ? "gui.mechanical.clan.party_leave" : "gui.mechanical.clan.leave", x + inner / 2 + 2, y, inner / 2 - 2, b -> send(ClanNetwork.LEAVE, ClanNetwork.NONE));
        if (leader && !view.party()) {
            leave.active = false;
            leave.setTooltip(Tooltip.create(Component.translatable("gui.mechanical.clan.leader_cant_leave")));
        }
    }

    /** Name the tribe and found it at the Fire Pit you stand by. */
    private void foundRow(int x, int y, int inner) {
        nameBox = new EditBox(font, x, y, inner - 84, BTN, Component.translatable("gui.mechanical.clan.name"));
        nameBox.setMaxLength(Clans.NAME_MAX);
        nameBox.setValue(typedName);
        nameBox.setResponder(s -> typedName = s);
        addRenderableWidget(nameBox);
        button("gui.mechanical.clan.found", x + inner - 80, y, 80, b -> send(ClanNetwork.FOUND, ClanNetwork.NONE, typedName));
    }

    private void answerRow(Entry invite, int x, int y, int inner) {
        button("gui.mechanical.clan.accept", x + inner - 124, y, 60, b -> send(ClanNetwork.ACCEPT, invite.id()));
        button("gui.mechanical.clan.decline", x + inner - 60, y, 60, b -> send(ClanNetwork.DECLINE, invite.id()));
    }

    private Component colourName() {
        return Component.translatable("color.minecraft." + net.minecraft.world.item.DyeColor.byId(view.colour()).getName());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        int left = (width - W) / 2;
        HideUi.panel(graphics, left, top, W, panelH);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        int left = (width - W) / 2, x = left + PAD, inner = W - 2 * PAD;
        if (!view.inClan()) {
            graphics.text(font, Component.translatable("gui.mechanical.clan.none"), x, top + PAD, TITLE);
            graphics.text(font, Component.translatable(view.canPit() ? "gui.mechanical.clan.name" : "gui.mechanical.clan.need_pit"), x, top + PAD + 14, TEXT);
            int y = top + PAD + 14 + 12 + BTN + 8;
            graphics.text(font, Component.translatable(view.invites().isEmpty() ? "gui.mechanical.clan.no_invites" : "gui.mechanical.clan.invites"), x, y, TEXT);
            y += 12;
            for (Entry invite : view.invites()) {
                graphics.text(font, Component.literal(invite.name()), x, y + 6, TITLE);
                y += ROW;
            }
        } else {
            graphics.text(font, Component.translatable("gui.mechanical.clan.header", view.name(),
                    Component.translatable("gui.mechanical.clan.age." + Clans.AGES[view.age()])), x, top + PAD, TITLE);
            int y = top + PAD + 14;
            for (int i = page * ROWS; i < Math.min(view.members().size(), (page + 1) * ROWS); i++) {
                Row r = view.members().get(i);
                graphics.text(font, Component.literal(r.name()), x, y + 6, r.online() ? ONLINE : DIM);
                graphics.text(font, Component.translatable("gui.mechanical.clan.rank." + Clans.RANKS[r.rank()]), x + 110, y + 6, TEXT);
                y += ROW;
            }
            y = top + PAD + 14 + ROWS * ROW + 4 + BTN + 4;
            Component status;
            if (view.party()) {
                boolean invited = !view.invites().isEmpty();
                status = Component.translatable(invited ? "gui.mechanical.clan.invites" : view.canPit() ? "gui.mechanical.clan.party_name"
                        : view.myRank() == Clans.LEADER ? "gui.mechanical.clan.party_need_pit" : "gui.mechanical.clan.party_member");
                if (invited) graphics.text(font, Component.literal(view.invites().getFirst().name()), x, y + 12 + 6, TITLE);
            } else if (view.voteKind() >= 0) {
                status = Component.translatable("gui.mechanical.clan.vote_status",
                        Component.translatable("gui.mechanical.clan.vote." + Clans.VOTES[view.voteKind()], view.voteWho()),
                        view.yes(), view.no(), view.voters(), view.daysLeft());
            } else if (!view.hasPit()) {
                status = Component.translatable(view.myRank() == Clans.LEADER ? "gui.mechanical.clan.no_pit_leader" : "gui.mechanical.clan.no_pit");
            } else {
                status = Component.translatable("gui.mechanical.clan.no_vote");
            }
            graphics.text(font, status, x, y, TEXT);
        }
        super.extractRenderState(graphics, mouseX, mouseY, a);
        RelationsScreen.keyHint(graphics, font, ClanClient.RELATIONS, "gui.mechanical.relations.title", left + W, top + panelH + 3);
        if (view.inClan()) TribeTabList.pennant(graphics, x + inner - 12, top + 5, TribeTabList.dye(view.colour()));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
