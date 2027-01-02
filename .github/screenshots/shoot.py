"""Drives the app on the CI emulator through adb and saves screenshots to shots/."""
import os
import re
import subprocess
import sys
import time

PKG = "com.dannylombardo.gpstracker"
OUT = "shots"
os.makedirs(OUT, exist_ok=True)


def adb(*args, check=True):
    return subprocess.run(["adb", *args], check=check, capture_output=True, text=True).stdout


def dismiss_system_dialogs():
    """Emulators on CI often show "X isn't responding"; answer Wait so it doesn't cover the app."""
    for _ in range(3):
        pos = find("Wait")
        if pos is None:
            return
        adb("shell", "input", "tap", str(pos[0]), str(pos[1]))
        time.sleep(1)


def shot(name):
    time.sleep(2.5)
    dismiss_system_dialogs()
    with open(f"{OUT}/{name}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], check=True, capture_output=True).stdout)
    print("shot", name)


def find(text):
    """The last on-screen node showing [text]; floating buttons come last in the tree."""
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
    xml = adb("shell", "cat", "/sdcard/ui.xml", check=False)
    for m in reversed(list(re.finditer(r'<node [^>]*>', xml))):
        node = m.group(0)
        if f'text="{text}"' in node or f'content-desc="{text}"' in node:
            b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
            if b:
                x1, y1, x2, y2 = map(int, b.groups())
                return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def find_regex(pattern, min_y=0):
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
    xml = adb("shell", "cat", "/sdcard/ui.xml", check=False)
    for m in re.finditer(r'<node [^>]*>', xml):
        node = m.group(0)
        t = re.search(r' text="([^"]*)"', node)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
        if t and b and re.search(pattern, t.group(1)):
            x1, y1, x2, y2 = map(int, b.groups())
            if (y1 + y2) // 2 >= min_y:
                return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def tap(text):
    pos = find(text)
    if pos is None:
        print("not found:", text)
        return False
    adb("shell", "input", "tap", str(pos[0]), str(pos[1]))
    time.sleep(1.5)
    return True


def back():
    adb("shell", "input", "keyevent", "4")
    time.sleep(1.5)


def swipe_up():
    adb("shell", "input", "swipe", "540", "1700", "540", "700", "400")
    time.sleep(1.5)


def launch():
    adb("shell", "am", "start", "-n", f"{PKG}/.ui.MainActivity")
    time.sleep(6)


def tour(suffix):
    launch()
    tap("Drives")
    shot(f"01-drives-{suffix}")
    swipe_up()
    shot(f"02-drives-scrolled-{suffix}")
    # Open one of today's drives: its row shows a time like "7:48 AM". Today's drives sit
    # below the week card, so scroll until one shows above the navigation bar.
    pos = None
    for _ in range(4):
        pos = find_regex(r"^\d{1,2}:\d{2}", min_y=400)
        if pos and pos[1] < 2000:
            break
        pos = None
        swipe_up()
    if pos:
        adb("shell", "input", "tap", str(pos[0]), str(pos[1]))
        time.sleep(8)  # map tiles
        shot(f"03-drive-{suffix}")
        if tap("Full screen map"):
            time.sleep(6)
            shot(f"03a-drive-map-{suffix}")
            back()
        swipe_up()
        shot(f"03b-drive-scrolled-{suffix}")
        back()
    else:
        print("no drive row found")
    launch()
    if tap("See all"):
        shot(f"03c-all-drives-{suffix}")
        back()
    launch()
    tap("Fuel")
    shot(f"04-fuel-{suffix}")
    if tap("Add a fill-up"):
        time.sleep(1.5)
        shot(f"05-add-fill-up-{suffix}")
        if find("Cancel"):
            tap("Cancel")
    launch()
    tap("Garage")
    shot(f"06-garage-{suffix}")
    if tap("Stats & badges"):
        shot(f"06b-stats-{suffix}")
    launch()
    tap("Racing")
    shot(f"08-racing-{suffix}")
    launch()
    tap("Settings")
    shot(f"07-settings-{suffix}")
    back()
    adb("shell", "am", "force-stop", PKG)


def welcome():
    """The first-run steps, shot before any permission is granted."""
    launch()
    shot("00-welcome")
    if tap("Get started"):
        shot("00b-welcome-permissions")
        if tap("Continue without"):
            shot("00c-welcome-car")
    adb("shell", "am", "force-stop", PKG)


if __name__ == "__main__":
    mode = sys.argv[1] if len(sys.argv) > 1 else "light"
    if mode == "welcome":
        welcome()
    else:
        tour(mode)
