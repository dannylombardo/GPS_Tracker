"""Builds the drive map's two basemap styles from OpenFreeMap's "Liberty" style.

    python3 tools/map-style/make_styles.py

liberty.json is a copy of https://github.com/hyperknot/openfreemap-styles
(styles/liberty/style.json, BSD-3 licence). This recolours it in a soft, Google-Maps-like
palette, light and dark, drops the clutter that fights with a drawn route (shop and
restaurant icons, one-way arrows, 3D buildings, the shaded-relief raster), and writes
app/src/main/assets/map/light.json and dark.json. Tiles, fonts and icons still come from
tiles.openfreemap.org, which needs no account or key.

It also writes satellite.json: Esri World Imagery photos (no key) with OpenFreeMap's
street names, highway numbers and place names drawn on top in white, like a hybrid map.
"""
import copy
import json
import os
import re

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "map")
DOMAIN = "tiles.openfreemap.org"

LIGHT = {
    "land": "#F5F5F2",
    "urban": "rgba(232,232,228,0.55)",
    "park": "#CDEAC5",
    "wood": "#D4ECCB",
    "grass": "#D8EFD1",
    "pitch": "#D3EBCB",
    "cemetery": "#D9EAD3",
    "hospital": "#FBE6E6",
    "school": "#F1EEE6",
    "ice": "#F2F6F9",
    "sand": "#F4EED9",
    "water": "#9CC3F5",
    "aeroway": "#E8EAED",
    "runway": "#FFFFFF",
    "building": "#E8E9EC",
    "building_edge": "#DADCE0",
    "minor": "#FFFFFF",
    "minor_casing": "#E0E2E6",
    "major": "#FFFFFF",
    "major_casing": "#D2D5DA",
    "motorway": "#FCDF8E",
    "motorway_casing": "#EDBF55",
    "path": "#FFFFFF",
    "path_casing": "#E3E5E8",
    "rail": "#C9CCD1",
    "boundary": "#9AA0A6",
    "label": "#5F6368",
    "place": "#3C4043",
    "water_label": "#4A7CBA",
    "road_label": "#5F6368",
    "shield_text": "#3C4043",
    "halo": "#FFFFFF",
}

DARK = {
    "land": "#1D2025",
    "urban": "rgba(42,45,51,0.6)",
    "park": "#1E3527",
    "wood": "#1F3427",
    "grass": "#213629",
    "pitch": "#203427",
    "cemetery": "#22332A",
    "hospital": "#36272A",
    "school": "#2B2B29",
    "ice": "#2A2F35",
    "sand": "#302D27",
    "water": "#0F2C48",
    "aeroway": "#292C32",
    "runway": "#3A3E45",
    "building": "#292C32",
    "building_edge": "#33373E",
    "minor": "#33373E",
    "minor_casing": "#2A2D33",
    "major": "#454A53",
    "major_casing": "#30343A",
    "motorway": "#6E6142",
    "motorway_casing": "#4E4530",
    "path": "#2E3238",
    "path_casing": "#25282D",
    "rail": "#3A3E45",
    "boundary": "#5F6368",
    "label": "#9AA0A6",
    "place": "#C8CBD0",
    "water_label": "#5F8FC4",
    "road_label": "#C4C7CC",
    "shield_text": "#E8EAED",
    "halo": "#1D2025",
}

DROP = re.compile(r"^(natural_earth|building-3d|poi_r\d+|road_one_way_arrow.*|road_area_pattern|landcover_wetland|.*_hatching)$")


def road_colors(layer_id, c):
    """(line-color) for a road, rail or path layer, or None when it isn't one."""
    casing = layer_id.endswith("_casing")
    if "rail" in layer_id:
        return c["rail"]
    if "path_pedestrian" in layer_id:
        return c["path_casing"] if casing else c["path"]
    if "motorway" in layer_id and "link" not in layer_id:
        return c["motorway_casing"] if casing else c["motorway"]
    if "motorway_link" in layer_id:
        return c["motorway_casing"] if casing else c["motorway"]
    if any(k in layer_id for k in ("trunk_primary", "secondary_tertiary", "_link")):
        return c["major_casing"] if casing else c["major"]
    if any(k in layer_id for k in ("minor", "street", "service_track")):
        return c["minor_casing"] if casing else c["minor"]
    return None


