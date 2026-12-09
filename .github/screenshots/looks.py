"""Shoots the Drives and Fuel tabs in a range of colour themes, fonts and layouts, plus the
Theme & layout page. Writes the app's appearance preferences directly, then relaunches."""
import subprocess
import sys
import time

sys.path.insert(0, ".github/screenshots")
import shoot  # noqa: E402  (shoot.py runs its tour only when given a mode)

PKG = shoot.PKG
LAYOUTS = {
    "Classic": ("Bar", "Tonal", "Rounded", "Comfortable", "Large"),
    "Floating": ("Floating", "Elevated", "Soft", "Comfortable", "Large"),
    "Cockpit": ("Rail", "Outlined", "Cut", "Compact", "Centered"),
    "PitWall": ("Top", "Outlined", "Sharp", "Compact", "Compact"),
    "Minimal": ("IconsOnly", "Flat", "Sharp", "Comfortable", "Compact"),
    "Bubbly": ("Floating", "Tinted", "Soft", "Spacious", "Centered"),
    "Compact": ("IconsOnly", "Tonal", "Rounded", "Compact", "Compact"),
    "Glance": ("Bar", "Elevated", "Rounded", "Spacious", "Large"),
}
# Design sets: week card, drive rows, fuel card, fill-up rows, figures, day bars.
SETS = {
    "Original": ("Classic", "Classic", "Classic", "Classic", "Boxed", "Rounded"),
    "Dashboard": ("Odometer", "Classic", "Meter", "Classic", "Divided", "Blocks"),
    "Clean": ("Minimal", "Compact", "BigNumber", "Compact", "Plain", "Thin"),
    "Tiles": ("Bento", "BigMap", "BigNumber", "Classic", "Boxed", "Rounded"),
    "Logbook": ("Line", "Timeline", "Meter", "Receipt", "Pills", "Dots"),
    "Rings": ("Rings", "Classic", "Classic", "Compact", "Pills", "Dots"),
}
# name, layout, colours, heading font, body font, dark, pure black, design set
LOOKS = [
    ("floating-miami", "Floating", "MiamiBlue", "Poppins", "Poppins", False, False, "Rings"),
    ("cockpit-racinggreen", "Cockpit", "RacingGreen", "Orbitron", "Rajdhani", True, False, "Dashboard"),
    ("pitwall-blackgold", "PitWall", "BlackGold", "Oswald", "BarlowCondensed", True, True, "Logbook"),
    ("minimal-graphite", "Minimal", "Graphite", "Inter", "Inter", False, False, "Clean"),
    ("bubbly-hotpink", "Bubbly", "HotPink", "Fredoka", "Fredoka", False, False, "Tiles"),
    ("compact-papaya", "Compact", "Papaya", "Titillium", "Titillium", True, False, "Original"),
    ("glance-petrol", "Glance", "PetrolOrange", "SairaCondensed", "DmSans", False, False, "Logbook"),
    ("classic-violet", "Classic", "Violet", "SpaceGrotesk", "SpaceGrotesk", True, False, "Dashboard"),
    ("original-red-tiles", "Classic", "Racing", "System", "System", False, False, "Tiles"),
    ("original-red-rings", "Classic", "Racing", "System", "System", True, False, "Rings"),
]


def write_prefs(layout, colors, heading, body, pure_black, design_set="Original"):
    nav, cards, corners, spacing, header = LAYOUTS[layout]
    week, drive_row, fuel_card, fuel_row, stats, bars = SETS[design_set]
    entries = {
        "colors": colors, "headingFont": heading, "bodyFont": body, "textSize": "Default",
        "nav": nav, "cards": cards, "corners": corners, "spacing": spacing, "header": header,
        "weekDesign": week, "driveRowDesign": drive_row, "fuelCardDesign": fuel_card,
        "fuelRowDesign": fuel_row, "statDesign": stats, "barDesign": bars,
    }
    xml = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
    xml += "".join(f'    <string name="{k}">{v}</string>\n' for k, v in entries.items())
    xml += f'    <boolean name="pureBlack" value="{"true" if pure_black else "false"}" />\n</map>\n'
    with open("appearance.xml", "w") as f:
        f.write(xml)
    shoot.adb("shell", "am", "force-stop", PKG)
    shoot.adb("push", "appearance.xml", "/data/local/tmp/appearance.xml")
    shoot.adb("shell", "chmod", "644", "/data/local/tmp/appearance.xml")
    shoot.adb("shell", f"run-as {PKG} sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/appearance.xml shared_prefs/appearance.xml'")


for name, layout, colors, heading, body, dark, pure, design_set in LOOKS:
    write_prefs(layout, colors, heading, body, pure, design_set)
    shoot.adb("shell", "cmd", "uimode", "night", "yes" if dark else "no")
    shoot.launch()
    shoot.tap("Drives")
    shoot.shot(f"looks-{name}-1-drives")
    shoot.swipe_up()
    shoot.shot(f"looks-{name}-1b-drives-scrolled")
    # Further down: today's drives, in this look's drive-row design.
    shoot.swipe_up()
    shoot.shot(f"looks-{name}-1c-drives-rows")
    shoot.tap("Fuel")
    shoot.shot(f"looks-{name}-2-fuel")
    # The month's fill-ups, in this look's fill-up design.
    shoot.swipe_up()
    shoot.swipe_up()
    shoot.shot(f"looks-{name}-2b-fuel-rows")

# The Theme & layout page itself, in the first look.
name, layout, colors, heading, body, dark, pure, design_set = LOOKS[0]
write_prefs(layout, colors, heading, body, pure, design_set)
shoot.adb("shell", "cmd", "uimode", "night", "no")
shoot.launch()
if shoot.tap("Settings") and shoot.tap("Colours"):
    shoot.shot("looks-page-1-colours")
    shoot.tap("Fonts")
    shoot.shot("looks-page-2-fonts")
    shoot.tap("Layout")
    shoot.shot("looks-page-3-layout")
    shoot.swipe_up()
    shoot.shot("looks-page-4-layout-scrolled")
    shoot.tap("Designs")
    shoot.shot("looks-page-5-designs")
    shoot.swipe_up()
    shoot.shot("looks-page-6-designs-scrolled")
    shoot.swipe_up()
    shoot.shot("looks-page-7-designs-more")
shoot.adb("shell", "am", "force-stop", PKG)
# Back to the original look for anything that runs after.
shoot.adb("shell", f"run-as {PKG} rm -f shared_prefs/appearance.xml")
