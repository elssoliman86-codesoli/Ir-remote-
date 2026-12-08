#!/usr/bin/env python3
"""
Builds the bundled offline IR code database from a checkout of Flipper-IRDB (CC0 licensed):
    git clone --depth 1 https://github.com/Lucaslhm/Flipper-IRDB.git /tmp/irdb
    python3 tools/build_ir_db.py /tmp/irdb app/src/main/assets/db

Output: one text file per device category (see SOURCES).
Line format (tab separated):
    P  id  brand  models(|-separated)  count      start of a profile (count = how many source remotes share this code family)
    C  BUTTON_ID  spec                             a button the app knows (see ButtonId.kt)
    X  Label  spec                                 any other button, shown by its original name
    spec = PROTOCOL;addressHex;commandHex;bits     or   RAW;carrierHz;t1 t2 t3 ...
"""
import hashlib
import os
import re
import sys
from collections import defaultdict, OrderedDict

SOURCES = OrderedDict([
    ("TV", ["TVs", "Universal_TV_Remotes"]),
    ("AC", ["ACs"]),
    ("SATELLITE", ["Cable_Boxes", "DVB-T", "TV_Tuner"]),
    ("TV_BOX", ["Streaming_Devices", "Multimedia"]),
    ("PROJECTOR", ["Projectors"]),
    ("AUDIO", ["Audio_and_Video_Receivers", "Speakers", "CD_Players", "Head_Units", "MiniDisc", "Car_Multimedia"]),
    ("SOUNDBAR", ["SoundBars"]),
    ("DVD", ["DVD_Players", "Blu-Ray", "VCR", "Laserdisc"]),
    ("FAN", ["Fans"]),
    ("AIR", ["Heaters", "Air_Purifiers", "Humidifiers", "Dust_Collectors", "Fireplaces"]),
    ("LIGHT", ["LED_Lighting"]),
    ("CONSOLE", ["Consoles"]),
    ("CAMERA", ["Cameras", "CCTV"]),
    ("DISPLAY", ["Monitors", "Digital_Signs", "Touchscreen_Displays", "Picture_Frames", "Videoconferencing", "Whiteboards"]),
    ("COMPUTER", ["Computers", "KVM", "KVMs", "Converters"]),
    ("CLEANER", ["Vacuum_Cleaners", "Window_cleaners"]),
    ("OTHER", ["Miscellaneous", "Clocks", "Bidet", "Toys", "SuperSonic", "Handicap_Ceiling_Lifts"]),
])

MAX_RAW_TIMINGS = 700

# protocol name in .ir file -> (our name, address mask, command mask, bits)
PROTOCOLS = {
    "NEC": ("NEC", 0xFF, 0xFF, 12),
    "NECEXT": ("NECEXT", 0xFFFF, 0xFFFF, 12),
    "NEC42": ("NEC42", 0x1FFF, 0xFF, 12),
    "NEC42EXT": ("NEC42EXT", 0x3FFFFFF, 0xFFFF, 12),
    "SAMSUNG32": ("SAMSUNG32", 0xFF, 0xFF, 12),
    "SIRC": ("SIRC", 0x1F, 0x7F, 12),
    "SIRC15": ("SIRC", 0xFF, 0x7F, 15),
    "SIRC20": ("SIRC", 0x1FFF, 0x7F, 20),
    "RC5": ("RC5", 0x1F, 0x3F, 12),
    "RC5X": ("RC5X", 0x1F, 0x7F, 12),
    "RC6": ("RC6", 0xFF, 0xFF, 12),
    "KASEIKYO": ("KASEIKYO", 0x3FFFFFF, 0x3FF, 12),
    "RCA": ("RCA", 0xF, 0xFF, 12),
    "PIONEER": ("PIONEER", 0xFF, 0xFF, 12),
}

# Normalised button name -> ButtonId name. Anything not listed becomes an "extra" button with its original label.
BUTTONS = {}


def reg(button, *names):
    for n in names:
        BUTTONS[n] = button


