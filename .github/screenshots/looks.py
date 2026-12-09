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
# name, layout, colours, heading font, body font, dark, pure black
LOOKS = [
    ("floating-miami", "Floating", "MiamiBlue", "Poppins", "Poppins", False, False),
    ("cockpit-racinggreen", "Cockpit", "RacingGreen", "Orbitron", "Rajdhani", True, False),
    ("pitwall-blackgold", "PitWall", "BlackGold", "Oswald", "BarlowCondensed", True, True),
    ("minimal-graphite", "Minimal", "Graphite", "Inter", "Inter", False, False),
    ("bubbly-hotpink", "Bubbly", "HotPink", "Fredoka", "Fredoka", False, False),
    ("compact-papaya", "Compact", "Papaya", "Titillium", "Titillium", True, False),
    ("glance-petrol", "Glance", "PetrolOrange", "SairaCondensed", "DmSans", False, False),
    ("classic-violet", "Classic", "Violet", "SpaceGrotesk", "SpaceGrotesk", True, False),
]


def write_prefs(layout, colors, heading, body, pure_black):
    nav, cards, corners, spacing, header = LAYOUTS[layout]
    entries = {
        "colors": colors, "headingFont": heading, "bodyFont": body, "textSize": "Default",
        "nav": nav, "cards": cards, "corners": corners, "spacing": spacing, "header": header,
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


for name, layout, colors, heading, body, dark, pure in LOOKS:
    write_prefs(layout, colors, heading, body, pure)
    shoot.adb("shell", "cmd", "uimode", "night", "yes" if dark else "no")
    shoot.launch()
    shoot.tap("Drives")
    shoot.shot(f"looks-{name}-1-drives")
    shoot.tap("Fuel")
    shoot.shot(f"looks-{name}-2-fuel")

# The Theme & layout page itself, in the first look.
name, layout, colors, heading, body, dark, pure = LOOKS[0]
write_prefs(layout, colors, heading, body, pure)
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
shoot.adb("shell", "am", "force-stop", PKG)
# Back to the original look for anything that runs after.
shoot.adb("shell", f"run-as {PKG} rm -f shared_prefs/appearance.xml")
