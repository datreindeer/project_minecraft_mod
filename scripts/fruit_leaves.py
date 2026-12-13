"""Fruit tree leaf textures (imported by gen_wood_textures.py): each species has its own leaf shape and clumping, four
texture variants per stage (leaves, blossom, unripe, ripe) that gen_trees.py mixes over the faces of the block, and big
fruit clusters. A variant keeps its clusters in the same spots through the stages, so the fruit grows where the flowers
were. Fruit and flowers stay inside the tile (never cut at a block edge); only leaves wrap round it."""
import random
from PIL import Image

VARIANTS = 4

# ------------------------------------------------------------------ leaf shapes: 3 lit edge, 2 blade, 1 midrib/shade
SHAPES = {
    "cherry": [["32..", "3221", ".221", "..21", "...1"], ["..23", ".223", ".221", "21..", "1..."], [".3.", "321", "321", ".21", ".1."]],
    "apple": [[".33.", "3221", "2211", ".11."], ["33.", "221", ".1."], [".3.", "321", "221", ".1."]],
    "pear": [[".3.", "321", "221", ".1."], ["33.", "211", ".1."], [".33", "321", "21."]],
    "plum": [[".3.", "321", ".1."], ["32.", ".21"], [".32", "21."]],
    "bird_cherry": [[".3.", "321", "321", "221", ".1."], ["3.", "31", "21", ".1"]],
    "peach": [["3...", "32..", ".21.", "..21", "...1"], ["...3", "..32", ".21.", "21..", "1..."], ["3.", "3.", "2.", "21", ".1", ".1"]],
    "apricot": [[".33.", "3221", "3211", ".21.", "..1."], [".33.", "3221", ".21."]],
    "mulberry": [["33.33", "32221", "32211", ".211.", "..1.."], [".3.3.", "32221", ".211.", "..1.."]],
    "quince": [[".333.", "33221", "32211", ".211."], [".33.", "3321", "2211", ".11."]],
    "medlar": [["3...", "33..", "322.", ".221", "..11", "...1"], ["..33", ".322", "322.", "21..", "1..."]],
    "pomegranate": [["32", "21", ".1"], ["3.", "21", "1."], ["32.", ".21"]],
    "lemon": [[".3.", "332", "321", "21.", "1.."], ["3..", "32.", ".21", "..1"]],
    "orange": [[".33.", "3321", "3221", ".21.", "..1."], [".3.", "321", "211", ".1."]],
    "clementine": [["32", "31", "1."], [".3.", "321", ".1."]],
    "olive": [["3...", ".2..", "..2.", "...1"], ["...3", "..2.", ".2..", "1..."], ["3.", "2.", "2.", "1."], ["32..", "..21"]],
    "almond": [["3..", "32.", ".21", "..1"], ["..3", ".32", "21.", "1.."], ["3.", "32", "21", ".1"]],
    "pinnate": [["33.33.33", "22122122", "...1...."], ["33.33", "22122", "33.33", "22122", "..1.."],
                ["33..", "22..", "3313", "2212", "..33", "..22"]],
    "small_pinnate": [["3.3.3.", "212121", "3.3.3."], ["3.3.", "2121", ".3.3", "..21"], [".3.3", "3121", "212.", "1..."]],
    "chestnut": [["3.....3", ".32.32.", "..212..", "3221223", "..2.2..", ".2...2.", "3.....3"],
                 ["..3..", "3.2.3", ".212.", "..1..", ".2.2.", "3...3"]],
}

# ------------------------------------------------------------------ species
# tones: 5 greens dark -> light (muted, close to vanilla's tinted leaves). holes: see-through part of the under-leaf layer.
# clumps: (number, leaves per clump, spread). bloom: which flower, per variant how many sprays, and how much leaf is left.
def sp(tones, shape, clumps, holes, fruit, flower, sprays, leafy=1.0, n=(2, 2, 1, 1)):
    return dict(tones=tones, shape=shape, clumps=clumps, holes=holes, fruit=fruit, flower=flower, sprays=sprays, leafy=leafy, n=n)