reg("POWER", "power", "pwr", "poweronoff", "onoff", "standby", "powertoggle", "powerbutton", "tvpower", "stbpower")
reg("POWER_ON", "poweron", "on", "pwron")
reg("POWER_OFF", "poweroff", "off", "pwroff")
reg("MUTE", "mute", "mut", "volmute", "muting")
reg("VOL_UP", "volup", "volumeup", "vol+", "volplus", "volumeplus", "vup", "volumeinc", "+volume", "volmore", "volumemore")
reg("VOL_DOWN", "voldn", "voldown", "volumedown", "vol-", "volminus", "volumeminus", "vdown", "volumedec", "voldwn", "-volume", "volless", "volumeless")
reg("CH_UP", "chnext", "chup", "channelup", "ch+", "chplus", "chnxt", "channelnext", "chanup", "progup", "pageup", "p+", "chan+", "pup")
reg("CH_DOWN", "chprev", "chdown", "chdn", "channeldown", "ch-", "chminus", "chprv", "channelprev", "chandown", "progdown", "pagedown", "chdwn", "p-", "chan-", "pdown")
reg("OK", "ok", "enter", "select", "center", "okselect", "navok", "dpadok", "dpadcenter", "enterok", "okenter")
reg("UP", "up", "navup", "uparrow", "arrowup", "cursorup", "dpadup", "navigateup", "menuup", "cursup")
reg("DOWN", "down", "navdown", "downarrow", "arrowdown", "cursordown", "dpaddown", "navigatedown", "menudown", "cursdown")
reg("LEFT", "left", "navleft", "leftarrow", "arrowleft", "cursorleft", "dpadleft", "navigateleft", "menuleft", "cursleft")
reg("RIGHT", "right", "navright", "rightarrow", "arrowright", "cursorright", "dpadright", "navigateright", "menuright", "cursright")
reg("BACK", "back", "return", "ret", "esc")
reg("HOME", "home")
reg("MENU", "menu")
reg("EXIT", "exit", "close", "cancel")
reg("INFO", "info", "display", "disp", "osd")
reg("GUIDE", "guide", "epg")
reg("SETTINGS", "settings", "setup", "tools", "option", "options")
reg("SOURCE", "source", "input", "inputsel", "tvav", "av", "inputselect", "sourceselect")
reg("PLAY", "play", "playpause", "play/pause")
reg("PAUSE", "pause")
reg("STOP", "stop")
reg("REWIND", "rew", "rewind", "rw", "fastrewind", "rwd", "fastba", "backward", "rwnd")
reg("FORWARD", "ff", "fastforward", "fwd", "ffwd", "forward", "fastfo", "fastfwd")
reg("NEXT", "next", "skipnext", "nexttrack", "skipfwd")
reg("PREV", "prev", "previous", "skipprev", "skipprevious", "prevtrack", "skipback")
reg("RECORD", "rec", "record")
reg("EJECT", "eject", "openclose", "open/close")
reg("RED", "red")
reg("GREEN", "green")
reg("YELLOW", "yellow")
reg("BLUE", "blue")
reg("FAV", "fav", "favorite", "favourite")
reg("TEXT", "text", "ttx", "teletext", "txt")
reg("SUBTITLE", "subtitle", "sub", "subtitles", "cc", "closedcaption", "sttl")
reg("AUDIO_TRACK", "audio", "audiotrack", "lang", "language")
reg("TITLE", "title", "topmenu")
reg("ZOOM_IN", "zoomin", "zoom+", "zoom", "dzoom+", "+dzoom", "zoomup")
reg("ZOOM_OUT", "zoomout", "zoom-", "dzoom-", "-dzoom")
reg("FREEZE", "freeze")
reg("KEYSTONE_UP", "keystone+", "keystoneup")
reg("KEYSTONE_DOWN", "keystone-", "keystonedown")
reg("BASS_UP", "bassup", "bass+")
reg("BASS_DOWN", "bassdown", "bassdn", "bass-")
reg("TREBLE_UP", "trebleup", "treble+")
reg("TREBLE_DOWN", "trebledown", "trebledn", "treble-")
reg("SURROUND", "surround")
reg("EQ", "eq", "equalizer")
reg("INPUT_AUX", "aux")
reg("INPUT_BT", "bluetooth", "bt")
reg("INPUT_OPTICAL", "optical", "opt")
reg("FAN_SPEED", "speed", "fanspeed", "fan")
reg("FAN_SPEED_UP", "speedup", "speed+", "fanup", "faster", "fan+", "increase")
reg("FAN_SPEED_DOWN", "speeddown", "speed-", "fandown", "fandn", "slower", "fan-", "decrease")
reg("FAN_OSC", "swing", "osc", "oscillate", "oscillation", "rotate", "rotation", "oscilate")
reg("FAN_TIMER", "timer")
reg("FAN_MODE", "mode")
reg("LIGHT", "light", "lamp")
reg("TEMP_UP", "temp+", "tempup", "heatup", "temperatureup")
reg("TEMP_DOWN", "temp-", "tempdown", "heatdown", "temperaturedown")
reg("AC_MODE", "acmode")
reg("AC_SWING", "acswing")
reg("AC_SLEEP", "sleep")
reg("AC_TURBO", "turbo", "powerful", "boost")
for d in range(10):
    reg("NUM_%d" % d, str(d), "num%d" % d, "digit%d" % d, "button%d" % d, "key%d" % d)


