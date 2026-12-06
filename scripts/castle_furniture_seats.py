"""Seats and tables: the worked pieces the rest follow. Everything faces north: a chair's sitter looks to z = 0."""


def register(F):
    B = F.box

    # ---- a high-backed chair: turned legs, a blue cushion, a padded back between gilt-topped posts
    chair = [B((3, 0, 3), (5, 8, 5), "walnut"), B((11, 0, 3), (13, 8, 5), "walnut"), B((3, 0, 11), (5, 8, 13), "walnut"), B((11, 0, 11), (13, 8, 13), "walnut"),
             B((5, 3, 3.5), (11, 4, 4.5), "walnut"), B((3.5, 3, 5), (4.5, 4, 11), "walnut"), B((11.5, 3, 5), (12.5, 4, 11), "walnut"),   # stretchers
             B((2.5, 8, 2.5), (13.5, 9.5, 13.5), "walnut"),                                                                         # the seat's frame
             B((3.5, 9.5, 3.5), (12.5, 10.5, 12), "velvet_blue"),                                                                   # the cushion
             B((3, 9.5, 12), (5, 23, 14), "walnut"), B((11, 9.5, 12), (13, 23, 14), "walnut"),                                      # the back's posts
             B((5, 12, 12.5), (11, 20, 13.5), "velvet_blue"),                                                                       # its pad
             B((5, 11, 12.25), (11, 12, 13.75), "walnut"), B((4.5, 20, 12), (11.5, 22, 14), "walnut"),                              # its rails
             B((3.25, 23, 12.25), (4.75, 24.5, 13.75), "gold"), B((11.25, 23, 12.25), (12.75, 24.5, 13.75), "gold"),                # finials
             B((7, 22, 12.5), (9, 23.5, 13.5), "gold"),                                                                             # a crest
             B((5.5, 12.5, 12.4), (10.5, 13, 12.5), "gold", faces=("north",)), B((5.5, 19, 12.4), (10.5, 19.5, 12.5), "gold", faces=("north",))]
    F.block("castle_chair", "Castle Chair", chair, shape=(2.5, 0, 2.5, 13.5, 10.5, 13.5))

    # ---- a long table, running east-west: an oak top on a walnut frame, trestle ends, a blue runner edged in gold
    def table(left, right):
        els = [B((0, 14, 1), (16, 16, 15), "oak"),                                    # the top
               B((0, 12, 3), (16, 14, 4), "walnut"), B((0, 12, 12), (16, 14, 13), "walnut"),   # the aprons
               B((0, 16, 5), (16, 16.1, 11), "velvet_blue", faces=("up", "north", "south", "west", "east")),
               B((0, 16, 4.5), (16, 16.15, 5), "gold", faces=("up", "north", "south", "west", "east")),
               B((0, 16, 11), (16, 16.15, 11.5), "gold", faces=("up", "north", "south", "west", "east")),
               B((0, 4, 7), (16, 5.5, 9), "walnut")]                                  # the stretcher down the middle
        for at, on in ((1, left), (12, right)):
            if not on:
                continue
            els += [B((at, 0, 2), (at + 3, 1.5, 14), "walnut"),                       # a trestle: foot, post, head
                    B((at + 0.5, 1.5, 6), (at + 2.5, 12, 10), "walnut"),
                    B((at, 12, 3), (at + 3, 14, 13), "walnut"),
                    B((at + 0.25, 5.5, 5.5), (at + 2.75, 6.5, 10.5), "gold")]
        return els
    F.block("castle_table", "Castle Table", [table(True, True), table(True, False), table(False, False), table(False, True)], shape=(0, 0, 1, 16, 16, 15))

    # ---- a bench to go with it
    def bench(left, right):
        els = [B((0, 7, 4), (16, 8.5, 12), "oak"), B((0, 5.5, 5), (16, 7, 6), "walnut"), B((0, 5.5, 10), (16, 7, 11), "walnut")]
        for at, on in ((1, left), (13, right)):
            if on:
                els += [B((at, 0, 4.5), (at + 2, 7, 6.5), "walnut"), B((at, 0, 9.5), (at + 2, 7, 11.5), "walnut"), B((at + 0.5, 2.5, 6.5), (at + 1.5, 3.5, 9.5), "walnut")]
        return els
    F.block("castle_bench", "Castle Bench", [bench(True, True), bench(True, False), bench(False, False), bench(False, True)], shape=(0, 0, 4, 16, 8.5, 12))