SPECIES = {
    "sweet_cherry": sp([(36, 62, 30), (50, 82, 36), (66, 104, 42), (86, 126, 50), (114, 150, 64)], "cherry", (6, 4, 4), 0.34,
                       "cherry", "white", 7, 0.45),
    "apple": sp([(42, 62, 30), (58, 82, 36), (76, 104, 44), (98, 126, 54), (128, 150, 72)], "apple", (7, 3, 3), 0.30,
                "apple", "pink_white", 5, 0.8),
    "wild_apple": sp([(48, 60, 34), (64, 80, 42), (82, 100, 50), (102, 120, 60), (130, 144, 78)], "apple", (8, 2, 4), 0.38,
                     "crab", "pink_white", 5, 0.75),
    "pear": sp([(28, 54, 32), (40, 72, 38), (54, 92, 44), (74, 114, 52), (112, 146, 72)], "pear", (8, 4, 3), 0.28,
               "pear", "white_red", 7, 0.55),
    "plum": sp([(44, 68, 32), (60, 88, 38), (78, 108, 44), (98, 128, 52), (126, 150, 66)], "plum", (9, 4, 3), 0.32,
               "plum", "white_small", 9, 0.35),
    "bird_cherry": sp([(30, 56, 30), (42, 74, 36), (58, 94, 42), (76, 114, 50), (102, 136, 62)], "bird_cherry", (7, 3, 3), 0.30,
                      "raceme", "raceme", 4, 0.8),
    "peach": sp([(52, 70, 30), (70, 94, 36), (92, 118, 44), (118, 140, 54), (148, 164, 70)], "peach", (6, 4, 4), 0.38,
                "peach", "pink", 8, 0.25, n=(2, 1, 1, 1)),
    "apricot": sp([(46, 68, 32), (62, 90, 38), (82, 112, 46), (106, 134, 56), (136, 158, 74)], "apricot", (6, 3, 3), 0.34,
                  "apricot", "blush", 8, 0.3),
    "mulberry": sp([(32, 56, 26), (46, 76, 32), (62, 98, 38), (84, 120, 46), (112, 146, 60)], "mulberry", (6, 3, 3), 0.22,
                   "mulberry", "catkin_green", 7, 0.9, n=(3, 2, 2, 1)),
    "quince": sp([(56, 68, 42), (74, 90, 52), (94, 110, 62), (116, 130, 74), (146, 156, 96)], "quince", (7, 3, 3), 0.28,
                 "quince", "big_pink", 3, 0.95, n=(2, 1, 1, 0)),
    "medlar": sp([(44, 60, 28), (60, 80, 34), (78, 100, 42), (100, 120, 50), (128, 142, 64)], "medlar", (7, 3, 3), 0.34,
                 "medlar", "big_white", 3, 0.95, n=(2, 1, 1, 1)),
    "pomegranate": sp([(34, 62, 28), (48, 84, 32), (66, 106, 38), (90, 128, 44), (124, 154, 58)], "pomegranate", (13, 4, 3), 0.30,
                      "pomegranate", "scarlet", 4, 1.0, n=(1, 1, 1, 0)),
    "lemon": sp([(34, 62, 30), (48, 82, 36), (64, 104, 42), (86, 126, 48), (120, 154, 66)], "lemon", (7, 3, 3), 0.32,
                "lemon", "citrus", 5, 0.9),
    "bitter_orange": sp([(20, 42, 26), (28, 58, 32), (40, 76, 38), (56, 96, 46), (90, 128, 62)], "orange", (8, 3, 3), 0.24,
                        "orange", "citrus", 5, 0.9),
    "clementine": sp([(16, 38, 26), (24, 52, 32), (34, 68, 38), (48, 86, 46), (74, 112, 60)], "clementine", (12, 5, 3), 0.20,
                     "clementine", "citrus_small", 6, 0.9, n=(2, 2, 1, 1)),
    "olive": sp([(46, 62, 42), (62, 82, 56), (82, 104, 72), (108, 130, 96), (158, 176, 138)], "olive", (9, 4, 3), 0.36,
                "olive", "panicle", 6, 0.9, n=(3, 2, 2, 1)),
    "walnut": sp([(40, 62, 28), (56, 84, 32), (74, 106, 38), (96, 128, 46), (128, 152, 62)], "pinnate", (5, 2, 4), 0.34,
                 "walnut", "catkin_olive", 5, 0.9, n=(2, 1, 1, 0)),
    "almond": sp([(48, 66, 34), (64, 88, 42), (82, 110, 50), (104, 132, 58), (134, 156, 74)], "almond", (8, 4, 4), 0.40,
                 "almond", "pale_pink", 9, 0.12),
    "chestnut": sp([(34, 58, 24), (48, 78, 28), (66, 100, 34), (90, 122, 42), (124, 148, 56)], "chestnut", (6, 2, 4), 0.28,
                   "burr", "catkin_cream", 6, 0.95, n=(1, 1, 1, 0)),
    "rowan": sp([(38, 62, 30), (52, 82, 36), (68, 102, 44), (90, 124, 52), (120, 148, 66)], "small_pinnate", (7, 3, 4), 0.40,
                "rowan", "corymb", 3, 0.9, n=(1, 1, 1, 0)),
}

