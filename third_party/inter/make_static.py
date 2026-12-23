"""Cut static Inter instances (text opsz 14 / display opsz 32, 5 weights) from the variable font and subset them.
HyperOS drops font variation settings, so the app ships static instances instead.
Source: InterVariable.ttf from Inter 4.1 (https://github.com/rsms/inter, OFL, see OFL.txt).
Usage: uvx --from fonttools python make_static.py InterVariable.ttf ../../app/src/main/res/font"""
import sys
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools import subset

src, out = sys.argv[1], sys.argv[2]
# Latin, Latin-1, Latin Ext A/B, Greek, punctuation, arrows, degree, euro, minus
UNICODES = [*range(0x20, 0x7F), *range(0xA0, 0x250), *range(0x370, 0x400),
            *range(0x2010, 0x2030), *range(0x2030, 0x203B), 0x20AC, *range(0x2190, 0x2194), 0x2212, 0x2009, 0x202F]
for tag, opsz in (("t", 14), ("d", 32)):
    for w in (300, 400, 500, 600, 700):
        f = instantiateVariableFont(TTFont(src), {"opsz": opsz, "wght": w}, updateFontNames=False)
        opts = subset.Options()
        opts.layout_features = [*opts.layout_features, "tnum", "case"]   # default set (kern, liga, calt, …) + tabular figures
        opts.name_IDs = ["*"]
        opts.notdef_outline = True
        s = subset.Subsetter(opts)
        s.populate(unicodes=UNICODES)
        s.subset(f)
        path = f"{out}/inter_{tag}{w}.ttf"
        f.save(path)
        print(path)