def normalise(name):
    n = re.sub(r"[^a-z0-9+\-/]", "", name.lower())
    return n


def button_for(name, category):
    n = normalise(name)
    if category == "AC":
        # In air conditioners the generic words mean the AC functions.
        ac = {"mode": "AC_MODE", "swing": "AC_SWING", "sleep": "AC_SLEEP", "timer": "AC_TIMER", "fan": "AC_FAN",
              "speed": "AC_FAN", "fanspeed": "AC_FAN", "turbo": "AC_TURBO", "up": "TEMP_UP", "down": "TEMP_DOWN",
              "temp+": "TEMP_UP", "temp-": "TEMP_DOWN", "tempup": "TEMP_UP", "tempdown": "TEMP_DOWN"}
        if n in ac:
            return ac[n]
    return BUTTONS.get(n)


def le_value(text):
    if not text:
        return 0
    value = 0
    for i, h in enumerate(text.split()[:4]):
        try:
            value |= int(h, 16) << (8 * i)
        except ValueError:
            return 0
    return value


def parse_blocks(text):
    blocks, cur = [], {}
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            if cur:
                blocks.append(cur)
                cur = {}
            continue
        if ":" not in line:
            continue
        k, v = line.split(":", 1)
        cur[k.strip().lower()] = v.strip()
    if cur:
        blocks.append(cur)
    return blocks


def spec_for(block):
    t = block.get("type", "").lower()
    if t == "raw":
        try:
            freq = int(block.get("frequency", "38000"))
            data = [int(x) for x in block.get("data", "").split()]
        except ValueError:
            return None
        if len(data) < 2 or len(data) > MAX_RAW_TIMINGS or any(x <= 0 for x in data):
            return None
        if not 20000 <= freq <= 60000:
            freq = 38000
        return "RAW;%d;%s" % (freq, " ".join(map(str, data)))
    if t == "parsed":
        proto = PROTOCOLS.get(block.get("protocol", "").upper())
        if not proto:
            return None
        name, amask, cmask, bits = proto
        a = le_value(block.get("address")) & amask
        c = le_value(block.get("command")) & cmask
        return "%s;%x;%x;%d" % (name, a, c, bits)
    return None


def pretty_label(name):
    s = name.replace("_", " ").strip()
    return s[:1].upper() + s[1:] if s else name


def parse_file(path, category):
    try:
        text = open(path, encoding="utf-8", errors="ignore").read()
    except OSError:
        return None
    commands, extras = OrderedDict(), OrderedDict()
    for b in parse_blocks(text):
        name = b.get("name")
        if not name:
            continue
        spec = spec_for(b)
        if spec is None:
            continue
        button = button_for(name, category)
        if button:
            commands.setdefault(button, spec)
        else:
            label = pretty_label(name)[:24]
            if label not in extras and label.upper() not in {k for k in extras}:
                extras[label] = spec
    if not commands and not extras:
        return None
    return commands, extras


def family(spec):
    """(protocol, address) without the command: same device family."""
    parts = spec.split(";")
    if parts[0] == "RAW":
        return None
    return parts[0], parts[1]