# ------------------------------------------------------------------ fruit: H shine, L lit, M body, S shade, s stalk, c crown
# name -> (ripe/unripe sprite of ONE cluster or fruit, smaller unripe sprite)
FRUIT = {
    "cherry": (["...ss...", "..s..s..", ".s...s..", ".LM..s..", "LHMS.LM.", "MMMSLHMS", ".SS.MMMS", ".....SS."],
               ["...s...", "..s.s..", ".s..s..", "LHM.s..", "MMS.LHM", ".S..MMS", ".....S."]),
    "apple": ([".ss..", ".sLM.", "LHMMS", "LMMMS", ".MSS."], [".s.", "LHM", "MMS"]),
    "crab": (["..s...s.", ".s.s.s..", "LM..LM..", "MS.LHMS.", "...MMSS.", "....SS.."], [".s.s", "LM.s", "MSLM", "..MS"]),
    "pear": (["..s..", ".sL..", ".LMS.", "LHMMS", "LMMMS", ".MSS."], ["..s", ".LM", "LHS", "MMS"]),
    "plum": (["..s...", ".LMs..", "LHMS.s", "LMMSLM", "MMSSHM", ".SS.MS", "....S."], [".s.s", "LM.s", "MSLM", "..MS"]),
    "raceme": (["ss..", ".sLM", ".sMS", "LMs.", "MSsL", ".LMS", ".MS.", "LM..", "S..."],
               [".s..", ".sL.", ".Ms.", "L.s.", "..sM", ".L..", "..M."]),
    "peach": ([".ss..", ".LsL.", "LHMMb", "LMMbb", "MMbbS", ".SSS."], [".s.", "LHM", "LMS", ".S."]),
    "apricot": (["..s....", ".LMs...", "LHMbs..", "MMbS.LM", ".SS.LHMb", "....MMbS", ".....SS."],
                [".s.s", "LM.s", "MSLM", "..MS"]),
    "mulberry": ([".s.", ".s.", "HM.", "MSM", "SHS", "MSM", ".S."], [".s.", "LM", "ML", "LM"]),
    "quince": (["...s..", ".LLsM.", "LHLMMS", "LLMMMS", "LMMMSS", "MMMSS.", ".SS.S."], [".s..", "LHMS", "LMMS", ".SS."]),
    "medlar": ([".s..", "LHMS", "LMMS", "MSSS", "c.c."], [".s.", "LHM", "MMS", "c.c"]),
    "pomegranate": (["..s..", ".LMM.", "LHMMS", "LMMMS", "MMMSS", ".SSS.", ".c.c."], [".s.", "LHM", "MMS", "c.c"]),
    "lemon": (["..s..", ".LM..", "LHMS.", "LHMMS", "LMMMS", ".MMS.", "..S.."], [".s.", "LM.", "HMS", "MMS", ".S."]),
    "orange": ([".ss..", ".LMM.", "LHMMS", "LMMMS", "MMMSS", ".SSS."], [".s.", "LHM", "MMS", ".S."]),
    "clementine": (["..s....", ".LMM...", "LHMMS..", "MMMSSLM", ".SSSLHMS", "....MMSS", ".....SS."], [".s..", "LM..", "MSLM", "..MS"]),
    "olive": (["..ss...", ".s..s..", "HL..sHL", "LM...LM", "MS.HLMS", "...LM..", "...MS.."],
              [".ss..", "s..s.", "HL.HL", "LM.LM", "MS.MS"]),
    "walnut": (["..s....", ".LM.s..", "LHMS...", "MMMSLM.", ".SS.HMS", "....MMS", ".....S."], [".s..", "LM.s", "MSLM", "..MS"]),
    "almond": ([".ss...", "LH.s..", "HMM.s.", "LMMSLH", ".MS.HM", "....MS"], [".s.", "LH.", "MMS", ".MS"]),
    "burr": (["c.c.c..", ".LMMc..", "cHnnMc.", ".MnnS..", "cMMSSc.", ".c.c..."], ["c.c.", ".LMc", "cMS.", ".c.c"]),
    "rowan": (["...sss...", "..s.s.s..", ".LMsLMsLM", "LMSHMSLHM", ".LMMSLMS.", "..MSLHMS.", "....MS..."],
              ["..sss..", ".s.s.s.", "LM.LM.L", ".LM.LM.", "..L.M.."]),
}

