"""Player tribes, the world map and the world age: lang lines for the tribe page (G), its chat messages and the Tab list (clan/Clans.java, client/clan/ClanScreen.java, client/clan/TribeTabList.java), and being downed (clan/Downed.java).
Generator order: ... gen_equipment.py, gen_calendar.py, gen_clans.py, gen_block_items.py, ... gen_registry.py.
Run: python scripts/gen_clans.py"""
import json
from pathlib import Path

A = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical"


def merge(path, obj):
    old = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    old.update(obj)
    path.write_text(json.dumps(old, indent=2) + "\n", encoding="utf-8")


G = "gui.mechanical.clan."
M = "message.mechanical.clan."
LANG = {
    "key.mechanical.tribe": "Tribe",
    "key.mechanical.relations": "Relations",
    "gui.mechanical.relations.title": "Relations",
    "gui.mechanical.relations.count": "%s known",
    "gui.mechanical.relations.none": "You haven't dealt with anyone yet",
    "gui.mechanical.relations.group.factions": "Factions",
    "gui.mechanical.relations.group.towns": "Towns",
    "gui.mechanical.relations.group.tribes": "Tribes",
    "gui.mechanical.relations.faction": "Faction",
    "gui.mechanical.relations.key_hint": "[%s] %s",
    G + "title": "Tribe",
    G + "none": "You belong to no tribe or party",
    G + "name": "Name your tribe:",
    G + "need_pit": "Stand by a Fire Pit no tribe has to found a tribe",
    G + "found": "Found",
    G + "invites": "Invitations:",
    G + "no_invites": "No invitations",
    G + "accept": "Join",
    G + "decline": "Decline",
    G + "header": "%s · %s",
    G + "kick": "Kick out",
    G + "hand_over": "Make leader (you become an Elder)",
    G + "promote": "Promote",
    G + "demote": "Demote",
    G + "propose_leader": "The leader has been away long: call a vote to make this member leader",
    G + "page_up": "Previous page",
    G + "page_down": "Next page",
    G + "pick": "Click to pick another player",
    G + "invite": "Invite",
    G + "yes": "Yes",
    G + "no": "No",
    G + "yes_chosen": "Yes ✔",
    G + "no_chosen": "No ✔",
    G + "vote_move": "Vote: move Fire Pit",
    G + "vote_disband": "Vote: disband",
    G + "claim_pit": "Make this Fire Pit our centre",
    G + "leave": "Leave tribe",
    G + "leader_cant_leave": "Make someone else leader first",
    G + "vote_status": "Vote: %s. Yes %s, no %s of %s, %s days left",
    G + "no_pit": "The tribe has no Fire Pit: the leader picks a new one",
    G + "no_pit_leader": "Stand by a free Fire Pit to make it the tribe's centre",
    G + "no_vote": "No vote under way (2/3 of the tribe decides, 3 days)",
    G + "vote.disband": "disband the tribe",
    G + "vote.move": "move the Fire Pit",
    G + "vote.leader": "make %s leader",
    G + "rank.leader": "Leader",
    G + "rank.elder": "Elder",
    G + "rank.member": "Member",
    G + "rank.newcomer": "Newcomer",
    M + "pit_protected": "This Fire Pit is a tribe's centre: it can't be broken",
    M + "too_close": "Too close to %s's land (to the %s). Tribes' lands may not overlap: find a Fire Pit farther away.",
    M + "dir.n": "north",
    M + "dir.ne": "northeast",
    M + "dir.e": "east",
    M + "dir.se": "southeast",
    M + "dir.s": "south",
    M + "dir.sw": "southwest",
    M + "dir.w": "west",
    M + "dir.nw": "northwest",
    M + "new_centre": "%s made a new Fire Pit the tribe's centre",
    M + "invited": "%s invites you to the tribe %s. Press G to answer",
    M + "invite_sent": "%s invited %s",
    M + "joined": "%s joined %s",
    M + "left": "%s left %s",
    M + "kicked": "%s was sent away from %s",
    M + "rank": "%s is now %s",
    M + "vote_started": "%s calls a vote to %s. Press G to vote",
    M + "vote_passed": "The tribe has decided to %s",
    M + "vote_failed": "The vote to %s failed",
    M + "vote_open": "Your tribe is voting. Press G to vote",
    M + "disbanded": "The tribe %s is no more",
    "message.mechanical.world_age.entered": "The world has entered the %s",
    "message.mechanical.world_age.is": "The world is in the %s",
}
# a party: a tribe without a Fire Pit, started anywhere
LANG.update({
    G + "party": "Start a party",
    G + "party_tip": "Share quests, recipes and the map with friends right away, no Fire Pit needed. A party can become a tribe later",
    G + "party_leave": "Leave party",
    G + "party_hand_over": "Make leader",
    G + "party_name": "Name your tribe, and the whole party is in it:",
    G + "party_need_pit": "Stand by a free Fire Pit to make the party a tribe",
    G + "party_member": "Your leader can make the party a tribe at a Fire Pit",
    M + "party_invited": "%s invites you to %s. Press G to answer",
    M + "party_founded": "%s has made the party a tribe: %s",
})
LANG.update({
    G + "colour": "Tribe colour: %s. Click for the next",
    # the Tab player list (client/clan/TribeTabList.java)
    "gui.mechanical.tab.title": "Players",
    "gui.mechanical.tab.wanderers": "Wanderers",
    "gui.mechanical.tab.online": "%s online",
})
# downed, helped up, waking (clan/Downed.java, client/DownedClient.java)
D = "message.mechanical.downed."
LANG.update({
    "key.mechanical.downed": "Give Up / Revive (downed)",
    "gui.mechanical.downed.title": "You are down",
    "gui.mechanical.downed.help": "A tribe member can help you up",
    "gui.mechanical.downed.helped": "%s is helping you up",
    "gui.mechanical.downed.carried": "%s carries you",
    "gui.mechanical.downed.give_up": "Hold [%s] to give up",
    "gui.mechanical.downed.time": "%s s",
    D + "mate_down": "%s is down! Sneak and hold right-click on them to help them up",
    D + "helping": "Helping %s up [%s]",
    D + "help_interrupted": "The hit made you let go",
    D + "carrying": "You carry %s. Sneak + right-click to put them down; in a safe place hold [%s] to revive them",
    D + "carried": "%s carries you",
    D + "not_safe": "Not safe here: no hostile creature may be near, and you must not have been hurt in the last 10 seconds",
    D + "reviving": "Reviving %s [%s]",
    D + "revived_other": "%s is back on their feet",
    D + "revived": "%s brought you back",
    D + "spirit": "You wake as a spirit: creatures don't see you until you strike or touch something",
    D + "spirit_end": "You feel solid again",
})
# the world map (M: client/map/MapScreen.java)
W = "gui.mechanical.map."
LANG.update({
    "key.mechanical.world_map": "World Map",
    W + "title": "World Map",
    W + "position": "You are at %s, %s",
    W + "centre": "Centre on me",
    W + "legend": "Legend",
    W + "fit": "All tribes",
    W + "zoom": "%s blocks \u00b7 %s\u00d7",
    W + "tribe_villages": "Tribe villages",
    W + "villages": "Villages",
    W + "places": "Places",
    W + "loaded_key": "Kept loaded",
    W + "kept": "kept loaded",
    W + "tribe_village": "tribe village",
    W + "tribe_camp": "tribe camp",
    W + "village": "village",
    W + "unclaimed": "Unclaimed",
    W + "chunks": "%s ch",
    W + "coords": "X %s   Z %s",
    W + "place.ancient_oak": "Ancient Oak",
    W + "place.waystone": "Waystone",
    W + "place.town": "Town",
    W + "places.ancient_oak": "Ancient Oaks",
    W + "places.waystone": "Waystones",
    W + "hint": "Drag to pan  \u00b7  Scroll to zoom  \u00b7  Space finds you  \u00b7  %s or Esc closes",
    W + "north": "N",
    W + "scale": "%s blocks",
    W + "you": "You",
    W + "far": "%s \u00b7 %s blocks",
    W + "drawing": "Unrolling the map...",
    W + "empty": "The parchment is still blank. Walk the land, and it will be drawn here.",
    W + "overworld_only": "This map only shows the Overworld.",
})
for age in ("stone", "bronze", "iron", "steam", "electric"):
    LANG[G + "age." + age] = age.capitalize() + " Age"
    LANG["gui.mechanical.tab.age." + age] = age.capitalize()
merge(A / "lang/en_us.json", LANG)
print("clans ok")