def recolor(layer, c):
    lid = layer["id"]
    paint = layer.setdefault("paint", {})
    t = layer["type"]

    def fill(color):
        paint["fill-color"] = color
        paint.pop("fill-outline-color", None)
        paint.pop("fill-pattern", None)

    if t == "background":
        paint["background-color"] = c["land"]
    elif lid == "park":
        fill(c["park"])
        paint["fill-opacity"] = 1
    elif lid == "park_outline":
        layer["layout"] = {"visibility": "none"}
    elif lid == "landuse_residential":
        fill(c["urban"])
    elif lid == "landcover_wood":
        fill(c["wood"])
        paint["fill-opacity"] = 1
    elif lid == "landcover_grass":
        fill(c["grass"])
        paint["fill-opacity"] = 1
    elif lid in ("landuse_pitch", "landuse_track"):
        fill(c["pitch"])
    elif lid == "landuse_cemetery":
        fill(c["cemetery"])
    elif lid == "landuse_hospital":
        fill(c["hospital"])
    elif lid == "landuse_school":
        fill(c["school"])
    elif lid == "landcover_ice":
        fill(c["ice"])
    elif lid == "landcover_sand":
        fill(c["sand"])
    elif lid == "water":
        fill(c["water"])
        paint["fill-opacity"] = 1
    elif lid.startswith("waterway") and t == "line":
        paint["line-color"] = c["water"]
    elif lid == "aeroway_fill":
        fill(c["aeroway"])
    elif lid.startswith("aeroway") and t == "line":
        paint["line-color"] = c["runway"]
    elif lid == "building":
        paint["fill-color"] = c["building"]
        paint["fill-outline-color"] = c["building_edge"]
        layer.pop("maxzoom", None)
    elif lid.startswith("boundary"):
        paint["line-color"] = c["boundary"]
    elif t == "line" and layer.get("source-layer") == "transportation":
        color = road_colors(lid, c)
        if color:
            paint["line-color"] = color
            paint.pop("line-opacity", None) if lid.startswith("tunnel") else None
            if lid.startswith("tunnel"):
                paint["line-opacity"] = 0.6
    elif t == "symbol":
        sl = layer.get("source-layer")
        if sl in ("water_name", "waterway"):
            paint["text-color"] = c["water_label"]
        elif sl == "place":
            paint["text-color"] = c["place"] if lid.startswith(("label_city", "label_town", "label_country")) else c["label"]
            layer.get("layout", {}).pop("icon-image", None)
        elif sl == "transportation_name" and "shield" in lid:
            shield(layer, c)
            return
        elif sl == "transportation_name":
            paint["text-color"] = c["road_label"]
        else:
            paint["text-color"] = c["label"]
        if "text-field" in layer.get("layout", {}):
            paint["text-halo-color"] = c["halo"]
            paint["text-halo-width"] = 1.2
            paint["text-halo-blur"] = 0


def shield(layer, c):
    """Highway numbers in a small rounded pill, like Google Maps: plain text, no halo.

    The pill image ("road-shield", light or dark) is drawn by the app at the screen's
    density and stretches to fit the number (see RouteMap.kt)."""
    layout = layer["layout"]
    layout["icon-image"] = "road-shield"
    layout["icon-text-fit"] = "both"
    layout["icon-text-fit-padding"] = [1, 4, 1, 4]
    layout["icon-rotation-alignment"] = "viewport"
    layout["text-font"] = ["Noto Sans Regular"]
    layout["text-size"] = 11
    layout["text-letter-spacing"] = 0.02
    layer["paint"] = {"text-color": c["shield_text"]}


def build(base, c, name):
    style = copy.deepcopy(base)
    style["name"] = name
    style["sources"] = {
        "openmaptiles": {
            "type": "vector",
            "url": f"https://{DOMAIN}/planet",
            "attribution": "OpenFreeMap © OpenMapTiles © OpenStreetMap contributors",
        }
    }
    style["glyphs"] = f"https://{DOMAIN}/fonts/{{fontstack}}/{{range}}.pbf"
    style["sprite"] = f"https://{DOMAIN}/sprites/ofm_f384/ofm"
    layers = []
    for layer in style["layers"]:
        if DROP.match(layer["id"]):
            continue
        recolor(layer, c)
        layers.append(layer)
    style["layers"] = layers
    text = json.dumps(style, separators=(",", ":"))
    assert "__TILEJSON_DOMAIN__" not in text
    return text


SATELLITE_TILES = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
SATELLITE = dict(DARK, place="#FFFFFF", label="#F1F3F4", road_label="#FFFFFF", water_label="#C6DCF5", halo="rgba(0,0,0,0.75)")
# Only names go on top of the photos; drawn roads and areas would hide what the photo shows.
SATELLITE_KEEP = re.compile(r"^(highway-name-.*|highway-shield-.*|road_shield_us|label_.*|water_name_.*|waterway_line_label)$")


def build_satellite(base):
    style = json.loads(build(base, SATELLITE, "Drive map satellite"))
    style["sources"]["satellite"] = {
        "type": "raster",
        "tiles": [SATELLITE_TILES],
        "tileSize": 256,
        "maxzoom": 19,
        "attribution": "Esri, Maxar, Earthstar Geographics",
    }
    labels = [l for l in style["layers"] if SATELLITE_KEEP.match(l["id"])]
    for layer in labels:
        paint = layer.get("paint", {})
        if "text-halo-color" in paint:
            paint["text-halo-width"] = 1.5
    style["layers"] = [
        {"id": "background", "type": "background", "paint": {"background-color": "#1B1F1A"}},
        {"id": "satellite", "type": "raster", "source": "satellite", "paint": {"raster-fade-duration": 150}},
    ] + labels
    return json.dumps(style, separators=(",", ":"))


if __name__ == "__main__":
    with open(os.path.join(HERE, "liberty.json")) as f:
        base = json.load(f)
    os.makedirs(OUT, exist_ok=True)
    for file, palette, name in (("light.json", LIGHT, "Drive map light"), ("dark.json", DARK, "Drive map dark")):
        with open(os.path.join(OUT, file), "w") as f:
            f.write(build(base, palette, name))
        print("wrote", file)
    with open(os.path.join(OUT, "satellite.json"), "w") as f:
        f.write(build_satellite(base))
    print("wrote satellite.json")