# fruit colours: ripe (H L M S + b blush / n nut / c crown) and unripe, both muted
COLOURS = {
    "cherry": (dict(H=(232, 130, 122), L=(190, 44, 44), M=(152, 24, 34), S=(96, 12, 26)),
               dict(H=(224, 214, 130), L=(196, 184, 84), M=(170, 160, 66), S=(122, 118, 46))),
    "apple": (dict(H=(238, 176, 140), L=(196, 66, 46), M=(166, 40, 34), S=(110, 24, 24)),
              dict(H=(214, 228, 140), L=(164, 190, 78), M=(140, 168, 64), S=(98, 124, 44))),
    "crab": (dict(H=(240, 214, 130), L=(212, 138, 56), M=(182, 80, 40), S=(124, 46, 30)),
             dict(H=(204, 218, 128), L=(160, 180, 74), M=(134, 156, 60), S=(94, 114, 44))),
    "pear": (dict(H=(242, 230, 150), L=(214, 190, 80), M=(188, 156, 60), S=(132, 102, 42)),
             dict(H=(196, 214, 130), L=(152, 178, 76), M=(128, 156, 62), S=(88, 114, 44))),
    "plum": (dict(H=(176, 170, 204), L=(114, 94, 148), M=(84, 62, 118), S=(52, 36, 78)),
             dict(H=(212, 224, 150), L=(170, 190, 90), M=(146, 168, 74), S=(102, 122, 50))),
    "raceme": (dict(H=(204, 176, 204), L=(112, 58, 90), M=(68, 32, 62), S=(34, 16, 34)),
               dict(H=(206, 120, 80), L=(176, 196, 90), M=(150, 172, 70), S=(104, 124, 46))),
    "peach": (dict(H=(244, 206, 150), L=(232, 166, 90), M=(218, 130, 74), S=(164, 82, 54), b=(188, 76, 66)),
              dict(H=(208, 220, 160), L=(168, 186, 108), M=(146, 166, 90), S=(106, 126, 64), b=(168, 140, 86))),
    "apricot": (dict(H=(248, 212, 130), L=(232, 160, 60), M=(212, 128, 44), S=(160, 86, 32), b=(190, 82, 46)),
                dict(H=(206, 222, 138), L=(160, 186, 80), M=(138, 164, 66), S=(100, 122, 46), b=(160, 150, 60))),
    "mulberry": (dict(H=(206, 120, 144), L=(134, 36, 66), M=(80, 22, 56), S=(42, 10, 36)),
                 dict(H=(232, 156, 130), L=(196, 78, 66), M=(164, 48, 48), S=(112, 30, 34))),
    "quince": (dict(H=(248, 232, 140), L=(228, 196, 62), M=(202, 164, 44), S=(146, 112, 32)),
               dict(H=(206, 214, 160), L=(170, 184, 112), M=(150, 166, 94), S=(110, 126, 68))),
    "medlar": (dict(H=(232, 186, 130), L=(196, 128, 72), M=(166, 98, 52), S=(110, 62, 34), c=(84, 52, 30)),
               dict(H=(188, 192, 124), L=(150, 156, 86), M=(128, 136, 70), S=(92, 102, 50), c=(96, 92, 46))),
    "pomegranate": (dict(H=(232, 150, 124), L=(188, 62, 52), M=(160, 34, 42), S=(108, 18, 30), c=(140, 56, 40)),
                    dict(H=(228, 206, 120), L=(204, 156, 70), M=(180, 128, 58), S=(130, 88, 42), c=(150, 90, 40))),
    "lemon": (dict(H=(252, 246, 180), L=(240, 220, 72), M=(220, 192, 44), S=(166, 138, 28)),
              dict(H=(192, 214, 112), L=(138, 172, 62), M=(116, 150, 50), S=(80, 112, 36))),
    "orange": (dict(H=(250, 204, 118), L=(232, 138, 40), M=(208, 108, 24), S=(152, 70, 18)),
               dict(H=(164, 196, 100), L=(108, 148, 54), M=(88, 126, 44), S=(58, 90, 32))),
    "clementine": (dict(H=(252, 190, 106), L=(236, 116, 32), M=(212, 88, 20), S=(152, 56, 14)),
                   dict(H=(172, 200, 96), L=(118, 154, 52), M=(96, 132, 42), S=(64, 94, 30))),
    "olive": (dict(H=(190, 164, 190), L=(104, 68, 96), M=(68, 40, 66), S=(38, 22, 40)),
              dict(H=(226, 232, 140), L=(182, 190, 76), M=(154, 166, 58), S=(108, 120, 40))),
    "walnut": (dict(H=(224, 194, 130), L=(178, 140, 80), M=(142, 106, 58), S=(86, 62, 34)),
               dict(H=(198, 214, 122), L=(150, 176, 72), M=(124, 152, 58), S=(84, 108, 40))),
    "almond": (dict(H=(214, 198, 160), L=(180, 160, 118), M=(152, 130, 92), S=(104, 86, 60)),
               dict(H=(202, 218, 170), L=(162, 186, 128), M=(138, 164, 108), S=(98, 124, 76))),
    "burr": (dict(H=(208, 148, 90), L=(176, 148, 76), M=(146, 118, 58), S=(100, 78, 38), c=(196, 172, 100), n=(112, 58, 30)),
             dict(H=(196, 220, 124), L=(156, 188, 78), M=(130, 164, 62), S=(92, 122, 44), c=(176, 204, 98), n=(130, 164, 62))),
    "rowan": (dict(H=(248, 170, 100), L=(222, 96, 36), M=(192, 60, 28), S=(132, 34, 20)),
              dict(H=(226, 210, 112), L=(204, 166, 66), M=(178, 138, 52), S=(126, 98, 38))),
}

# ------------------------------------------------------------------ flowers: W petal, P shaded petal, y heart, s stalk
_W, _Y = (242, 242, 232), (214, 190, 88)
_STAR = [".W.W.", "WWyWW", ".PyP.", ".W.P."]
_SMALL = [".W.", "WyP", ".P."]
_TINY = ["WW", "yP"]
FLOWERS = {
    "white": ([_STAR, _SMALL, _SMALL], dict(W=(244, 244, 236), P=(206, 212, 200), y=_Y)),
    "white_red": ([_STAR, _SMALL], dict(W=(242, 240, 232), P=(204, 208, 196), y=(150, 66, 74))),
    "white_small": ([_SMALL, _TINY, _SMALL], dict(W=(234, 236, 222), P=(196, 204, 184), y=_Y)),
    "pink_white": ([_STAR, _SMALL], dict(W=(246, 232, 232), P=(214, 140, 160), y=_Y)),
    "pink": ([_STAR, _SMALL, _TINY], dict(W=(234, 160, 184), P=(198, 100, 134), y=(132, 40, 72))),
    "blush": ([_STAR, _SMALL, _TINY], dict(W=(246, 226, 226), P=(220, 164, 170), y=(178, 78, 88))),
    "pale_pink": ([_STAR, _SMALL, _STAR], dict(W=(246, 220, 228), P=(218, 160, 182), y=(170, 72, 104))),
    "big_white": ([[".WW.WW.", "WWWyWWW", ".WyyyW.", "WWPyPWW", ".PP.PP."], _SMALL, ["..WW.", ".WyWW", "PPyW.", ".PP.."], _TINY], dict(W=_W, P=(200, 204, 188), y=_Y)),
    "big_pink": ([[".WW.WW.", "WWWyWWW", ".PyyyP.", "WWPyPWW", ".PP.PP."], _SMALL, ["..WW.", ".WyWW", "PPyW.", ".PP.."], _TINY], dict(W=(242, 210, 214), P=(214, 156, 170), y=_Y)),
    "citrus": ([[".W.", "WyW", ".P."], [".W.W.", ".WyP.", "..P.."]], dict(W=(244, 244, 234), P=(206, 208, 190), y=(220, 182, 70))),
    "citrus_small": ([[".W.", "WyP"], _TINY], dict(W=(240, 240, 228), P=(196, 200, 180), y=(220, 182, 70))),
    "scarlet": ([["W.W", "WWP", ".Py", ".y."], ["WW", "PP", "y."]], dict(W=(224, 82, 44), P=(174, 42, 30), y=(214, 140, 50))),
    "raceme": ([["s..", "WP.", ".WW", "WP.", ".WP", "WW.", ".P."]], dict(W=(238, 240, 228), P=(196, 206, 182), s=(110, 120, 60))),
    "corymb": ([[".WPW.WP..", "WyWWPWWyW", "PWWyWWyWP", ".PWWPWWP.", "..PPsPP..", "....s...."]],
               dict(W=(232, 228, 202), P=(194, 190, 158), y=(166, 150, 90), s=(110, 120, 60))),
    "panicle": ([["W.W", ".yW", "WsP", ".sW"], ["W.", ".W", "P."]], dict(W=(224, 222, 184), P=(184, 184, 146), y=_Y, s=(122, 134, 90))),
    "catkin_green": ([["W.", "PW", "WP", "P."], [".W", "WP", "PW"]], dict(W=(190, 204, 116), P=(146, 166, 82))),
    "catkin_olive": ([["s.", "W.", "PW", "WP", "PW", "WP", ".P"]], dict(W=(196, 184, 100), P=(146, 138, 68), s=(120, 110, 60))),
    "catkin_cream": ([["W.....", "PW....", ".PW..W", "..WP.P", "...W.W", "....P."], ["..W", ".WP", ".P.", "WP.", "P.."]],
                     dict(W=(232, 222, 158), P=(190, 178, 112))),
}
STALK = (88, 68, 46)


