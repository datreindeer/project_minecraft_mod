"""The orchard trees (Trees.ORCHARD in Java, docs/flora-and-food-plan.md "Orchard"): whole wood types like the flora phase 3
fruit trees. Imported by every wood generator so the list lives in one place:  WOODS = [...] + ORCHARD.
tree -> (fruit item, English fruit name). Keep in step with Trees.FRUIT_KINDS, Mechanical.WOODS and Mechanical.LITTER_LEAVES."""
ORCHARD_FRUIT = {
    "pear": ("pears", "Pears"),
    "sweet_cherry": ("sweet_cherries", "Sweet Cherries"),
    "lemon": ("lemons", "Lemons"),
    "clementine": ("clementines", "Clementines"),
    "walnut": ("walnuts", "Walnuts"),
    "chestnut": ("chestnuts", "Chestnuts"),
    "quince": ("quinces", "Quinces"),
    "mulberry": ("mulberries", "Mulberries"),
    "medlar": ("medlars", "Medlars"),
    "peach": ("peaches", "Peaches"),
    "apricot": ("apricots", "Apricots"),
    "almond": ("almonds", "Almonds"),
    "pomegranate": ("pomegranates", "Pomegranates"),
    # the far orchard
    "fig": ("figs", "Figs"),
    "sour_cherry": ("sour_cherries", "Sour Cherries"),
    "persimmon": ("persimmons", "Persimmons"),
    "damson": ("damsons", "Damsons"),
    "mango": ("mangoes", "Mangoes"),
    "pistachio": ("pistachios", "Pistachios"),
    "avocado": ("avocados", "Avocados"),
    "lime": ("limes", "Limes"),
    "carob": ("carobs", "Carob Pods"),
    "cornelian_cherry": ("cornelian_cherries", "Cornelian Cherries"),
    "pawpaw": ("pawpaws", "Pawpaws"),
}
ORCHARD = list(ORCHARD_FRUIT)
# the woods after the flora ones, in Mechanical.WOODS order: moonwood came between the first 13 orchard trees and the rest
WOOD_TAIL = ORCHARD[:13] + ["moonwood"] + ORCHARD[13:]
EVERGREEN = ["lemon", "clementine", "mango", "avocado", "lime", "carob"]  # no bare winter look (SeasonalFoliage.DECIDUOUS leaves them out)