def clean_model(stem, brand):
    s = stem.replace("_", " ").strip()
    if s.lower().startswith(brand.lower()):
        s = s[len(brand):].strip(" -_")
    return s or stem.replace("_", " ")


def compatible(profile, cmds, extras):
    """True when merging a remote into the profile cannot put a wrong code on any button."""
    used = {}
    for k, v in profile["cmds"].items():
        used.setdefault(v, k)
    for k, v in cmds.items():
        if k in profile["cmds"] and profile["cmds"][k] != v:
            return False
        if v in used and used[v] != k:
            return False
    for k, v in extras.items():
        if k in profile["extras"] and profile["extras"][k] != v:
            return False
    return True


def build_category(root, category, dirs):
    brands = defaultdict(list)  # brand -> list of (model, commands, extras)
    for d in dirs:
        base = os.path.join(root, d)
        if not os.path.isdir(base):
            continue
        for dirpath, _, files in os.walk(base):
            rel = os.path.relpath(dirpath, base)
            for f in sorted(files):
                if not f.endswith(".ir"):
                    continue
                if rel == ".":
                    brand = d.replace("_", " ")
                else:
                    brand = rel.split(os.sep)[0].replace("_", " ")
                parsed = parse_file(os.path.join(dirpath, f), category)
                if not parsed:
                    continue
                brands[brand].append((clean_model(os.path.splitext(f)[0], brand), parsed[0], parsed[1]))

    out = []
    for brand in sorted(brands, key=str.lower):
        entries = brands[brand]
        # Each source remote becomes (or joins) a profile. Two remotes are merged only when they agree on every
        # button they both have and never use one code for two different buttons. Remotes that merely share a
        # power code (very common) stay separate, otherwise arrows from one model end up mixed with another.
        profiles = []  # each: dict(cmds, extras, models, key)
        for model, cmds, extras in sorted(entries, key=lambda e: -(len(e[1]) + len(e[2]))):
            key = cmds.get("POWER") or cmds.get("POWER_ON") or next(iter(cmds.values()), None) or next(iter(extras.values()))
            target = None
            for p in profiles:
                if p["key"] == key and compatible(p, cmds, extras):
                    target = p
                    break
            if target is None:
                profiles.append({"cmds": OrderedDict(cmds), "extras": OrderedDict(extras), "models": [model], "key": key,
                                 "stem": model})
            else:
                for k, v in cmds.items():
                    target["cmds"].setdefault(k, v)
                for k, v in extras.items():
                    target["extras"].setdefault(k, v)
                target["models"].append(model)
        profiles.sort(key=lambda p: (-len(p["models"]), -(len(p["cmds"]) + len(p["extras"]))))
        for p in profiles:
            cmds, extras = p["cmds"], p["extras"]
            if category != "AC" and len(extras) > 40:
                extras = OrderedDict(list(extras.items())[:40])
            # Stable id: the same remote keeps its id when the database is rebuilt.
            digest = hashlib.sha1((category + "|" + brand + "|" + p["stem"]).encode("utf-8")).hexdigest()[:8]
            pid = "%s_%s" % (category.lower(), digest)
            out.append("P\t%s\t%s\t%s\t%d" % (pid, brand, "|".join(p["models"][:12]), len(p["models"])))
            for k, v in cmds.items():
                out.append("C\t%s\t%s" % (k, v))
            for k, v in extras.items():
                out.append("X\t%s\t%s" % (k, v))
    nprofiles = sum(1 for l in out if l.startswith("P\t"))
    pid = nprofiles
    return "\n".join(out) + "\n", len(brands), pid


def main():
    if len(sys.argv) != 3:
        print(__doc__)
        sys.exit(1)
    root, outdir = sys.argv[1], sys.argv[2]
    os.makedirs(outdir, exist_ok=True)
    total = 0
    for category, dirs in SOURCES.items():
        text, nbrands, nprofiles = build_category(root, category, dirs)
        path = os.path.join(outdir, category + ".txt")
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(text)
        total += len(text)
        print("%-10s brands=%-4d profiles=%-5d size=%dKB" % (category, nbrands, nprofiles, len(text) // 1024))
    print("total %dKB" % (total // 1024))


if __name__ == "__main__":
    main()