# ------------------------------------------------------------------ the far orchard: fig to pawpaw
SHAPES.update({
    "fig": [["..3....", "3.32.3.", "3232233", ".22122.", "3221223", "2..1..2", "...1..."],  # five-fingered hands
            [".3.3.", "32323", "22122", ".212.", "..1.."]],
    "sour_cherry": [[".3.", "321", ".21"], ["32.", ".21"], [".23", "21."]],                # small, stiff, dense
    "persimmon": [[".33..", "33221", "32122", ".2111", "...1."], [".333.", "32221", ".211."]],  # broad glossy ovals
    "damson": [[".3.", "321", "221", ".1."], ["33", "21", ".1"]],
    "mango": [["3.....", "33....", ".32...", "..221.", "...211", "....11"], [".....3", "....32", "..322.", ".221..", "21....", "1....."],
              ["3.", "32", "32", "21", "21", ".1", ".1"]],                                 # long hanging blades
    "pistachio": [[".33...33.", "3221.3221", ".11.1.11.", "...332...", "..32211..", "...111..."],
                  [".33.33.", "3211221", "...1...", "..321..", "...1..."]],                  # leathery leaflets in threes and fives
    "avocado": [["...33", "..322", ".3221", "3221.", ".11.."], ["3...", "332.", "3221", ".221", "..11"], [".3.", "332", "321", "221", ".1."]],
    "lime": [[".3.", "331", "221", ".1."], ["33", "31", "1."], [".3.", "312", ".1."]],
    "carob": [[".33..33.", "32213221", ".11..11.", "...11...", ".33..33.", "32213221", ".11..11."],
              [".33..33.", "32213221", ".11111..", "...33...", "..3221..", "...11..."]],     # paired round leaflets
    "cornel": [[".3.", "331", "212", "321", ".1."], ["..3", ".31", "21.", "1.."], ["3..", "13.", ".12", "..1"]],  # arched veins
    "pawpaw": [["..1..", ".212.", ".313.", "32123", "32123", "33133", ".333."], ["1....", "21...", ".212.", ".3213", "..313", "...33"],
               ["....1", "...12", ".212.", "3123.", "313..", "33..."]],                     # huge, widest at the tip, hanging
})
SPECIES.update({
    "fig": sp([(36, 62, 28), (50, 84, 32), (68, 106, 40), (90, 128, 48), (122, 154, 62)], "fig", (6, 2, 3), 0.26,
              "fig", "figlet", 5, 0.9, n=(2, 1, 1, 1)),
    "sour_cherry": sp([(28, 56, 28), (38, 72, 32), (52, 92, 38), (70, 112, 46), (96, 136, 60)], "sour_cherry", (10, 4, 3), 0.30,
                      "sour_cherry", "white", 8, 0.3, n=(3, 2, 2, 2)),
    "persimmon": sp([(32, 58, 28), (46, 78, 32), (64, 100, 38), (88, 124, 46), (122, 152, 60)], "persimmon", (6, 3, 3), 0.28,
                    "persimmon", "urn", 6, 0.9, n=(2, 1, 1, 1)),
    "damson": sp([(34, 54, 36), (46, 70, 44), (60, 90, 52), (80, 108, 62), (108, 132, 80)], "damson", (10, 4, 3), 0.32,
                 "damson", "white_small", 9, 0.3, n=(3, 2, 2, 1)),
    "mango": sp([(18, 48, 30), (26, 66, 36), (38, 88, 42), (56, 110, 48), (100, 142, 62)], "mango", (8, 3, 3), 0.20,
                "mango", "panicle_pink", 4, 0.95, n=(2, 1, 1, 1)),
    "pistachio": sp([(50, 68, 38), (66, 88, 46), (86, 108, 56), (108, 130, 68), (138, 156, 88)], "pistachio", (6, 2, 4), 0.38,
                    "pistachio", "tassel", 6, 0.8, n=(2, 1, 1, 1)),
    "avocado": sp([(22, 50, 26), (32, 68, 30), (46, 90, 36), (66, 114, 42), (102, 146, 58)], "avocado", (7, 3, 3), 0.24,
                  "avocado", "tuft", 6, 0.9, n=(2, 1, 1, 1)),
    "lime": sp([(20, 46, 26), (28, 64, 30), (40, 84, 36), (58, 106, 44), (92, 138, 60)], "lime", (11, 4, 3), 0.22,
               "lime", "citrus_small", 7, 0.9, n=(3, 2, 2, 1)),
    "carob": sp([(30, 52, 28), (40, 68, 32), (54, 86, 38), (72, 104, 46), (100, 128, 60)], "carob", (6, 2, 3), 0.28,
                "carob", "red_catkin", 5, 0.9, n=(2, 2, 1, 1)),
    "cornelian_cherry": sp([(44, 70, 32), (58, 90, 38), (76, 112, 44), (98, 134, 52), (130, 160, 68)], "cornel", (9, 3, 3), 0.32,
                           "cornel", "gold_umbel", 8, 0.15, n=(3, 2, 2, 2)),
    "pawpaw": sp([(40, 68, 30), (54, 90, 36), (72, 114, 42), (96, 138, 50), (130, 166, 64)], "pawpaw", (6, 2, 3), 0.30,
                 "pawpaw", "bells", 5, 0.4, n=(2, 1, 1, 1)),
})
FRUIT.update({
    "fig": ([".ss..", "..sL.", "..LM.", ".LHMS", "LHMMS", "LMMMS", ".SSS."], [".s.", ".L.", "LHM", "MMS"]),
    "sour_cherry": (["...s...", "..s.s..", ".s...s.", ".s...LM", "LHM..MS", "MMS....", ".S....."], ["..s..", ".s.s.", "LM.s.", "...LM"]),
    "persimmon": ([".cccc.", "LHccMS", "LHLMMS", "LLMMMS", ".MMSS."], [".cc.", "LccS", "MMMS"]),
    "damson": (["..ss....", ".s..s...", "HL..LHs.", "LM..LMM.", "MS..MMS.", ".....S..", "........"], [".s.s", "LM.s", "MSLM", "..MS"]),
    "mango": (["...s...", "...s...", "..LMM..", ".LHMMb.", "LHMMbbS", "LMMMbS.", "MMMSS..", ".SS...."], ["..s.", ".LM.", "LHMS", "MMS.", ".S.."]),
    "pistachio": (["..s.s..", ".LHsLH.", ".MSLMS.", "LH.MSLH", "MSLHsMS", "..MS...", "......."], [".s.", "LMs", "MSL", ".MS"]),
    "avocado": (["..s..", ".sL..", ".LMS.", ".HMS.", "LHMMS", "LMbMS", ".MSS."], [".s.", "LM.", "HMS", "MS."]),
    "lime": ([".s..", "LHM.", "LMMS", "MMMS", ".SS."], [".s.", "LHM", "MMS", ".S."]),
    "carob": ([".ss....", ".LsLM..", ".LM.LM.", ".HM..MS", "LM...HS", "MS..LM.", "S...MS.", "....S.."], [".s..", ".sL.", "L.M.", "M.S."]),
    "cornel": (["..s.s..", "LHs.LH.", "MMsLHM.", "SS.MMS.", ".LHSs..", ".MM....", ".SS...."], [".s.s.", "LM.LM", "MS.MS", "..s..", ".LM.."]),
    "pawpaw": (["...s...", ".LsLM..", "LHMLHM.", "LMSLMMS", "MMSLMMS", ".S.MMS.", "....S.."], ["..s..", ".sLM.", "LMLMS", "MSMS.", ".S.S."]),
})
COLOURS.update({
    "fig": (dict(H=(206, 160, 186), L=(142, 84, 128), M=(104, 54, 100), S=(64, 30, 66)),
            dict(H=(196, 216, 130), L=(150, 180, 82), M=(124, 156, 66), S=(86, 116, 48))),
    "sour_cherry": (dict(H=(255, 186, 170), L=(232, 62, 48), M=(198, 26, 32), S=(128, 10, 26)),
                    dict(H=(236, 220, 120), L=(214, 180, 70), M=(196, 150, 56), S=(140, 104, 40))),
    "persimmon": (dict(H=(255, 204, 116), L=(244, 138, 30), M=(222, 100, 16), S=(158, 62, 12), c=(110, 118, 52)),
                  dict(H=(206, 214, 112), L=(164, 180, 70), M=(140, 158, 56), S=(98, 118, 42), c=(96, 126, 52))),
    "damson": (dict(H=(172, 180, 220), L=(92, 88, 150), M=(60, 48, 108), S=(34, 24, 68)),
               dict(H=(206, 222, 150), L=(158, 184, 96), M=(132, 160, 80), S=(94, 120, 56))),
    "mango": (dict(H=(255, 232, 130), L=(248, 188, 46), M=(230, 148, 34), S=(160, 90, 24), b=(208, 66, 48)),
              dict(H=(188, 214, 120), L=(130, 168, 66), M=(104, 144, 54), S=(70, 108, 40), b=(150, 110, 62))),
    "pistachio": (dict(H=(248, 208, 178), L=(224, 148, 130), M=(190, 108, 98), S=(130, 70, 64)),
                  dict(H=(214, 224, 160), L=(172, 192, 108), M=(146, 168, 88), S=(104, 126, 62))),
    "avocado": (dict(H=(196, 204, 130), L=(130, 138, 62), M=(96, 100, 46), S=(52, 48, 28), b=(108, 66, 60)),
                dict(H=(196, 212, 116), L=(142, 170, 68), M=(116, 146, 52), S=(80, 108, 38), b=(132, 158, 60))),
    "lime": (dict(H=(236, 250, 150), L=(180, 214, 56), M=(146, 186, 34), S=(96, 136, 22)),
             dict(H=(150, 194, 96), L=(94, 144, 52), M=(76, 122, 42), S=(50, 88, 30))),
    "carob": (dict(H=(222, 166, 112), L=(170, 106, 62), M=(128, 74, 42), S=(70, 38, 24)),
              dict(H=(194, 208, 110), L=(142, 164, 68), M=(118, 138, 52), S=(82, 100, 38))),
    "cornel": (dict(H=(255, 170, 160), L=(214, 34, 40), M=(174, 12, 34), S=(106, 4, 30)),
               dict(H=(222, 220, 130), L=(176, 184, 76), M=(150, 162, 60), S=(106, 120, 44))),
    "pawpaw": (dict(H=(238, 236, 156), L=(188, 192, 82), M=(154, 162, 62), S=(100, 104, 42)),
               dict(H=(198, 222, 140), L=(146, 182, 86), M=(120, 158, 70), S=(84, 118, 50))),
})
FLOWERS.update({
    "figlet": ([["WW", "WP"], ["s.", "WP"]], dict(W=(166, 194, 96), P=(118, 148, 66), s=(96, 120, 56))),
    "urn": ([[".W.", "WyW", "PWP"], ["WW", "Py"]], dict(W=(240, 232, 176), P=(196, 190, 120), y=(150, 130, 60))),
    "panicle_pink": ([["..W..", ".WsP.", "..sW.", ".WsWW", "PWsP.", "WWsWP", "..s.."], ["..W.", ".WsP", "WPsW", "..s."]],
                     dict(W=(244, 224, 176), P=(214, 140, 112), s=(150, 90, 70))),
    "tassel": ([["s.s", "WsW", "PWP", "W.W", "P.."], [".s.", "WPW", ".WP"]], dict(W=(190, 92, 70), P=(140, 62, 52), s=(120, 96, 60))),
    "tuft": ([[".W.W.", "WWyWP", ".PsP."], [".W.", "WyP", ".s."]], dict(W=(206, 220, 124), P=(154, 176, 84), y=(224, 190, 76), s=(120, 130, 60))),
    "red_catkin": ([["s.", "W.", "Wy", "PW", "yP", "W."], ["W.", "PW", ".P"]], dict(W=(196, 82, 58), P=(146, 56, 44), y=(214, 170, 80), s=(110, 80, 50))),
    "gold_umbel": ([[".W.W.", "WWyWW", ".PsP.", "..s.."], [".W.", "WyW", ".s."]], dict(W=(252, 222, 70), P=(216, 176, 40), y=(190, 146, 28), s=(110, 96, 50))),
    "bells": ([[".s..", "WWP.", "WyWP", "W.P.", ], [".s.", "WPW", "P.P"]], dict(W=(128, 46, 56), P=(88, 28, 44), y=(206, 150, 80), s=(92, 80, 48))),
})


# ------------------------------------------------------------------ painting
def _put(img, x, y, c):
    img.putpixel((x % 16, y % 16), tuple(c) + (255,))


def _clumps(rnd, n, min_d=4):
    pts = []
    for _ in range(600):
        q = (rnd.randrange(16), rnd.randrange(16))
        if all(min((q[0] - o[0]) % 16, (o[0] - q[0]) % 16) ** 2 + min((q[1] - o[1]) % 16, (o[1] - q[1]) % 16) ** 2 >= min_d ** 2
               for o in pts):
            pts.append(q)
        if len(pts) == n:
            break
    return pts


def foliage(name, variant, leafy=1.0):
    """the leaves alone: a see-through under-layer of dark leaves, then clumps of this species' leaf shape, back ones
    darker. leafy < 1 (spring): fewer leaves, so the blossom carries the crown."""
    s = SPECIES[name]
    t, (n, per, spread), shapes = s["tones"], s["clumps"], SHAPES[s["shape"]]
    rnd = random.Random(f"{name}{variant}")
    img = Image.new("RGBA", (16, 16), t[0] + (0,))
    cells = [(x, y) for y in range(16) for x in range(16)]
    coarse = [[rnd.random() for _ in range(5)] for _ in range(5)]
    value = {(x, y): coarse[y * 5 // 16][x * 5 // 16] * 0.55 + rnd.random() * 0.45 for x, y in cells}
    order = sorted(cells, key=value.get)
    holes = min(0.8, s["holes"] + (1 - leafy) * 0.25)
    for x, y in order[int(256 * holes):]:
        _put(img, x, y, t[1] if value[x, y] > 0.62 else t[0])
    centres = _clumps(rnd, n)
    for i, (cx, cy) in enumerate(centres):
        front = i * 3 // len(centres)  # 0 back .. 2 front
        for _ in range(max(1, round(per * leafy + rnd.random() - 0.5))):
            shape = rnd.choice(shapes)
            x0 = cx + rnd.randint(-spread, spread) - len(shape[0]) // 2
            y0 = cy + rnd.randint(-spread, spread) - len(shape) // 2
            lit = front + (1 if (x0 - cx) + (y0 - cy) < -1 else 0)  # the upper left of a clump catches the light
            for j, row in enumerate(shape):
                for k, ch in enumerate(row):
                    if ch != ".":
                        _put(img, x0 + k, y0 + j, t[max(0, min(4, int(ch) - 2 + min(lit, 3)))])
    return img


def _place(rnd, taken, w, h):
    """a spot for a w x h mark inside the tile, overlapping the earlier ones as little as possible"""
    best = None
    for _ in range(60):
        x, y = rnd.randint(0, 16 - w), rnd.randint(0, 16 - h)
        over = sum(max(0, min(x + w, a + c) - max(x, a)) * max(0, min(y + h, b + d) - max(y, b)) for a, b, c, d in taken)
        if best is None or over < best[0]:
            best = (over, x, y)
        if not over:
            break
    taken.append((best[1], best[2], w, h))
    return best[1], best[2]


def _stamp(img, rows, x0, y0, cols, shadow):
    """a sprite with a dark leaf shadow under its right and lower edge, so it stands off the foliage"""
    mask = {(x0 + i, y0 + j): ch for j, row in enumerate(rows) for i, ch in enumerate(row) if ch != "."}
    for (x, y), ch in mask.items():
        if ch != "s":
            for q in ((x + 1, y), (x, y + 1)):
                if q not in mask and q[0] < 16 and q[1] < 16:
                    _put(img, *q, shadow)
    for (x, y), ch in mask.items():
        if 0 <= x < 16 and 0 <= y < 16:
            _put(img, x, y, cols[ch])


def fruit_spots(name, variant):
    """top-left corners of this variant's fruit (ripe-size boxes), the same for unripe"""
    s = SPECIES[name]
    ripe = FRUIT[s["fruit"]][0]
    w, h = max(map(len, ripe)), len(ripe)
    rnd, taken = random.Random(f"spot{name}{variant}"), []
    return [_place(rnd, taken, w, h) for _ in range(s["n"][variant])], (w, h)


def stage(name, variant, st):
    """st 0 leaves, 1 blossom, 2 unripe, 3 ripe"""
    s = SPECIES[name]
    img = foliage(name, variant, s["leafy"] if st == 1 else 1.0)
    shadow = s["tones"][0]
    if st == 1:
        sprites, cols = FLOWERS[s["flower"]]
        rnd = random.Random(f"bloom{name}{variant}")
        count = s["sprays"] + (2, 1, 0, -2)[variant]
        anchors = _clumps(rnd, 2 if variant > 1 else 3, 7)  # flowers open in bunches, with leaf and twig between
        for i in range(max(2, count)):
            rows = sprites[i % len(sprites)]
            w, h = max(map(len, rows)), len(rows)
            if rnd.random() < 0.5:
                rows = [r.ljust(w, ".")[::-1] for r in rows]
            ax, ay = anchors[i % len(anchors)]
            x = max(0, min(16 - w, ax + rnd.randint(-3, 3) - w // 2))
            y = max(0, min(16 - h, ay + rnd.randint(-3, 3) - h // 2))
            _stamp(img, rows, x, y, dict({"s": STALK}, **cols), shadow)
    elif st >= 2:
        ripe, small = FRUIT[s["fruit"]]
        rows = ripe if st == 3 or s["fruit"] in ("walnut", "quince", "burr") else small
        cols = dict(COLOURS[s["fruit"]][0 if st == 3 else 1], s=STALK)
        if st == 2:
            cols = {k: v if k == "s" else tuple(int(a + (b - a) * 0.4) for a, b in zip(v, (232, 232, 140))) for k, v in cols.items()}
        spots, (w, h) = fruit_spots(name, variant)
        for x, y in spots:
            _stamp(img, rows, x + (w - max(map(len, rows))) // 2, y + (h - len(rows)) // 2, cols, shadow)
    return img


def textures(name):
    """{suffix: image} of one species: "", "_2".., "_blossom", "_blossom_2".. and so on"""
    keys = ("", "_blossom", "_unripe", "_ripe")
    return {key + (f"_{v + 1}" if v else ""): stage(name, v, st) for st, key in enumerate(keys) for v in range(VARIANTS)}


def _check():
    for name, (ripe, small) in FRUIT.items():
        for rows in (ripe, small):
            assert max(map(len, rows)) <= 16 and len(rows) <= 16, name
            assert set("".join(rows)) <= set(".s") | set(COLOURS[name][0]) | set(COLOURS[name][1]), name
    for rows, cols in FLOWERS.values():
        assert all(set("".join(r)) <= set(".s") | set(cols) for r in rows)


_check()
