#!/usr/bin/env python3
"""A small stand-in for Home Assistant, for testing HomeCtrl without a real server: synthetic entities, areas
and dashboards over its REST and WebSocket APIs (the parts HomeCtrl uses). Standard library only.

    python3 -I scripts/mock-ha.py [port]          # default 18123, bound to 127.0.0.1 only

The emulator reaches it at http://10.0.2.2:<port>. Sign in with the long-lived token "test-token", or through
the browser (the sign-in page has one button that signs you in at once).
"""
import asyncio
import base64
import hashlib
import json
import os
import struct
import sys
import time
import urllib.parse

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 18123
TOKEN = "test-token"
ACCESS = {TOKEN}
CODES = {}
NOW = time.time()


def ent(eid, state, **attrs):
    return eid, {"s": state, "a": attrs, "lc": NOW - 600, "lu": NOW - 60}


STATES = dict([
    ent("light.kitchen", "on", friendly_name="Kitchen light", brightness=180, supported_color_modes=["color_temp", "hs"], color_mode="hs", hs_color=[30, 80], min_color_temp_kelvin=2000, max_color_temp_kelvin=6500, color_temp_kelvin=3000, supported_features=4, effect_list=["Rainbow", "Candle"]),
    ent("light.desk", "off", friendly_name="Desk lamp", supported_color_modes=["brightness"]),
    ent("switch.coffee", "off", friendly_name="Coffee machine"),
    ent("cover.living_blinds", "open", friendly_name="Living room blinds", current_position=60, supported_features=15, device_class="blind"),
    ent("climate.hvac", "heat", friendly_name="Thermostat", temperature=21.0, current_temperature=19.5, min_temp=7, max_temp=30, target_temp_step=0.5, hvac_modes=["off", "heat", "cool", "auto"], preset_modes=["home", "away", "eco"], preset_mode="home", supported_features=17),
    ent("lock.front_door", "locked", friendly_name="Front door", supported_features=1),
    ent("media_player.living_room", "playing", friendly_name="Living room speaker", media_title="Test tone", media_artist="HomeCtrl", volume_level=0.4, is_volume_muted=False, supported_features=152511, source_list=["Radio", "TV"], source="Radio"),
    ent("sensor.outside_temperature", "8.4", friendly_name="Outside temperature", unit_of_measurement="°C", device_class="temperature", state_class="measurement"),
    ent("sensor.kitchen_temperature", "21.2", friendly_name="Kitchen temperature", unit_of_measurement="°C", device_class="temperature", state_class="measurement"),
    ent("sensor.phone_battery", "15", friendly_name="Remote battery", unit_of_measurement="%", device_class="battery"),
    ent("binary_sensor.hall_motion", "off", friendly_name="Hall motion", device_class="motion"),
    ent("weather.home", "partlycloudy", friendly_name="Home", temperature=8.4, temperature_unit="°C", humidity=81, pressure=1012, pressure_unit="hPa", wind_speed=14, wind_speed_unit="km/h", supported_features=3),
    ent("alarm_control_panel.security", "disarmed", friendly_name="Alarm", code_format="number", supported_features=63),
    ent("vacuum.robot", "docked", friendly_name="Robot", battery_level=100, fan_speed="standard", fan_speed_list=["quiet", "standard", "max"], supported_features=14204),
    ent("input_number.volume", "30", friendly_name="Volume", min=0, max=100, step=5, mode="slider"),
    ent("input_select.mode", "Day", friendly_name="House mode", options=["Day", "Night", "Away"]),
    ent("scene.movie", "2026-12-14T20:00:00+00:00", friendly_name="Movie night"),
    ent("script.goodnight", "off", friendly_name="Good night"),
    ent("automation.lights_at_sunset", "on", friendly_name="Lights at sunset"),
    ent("camera.demo", "idle", friendly_name="Front camera"),
    ent("person.sam", "home", friendly_name="Sam"),
    ent("update.core", "on", friendly_name="Home Assistant Core", installed_version="2026.12.0", latest_version="2026.12.1", supported_features=1),
    ent("todo.shopping_list", "2", friendly_name="Shopping list"),
    ent("calendar.home", "off", friendly_name="Home calendar"),
    ent("sun.sun", "above_horizon", friendly_name="Sun"),
    # A Bambu Lab printer with an AMS (ha-bambulab's entities, found by device and translation key).
    ent("sensor.x1c_nozzle_temperature", "219.6", friendly_name="X1C Nozzle", unit_of_measurement="°C"),
    ent("number.x1c_nozzle_target", "220", friendly_name="X1C Nozzle target", unit_of_measurement="°C"),
    ent("sensor.x1c_bed_temperature", "54.8", friendly_name="X1C Bed", unit_of_measurement="°C"),
    ent("number.x1c_bed_target", "55", friendly_name="X1C Bed target", unit_of_measurement="°C"),
    ent("sensor.x1c_chamber_temperature", "31", friendly_name="X1C Chamber", unit_of_measurement="°C"),
    ent("sensor.x1c_print_progress", "42", friendly_name="X1C Progress", unit_of_measurement="%"),
    ent("sensor.x1c_remaining_time", "83", friendly_name="X1C Remaining", unit_of_measurement="min"),
    ent("sensor.x1c_end_time", "2026-12-15T20:30:00+00:00", friendly_name="X1C End time", device_class="timestamp"),
    ent("sensor.x1c_print_status", "running", friendly_name="X1C Status"),
    ent("sensor.x1c_current_stage", "printing", friendly_name="X1C Stage"),
    ent("sensor.x1c_current_layer", "120", friendly_name="X1C Layer"),
    ent("sensor.x1c_total_layer_count", "300", friendly_name="X1C Layers"),
    ent("light.x1c_chamber_light", "on", friendly_name="X1C Chamber light"),
    ent("fan.x1c_chamber_fan", "on", friendly_name="X1C Chamber fan", percentage=40),
    ent("sensor.x1c_chamber_fan_speed", "40", friendly_name="X1C Chamber fan speed", unit_of_measurement="%"),
    ent("sensor.x1c_cooling_fan_speed", "100", friendly_name="X1C Cooling fan speed", unit_of_measurement="%"),
    ent("select.x1c_printing_speed", "standard", friendly_name="X1C Speed", options=["silent", "standard", "sport", "ludicrous"]),
    ent("button.x1c_pause", "unknown", friendly_name="X1C Pause"),
    ent("button.x1c_resume", "unavailable", friendly_name="X1C Resume"),
    ent("button.x1c_stop", "unknown", friendly_name="X1C Stop"),
    ent("binary_sensor.x1c_hms_errors", "on", friendly_name="X1C HMS", Count=1, **{"1-Error": "The AMS filament ran out.", "1-Severity": "Common", "1-Code": "HMS_0700_2000_0002_0001", "1-Wiki": "https://wiki.bambulab.com/en/x1/troubleshooting/hmscode/0700_2000_0002_0001"}),
    ent("binary_sensor.x1c_print_error", "off", friendly_name="X1C Print error"),
    ent("sensor.x1c_printable_objects", "3", friendly_name="X1C Objects", objects={"101": "Benchy", "102": "Cube", "103": "Clip"}),
    ent("sensor.x1c_skipped_objects", "0", friendly_name="X1C Skipped", objects=[]),
    ent("image.x1c_pick_image", "2026-12-15T10:00:00+00:00", friendly_name="X1C Pick image"),
    ent("image.x1c_cover_image", "2026-12-15T10:00:00+00:00", friendly_name="X1C Cover", entity_picture="/api/camera_proxy/camera.demo"),
    ent("sensor.ams_1_humidity_index", "2", friendly_name="AMS Humidity"),
    ent("sensor.ams_1_temperature", "26.4", friendly_name="AMS Temperature", unit_of_measurement="°C"),
    ent("sensor.ams_1_tray_1", "PLA Basic", friendly_name="AMS Tray 1", slot=1, color="#F44336FF", type="PLA", name="PLA Basic", remain_enabled=True, remain=72, active=True),
    ent("sensor.ams_1_tray_2", "PETG", friendly_name="AMS Tray 2", slot=2, color="#2196F3FF", type="PETG", name="PETG HF", remain_enabled=True, remain=35),
    ent("sensor.ams_1_tray_3", "PLA Matte", friendly_name="AMS Tray 3", slot=3, color="#FFFFFFFF", type="PLA", name="PLA Matte", remain_enabled=True, remain=90),
    ent("sensor.ams_1_tray_4", "Empty", friendly_name="AMS Tray 4", slot=4, empty=True, type="Empty", color="#00000000"),
    # A Chromecast with Google TV and an Android TV remote.
    ent("media_player.chromecast", "playing", friendly_name="Chromecast", app_name="YouTube", supported_features=152463),
    ent("remote.android_tv", "on", friendly_name="Android TV", supported_features=4),
    ent("media_player.android_tv", "on", friendly_name="Android TV", volume_level=0.3, supported_features=152463),
    # A Dreame vacuum with its map camera (calibration and rooms as Tasshack's integration has them).
    ent("vacuum.dreame", "docked", friendly_name="Dreame", status="charging_completed", battery_level=100, fan_speed="standard", fan_speed_list=["silent", "standard", "strong", "turbo"], supported_features=14204, cleaned_area=12, cleaning_time=18),
    ent("camera.dreame_map", "idle", friendly_name="Dreame map", calibration_points=[{"vacuum": {"x": 0, "y": 0}, "map": {"x": 0, "y": 300}}, {"vacuum": {"x": 8000, "y": 0}, "map": {"x": 400, "y": 300}}, {"vacuum": {"x": 0, "y": 6000}, "map": {"x": 0, "y": 0}}],
        rooms={"1": {"name": "Kitchen", "x0": 200, "y0": 3200, "x1": 3800, "y1": 5800}, "2": {"name": "Living room", "x0": 4200, "y0": 200, "x1": 7800, "y1": 5800}, "3": {"name": "Hall", "x0": 200, "y0": 200, "x1": 3800, "y1": 2800}}),
    ent("select.dreame_water_volume", "medium", friendly_name="Dreame Water volume", options=["low", "medium", "high"]),
])
AREAS = [
    {"area_id": "kitchen", "name": "Kitchen", "icon": "mdi:silverware-fork-knife", "floor_id": "ground", "temperature_entity_id": "sensor.kitchen_temperature"},
    {"area_id": "living_room", "name": "Living room", "icon": "mdi:sofa", "floor_id": "ground"},
    {"area_id": "office", "name": "Office", "icon": "mdi:desk", "floor_id": "first"},
]
FLOORS = [{"floor_id": "ground", "name": "Ground floor", "level": 0}, {"floor_id": "first", "name": "First floor", "level": 1}]
DEVICES = [{"id": "dev_hue", "name": "Hue bridge", "area_id": "office"}, {"id": "dev_vac", "name": "Robot vacuum", "area_id": None},
           {"id": "dev_x1c", "name": "X1C", "area_id": "office", "manufacturer": "Bambu Lab", "model": "X1C"},
           {"id": "dev_ams", "name": "AMS 1", "area_id": "office", "manufacturer": "Bambu Lab", "model": "AMS"},
           {"id": "dev_dreame", "name": "Dreame", "area_id": None, "manufacturer": "Dreametech", "model": "r2338"}]
REG = [
    {"ei": "light.kitchen", "ai": "kitchen"}, {"ei": "sensor.kitchen_temperature", "ai": "kitchen"}, {"ei": "switch.coffee", "ai": "kitchen"},
    {"ei": "cover.living_blinds", "ai": "living_room"}, {"ei": "media_player.living_room", "ai": "living_room"}, {"ei": "climate.hvac", "ai": "living_room"},
    {"ei": "light.desk", "di": "dev_hue"}, {"ei": "vacuum.robot", "di": "dev_vac"}, {"ei": "sensor.phone_battery", "di": "dev_vac"},
    {"ei": "vacuum.dreame", "di": "dev_dreame"}, {"ei": "camera.dreame_map", "di": "dev_dreame"}, {"ei": "select.dreame_water_volume", "di": "dev_dreame"},
] + [{"ei": e, "di": d, "pl": "bambu_lab", "tk": k} for e, d, k in [
    ("sensor.x1c_nozzle_temperature", "dev_x1c", "nozzle_temp"), ("number.x1c_nozzle_target", "dev_x1c", "target_nozzle_temperature"),
    ("sensor.x1c_bed_temperature", "dev_x1c", "bed_temp"), ("number.x1c_bed_target", "dev_x1c", "target_bed_temperature"),
    ("sensor.x1c_chamber_temperature", "dev_x1c", "chamber_temp"), ("sensor.x1c_print_progress", "dev_x1c", "print_progress"),
    ("sensor.x1c_remaining_time", "dev_x1c", "remaining_time"), ("sensor.x1c_end_time", "dev_x1c", "end_time"), ("sensor.x1c_print_status", "dev_x1c", "print_status"),
    ("sensor.x1c_current_stage", "dev_x1c", "stage"), ("sensor.x1c_current_layer", "dev_x1c", "current_layer"), ("sensor.x1c_total_layer_count", "dev_x1c", "total_layers"),
    ("light.x1c_chamber_light", "dev_x1c", "chamber_light"), ("fan.x1c_chamber_fan", "dev_x1c", "chamber_fan"), ("sensor.x1c_chamber_fan_speed", "dev_x1c", "chamber_fan_speed"),
    ("sensor.x1c_cooling_fan_speed", "dev_x1c", "cooling_fan_speed"), ("select.x1c_printing_speed", "dev_x1c", "printing_speed"),
    ("button.x1c_pause", "dev_x1c", "pause"), ("button.x1c_resume", "dev_x1c", "resume"), ("button.x1c_stop", "dev_x1c", "stop"),
    ("binary_sensor.x1c_hms_errors", "dev_x1c", "hms_errors"), ("binary_sensor.x1c_print_error", "dev_x1c", "print_error"),
    ("sensor.x1c_printable_objects", "dev_x1c", "printable_objects"), ("sensor.x1c_skipped_objects", "dev_x1c", "skipped_objects"),
    ("image.x1c_pick_image", "dev_x1c", "pick_image"), ("image.x1c_cover_image", "dev_x1c", "cover_image"),
    ("sensor.ams_1_humidity_index", "dev_ams", "humidity_index"), ("sensor.ams_1_temperature", "dev_ams", "ams_temp"),
    ("sensor.ams_1_tray_1", "dev_ams", "tray"), ("sensor.ams_1_tray_2", "dev_ams", "tray"), ("sensor.ams_1_tray_3", "dev_ams", "tray"), ("sensor.ams_1_tray_4", "dev_ams", "tray"),
]]
TODO = [{"uid": "1", "summary": "Milk", "status": "needs_action"}, {"uid": "2", "summary": "Bread", "status": "completed"}]
NOTIFICATIONS = {"welcome": {"notification_id": "welcome", "title": "Welcome", "message": "This is a **test** notification from the mock.", "created_at": "2026-12-15T09:00:00+00:00"}}
DASHBOARD = {
    "title": "Test",
    "views": [
        {"title": "Home", "path": "home", "type": "sections", "badges": [{"type": "entity", "entity": "person.sam"}, {"type": "entity", "entity": "sensor.outside_temperature"}],
         "sections": [
             {"type": "grid", "cards": [
                 {"type": "heading", "heading": "Living room", "icon": "mdi:sofa"},
                 {"type": "tile", "entity": "light.kitchen", "features": [{"type": "light-brightness"}]},
                 {"type": "tile", "entity": "cover.living_blinds"},
                 {"type": "tile", "entity": "lock.front_door"},
                 {"type": "tile", "entity": "switch.coffee"},
                 {"type": "thermostat", "entity": "climate.hvac"},
             ]},
             {"type": "grid", "cards": [
                 {"type": "heading", "heading": "More"},
                 {"type": "media-control", "entity": "media_player.living_room"},
                 {"type": "weather-forecast", "entity": "weather.home", "show_forecast": True},
                 {"type": "entities", "title": "Helpers", "entities": ["input_number.volume", "input_select.mode", "script.goodnight", {"type": "divider"}, "automation.lights_at_sunset"]},
                 {"type": "gauge", "entity": "sensor.outside_temperature", "min": -10, "max": 40, "severity": {"green": 0, "yellow": 25, "red": 35}},
                 {"type": "markdown", "content": "## Hello {{ states('sensor.outside_temperature') }} °C\n**Markdown** with a [link](https://example.org)."},
                 {"type": "custom:mushroom-light-card", "entity": "light.desk"},
             ]},
         ]},
        {"title": "Masonry", "path": "masonry", "cards": [
            {"type": "glance", "entities": ["light.kitchen", "light.desk", "binary_sensor.hall_motion", "sensor.phone_battery"]},
            {"type": "button", "entity": "light.desk"},
            {"type": "alarm-panel", "entity": "alarm_control_panel.security"},
            {"type": "history-graph", "entities": ["sensor.outside_temperature"]},
            {"type": "todo-list", "entity": "todo.shopping_list"},
            {"type": "conditional", "conditions": [{"condition": "state", "entity": "light.kitchen", "state": "on"}], "card": {"type": "markdown", "content": "The kitchen light is **on**."}},
            {"type": "picture-entity", "entity": "camera.demo"},
        ]},
        {"title": "Custom", "path": "custom", "cards": [
            {"type": "custom:ha-bambulab-print_status-card", "printer": "dev_x1c"},
            {"type": "custom:ha-bambulab-print_status-card", "printer": "dev_x1c", "style": "simple"},
            {"type": "custom:ha-bambulab-print_status-card", "printer": "MOCK", "style": "minimal", "show_percentage": True},
            {"type": "custom:ha-bambulab-print_control-card", "printer": "dev_x1c"},
            {"type": "custom:ha-bambulab-ams-card", "ams": "dev_ams", "subtitle": "AMS 1"},
            {"type": "custom:ha-bambulab-ams-graphic-card", "ams": "dev_ams"},
            {"type": "custom:ha-bambulab-ams-gauge-card", "ams": "dev_ams"},
            {"type": "custom:ha-bambulab-spool-card", "spool": "dev_ams", "tray": 2},
            {"type": "custom:ha-bambulab-error-card", "printer": "dev_x1c", "title": "Printer errors"},
            {"type": "custom:ha-bambulab-skip_objects-card", "printer": "dev_x1c"},
            {"type": "custom:ha-bambulab-filament-inventory-card"},
            {"type": "custom:xiaomi-vacuum-map-card", "entity": "vacuum.dreame", "vacuum_platform": "Tasshack/dreame-vacuum", "map_source": {"camera": "camera.dreame_map"}, "title": "Dreame"},
            {"type": "custom:ccwgtv-remote-card", "title": "Chromecast", "up": {"domain": "remote", "service": "send_command", "service_data": {"entity_id": "remote.android_tv", "command": "DPAD_UP"}},
             "home": {"domain": "remote", "service": "send_command", "service_data": {"entity_id": "remote.android_tv", "command": "HOME"}},
             "volume_up": {"domain": "media_player", "service": "volume_up", "service_data": {"entity_id": "media_player.chromecast"}}},
            {"type": "custom:android-tv-card", "title": "Android TV", "remote_id": "remote.android_tv", "media_player_id": "media_player.android_tv",
             "rows": [["back", "power", "home", "keyboard"], ["dpad"], ["volume_buttons"], ["youtube", "netflix", "slider"], ["touchpad"]]},
        ]},
        {"title": "Sub", "path": "sub", "subview": True, "cards": [{"type": "tile", "entity": "vacuum.robot"}]},
    ],
}
PANELS = {
    "lovelace": {"component_name": "lovelace", "url_path": "lovelace", "title": None, "icon": None, "config": {"mode": "storage"}},
    "home": {"component_name": "home", "url_path": "home", "title": "home", "icon": "mdi:home"},
    "energy": {"component_name": "energy", "url_path": "energy", "title": "energy", "icon": "mdi:lightning-bolt"},
    "map": {"component_name": "map", "url_path": "map", "title": "map", "icon": "mdi:tooltip-account"},
    "logbook": {"component_name": "logbook", "url_path": "logbook", "title": "logbook", "icon": "mdi:format-list-bulleted-type"},
    "history": {"component_name": "history", "url_path": "history", "title": "history", "icon": "mdi:chart-box"},
    "todo": {"component_name": "todo", "url_path": "todo", "title": "todo", "icon": "mdi:clipboard-list"},
    "config": {"component_name": "config", "url_path": "config", "title": "config", "icon": "mdi:cog"},
}
PNG = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAFklEQVR4nGNk+M/AwMDAxMDAwMDAAAANBgEDEdbpqwAAAABJRU5ErkJggg==")
CLIENTS = set()


def png(w, h, pixel):
    """A small PNG made here (no libraries): pixel(x, y) -> (r, g, b)."""
    import zlib
    raw = b"".join(b"\0" + bytes(c for x in range(w) for c in pixel(x, y)) for y in range(h))
    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")


# The vacuum's map: three rooms on a 400 × 300 picture (vacuum mm = map px × 20, y up).
MAP_PNG = png(400, 300, lambda x, y: (70, 80, 90) if (x % 200 < 10 or y % 150 < 10) else (180, 190, 200) if x < 200 else (200, 190, 170))


def iso(t):
    return time.strftime("%Y-%m-%dT%H:%M:%S+00:00", time.gmtime(t))


async def send_ws(w, obj):
    data = json.dumps(obj).encode()
    hdr = bytearray([0x81])
    n = len(data)
    if n < 126:
        hdr.append(n)
    elif n < 65536:
        hdr += bytes([126]) + struct.pack(">H", n)
    else:
        hdr += bytes([127]) + struct.pack(">Q", n)
    w.write(bytes(hdr) + data)
    await w.drain()


async def read_frame(r):
    h = await r.readexactly(2)
    op = h[0] & 0x0F
    n = h[1] & 0x7F
    if n == 126:
        n = struct.unpack(">H", await r.readexactly(2))[0]
    elif n == 127:
        n = struct.unpack(">Q", await r.readexactly(8))[0]
    mask = await r.readexactly(4) if h[1] & 0x80 else b"\0\0\0\0"
    data = bytearray(await r.readexactly(n))
    for i in range(n):
        data[i] ^= mask[i % 4]
    return op, bytes(data)


async def broadcast_change(eid):
    s = STATES[eid]
    s["lc"] = s["lu"] = time.time()
    for w, sub in list(CLIENTS):
        try:
            await send_ws(w, {"id": sub, "type": "event", "event": {"c": {eid: {"+": {"s": s["s"], "a": s["a"], "lc": s["lc"]}}}}})
        except Exception:
            CLIENTS.discard((w, sub))


async def call_service(domain, service, data, target):
    ids = (target or {}).get("entity_id") or data.get("entity_id") or []
    if isinstance(ids, str):
        ids = [ids]
    if (target or {}).get("area_id"):
        ids = [r["ei"] for r in REG if r.get("ai") == target["area_id"] and r["ei"].startswith(domain + ".")]
    for eid in ids:
        if eid not in STATES:
            continue
        s = STATES[eid]
        on = {"turn_on": "on", "turn_off": "off"}.get(service)
        if service == "toggle":
            on = "off" if s["s"] == "on" else "on"
        if on and eid.split(".")[0] in ("light", "switch", "fan", "input_boolean", "automation", "siren", "humidifier"):
            s["s"] = on
        if "brightness_pct" in data:
            s["a"]["brightness"] = round(data["brightness_pct"] * 2.55)
            s["s"] = "on"
        mapping = {"open_cover": "open", "close_cover": "closed", "lock": "locked", "unlock": "unlocked", "open": "open", "media_play_pause": "paused" if s["s"] == "playing" else "playing",
                   "alarm_disarm": "disarmed", "alarm_arm_home": "armed_home", "alarm_arm_away": "armed_away", "start": "cleaning", "return_to_base": "returning", "pause": "paused"}
        if service in mapping:
            s["s"] = mapping[service]
        if service == "set_temperature":
            s["a"]["temperature"] = data.get("temperature")
        if service == "set_hvac_mode":
            s["s"] = data.get("hvac_mode")
        if service == "set_cover_position":
            s["a"]["current_position"] = data.get("position")
            s["s"] = "open" if data.get("position", 0) > 0 else "closed"
        if service == "set_value":
            s["s"] = str(data.get("value"))
        if service == "select_option":
            s["s"] = data.get("option")
        if service == "volume_set":
            s["a"]["volume_level"] = data.get("volume_level")
        await broadcast_change(eid)
    if domain == "persistent_notification" and service == "dismiss":
        NOTIFICATIONS.pop(data.get("notification_id"), None)
    if domain == "todo" and service == "add_item":
        TODO.append({"uid": str(len(TODO) + 1), "summary": data.get("item"), "status": "needs_action"})
    if domain == "todo" and service == "update_item":
        for t in TODO:
            if t["uid"] == data.get("item") or t["summary"] == data.get("item"):
                t["status"] = data.get("status", t["status"])
    if domain == "todo" and service == "remove_item":
        TODO[:] = [t for t in TODO if t["uid"] != data.get("item")]


async def ws_command(w, m):
    t = m.get("type")
    i = m.get("id")

    async def ok(result=None):
        await send_ws(w, {"id": i, "type": "result", "success": True, "result": result})

    if t == "ping":
        return await send_ws(w, {"id": i, "type": "pong"})
    if t == "subscribe_entities":
        await ok()
        CLIENTS.add((w, i))
        return await send_ws(w, {"id": i, "type": "event", "event": {"a": STATES}})
    if t == "subscribe_events":
        return await ok()
    if t == "unsubscribe_events":
        return await ok()
    if t == "persistent_notification/subscribe":
        await ok()
        return await send_ws(w, {"id": i, "type": "event", "event": {"type": "current", "notifications": NOTIFICATIONS}})
    if t == "render_template":
        await ok()
        text = m.get("template", "").replace("{{ states('sensor.outside_temperature') }}", STATES["sensor.outside_temperature"]["s"])
        return await send_ws(w, {"id": i, "type": "event", "event": {"result": text, "listeners": {}}})
    if t == "call_service":
        await call_service(m.get("domain"), m.get("service"), m.get("service_data") or {}, m.get("target"))
        print("  service", m.get("domain"), m.get("service"), json.dumps(m.get("service_data"))[:200], flush=True)
        if m.get("domain") == "bambu_lab" and m.get("service") == "get_filament_inventory":
            return await ok({"context": {}, "response": {"hits": [{"displayName": "PLA Basic Red", "filamentVendor": "Bambu Lab", "filamentType": "PLA", "color": "#F44336", "netWeight": 812, "deviceName": "X1C"}]}})
        if m.get("return_response"):
            eid = (m.get("target") or {}).get("entity_id")
            fc = [{"datetime": iso(time.time() + 86400 * k), "condition": ["sunny", "rainy", "cloudy", "partlycloudy", "snowy"][k % 5], "temperature": 8 + k, "templow": 2 + k} for k in range(1, 6)]
            return await ok({"context": {}, "response": {eid: {"forecast": fc}}})
        return await ok({"context": {}})
    results = {
        "auth/current_user": {"id": "user1", "name": "Sam", "is_admin": True},
        "get_config": {"location_name": "Mock Home", "version": "2026.12.0", "unit_system": {"temperature": "°C"}},
        "config/area_registry/list": AREAS,
        "config/floor_registry/list": FLOORS,
        "config/device_registry/list": [dict({"manufacturer": None, "model": None}, **d) for d in DEVICES],
        "config/entity_registry/list_for_display": {"entities": REG},
        "frontend/get_icons": {"resources": {}},
        "get_panels": PANELS,
        "lovelace/dashboards/list": [],
        "lovelace/resources": [],
        "frontend/get_user_data": {"value": None},
        "frontend/get_system_data": {"value": None},
        "usage_prediction/common_control": {"entities": ["light.kitchen", "climate.hvac", "lock.front_door"]},
        "energy/get_prefs": {"energy_sources": [{"type": "grid", "flow_from": [{"stat_energy_from": "sensor.grid_in"}], "flow_to": []}, {"type": "solar", "stat_energy_from": "sensor.solar"}], "device_consumption": [{"stat_consumption": "sensor.fridge", "name": "Fridge"}]},
        "recorder/statistic_during_period": {"change": 4.2},
        "recorder/statistics_during_period": {},
        "todo/item/list": {"items": TODO},
        "conversation/agent/list": {"agents": [{"id": "conversation.home_assistant", "name": "Home Assistant"}]},
        "repairs/list_issues": {"issues": [{"issue_id": "x", "ignored": False}]},
        "media_source/browse_media": {"title": "Media", "children": [{"title": "Radio", "can_expand": True, "media_content_id": "media-source://radio", "media_content_type": "app"}, {"title": "Test tone", "can_expand": False, "media_content_id": "media-source://tone", "media_content_type": "audio/mpeg"}]},
        "mobile_app/push_notification_channel": None,
    }
    if t == "lovelace/config":
        if m.get("url_path") in (None, "lovelace"):
            return await ok(DASHBOARD)
        return await send_ws(w, {"id": i, "type": "result", "success": False, "error": {"code": "config_not_found", "message": "No config found."}})
    if t in results:
        return await ok(results[t])
    await send_ws(w, {"id": i, "type": "result", "success": False, "error": {"code": "unknown_command", "message": "Unknown command."}})


async def websocket(r, w, headers):
    key = headers.get("sec-websocket-key", "")
    acc = base64.b64encode(hashlib.sha1((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest()).decode()
    w.write(f"HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: {acc}\r\n\r\n".encode())
    await w.drain()
    await send_ws(w, {"type": "auth_required", "ha_version": "2026.12.0"})
    authed = False
    try:
        while True:
            op, data = await read_frame(r)
            if op == 8:
                break
            if op == 9:
                w.write(b"\x8a\x00")
                continue
            if op != 1:
                continue
            m = json.loads(data)
            if not authed:
                if m.get("type") == "auth" and m.get("access_token") in ACCESS:
                    authed = True
                    await send_ws(w, {"type": "auth_ok", "ha_version": "2026.12.0"})
                else:
                    await send_ws(w, {"type": "auth_invalid", "message": "Invalid access token"})
                    break
                continue
            for one in (m if isinstance(m, list) else [m]):
                await ws_command(w, one)
    except (asyncio.IncompleteReadError, ConnectionError):
        pass
    finally:
        for c in [c for c in CLIENTS if c[0] is w]:
            CLIENTS.discard(c)
        w.close()


def respond(w, code, body, ctype="application/json", extra=""):
    if isinstance(body, (dict, list)) or body is None:
        body = json.dumps(body).encode()
    elif isinstance(body, str):
        body = body.encode()
    w.write(f"HTTP/1.1 {code} X\r\nContent-Type: {ctype}\r\nContent-Length: {len(body)}\r\nConnection: close\r\n{extra}\r\n".encode() + body)


async def handle(r, w):
    try:
        head = await r.readuntil(b"\r\n\r\n")
    except Exception:
        w.close()
        return
    lines = head.decode("latin-1").split("\r\n")
    method, target, _ = lines[0].split(" ", 2)
    headers = {k.strip().lower(): v.strip() for k, v in (l.split(":", 1) for l in lines[1:] if ":" in l)}
    body = await r.readexactly(int(headers.get("content-length", "0") or 0)) if headers.get("content-length") else b""
    u = urllib.parse.urlsplit(target)
    path = u.path
    q = dict(urllib.parse.parse_qsl(u.query, keep_blank_values=True))
    print(method, path, flush=True)
    if path == "/api/websocket":
        return await websocket(r, w, headers)
    authed = headers.get("authorization", "").removeprefix("Bearer ") in ACCESS
    if path == "/auth/providers":
        respond(w, 200, [{"name": "Home Assistant Local", "id": None, "type": "homeassistant"}])
    elif path == "/auth/authorize":
        # The browser sign-in: one button signs you in and goes back to HomeCtrl's loopback address.
        code = os.urandom(8).hex()
        CODES[code] = q.get("client_id", "")
        sep = "&" if "?" in q.get("redirect_uri", "") else "?"
        back = q.get("redirect_uri", "") + sep + urllib.parse.urlencode({"code": code, "state": q.get("state", "")})
        respond(w, 200, f"<!doctype html><meta name=viewport content='width=device-width'><h1>Mock Home Assistant</h1><p><a id=go href='{back}'>Sign in</a></p>", "text/html")
    elif path == "/auth/token" and method == "POST":
        form = dict(urllib.parse.parse_qsl(body.decode()))
        if form.get("grant_type") == "authorization_code" and form.get("code") in CODES:
            CODES.pop(form["code"])
            a = "access-" + os.urandom(6).hex()
            ACCESS.add(a)
            respond(w, 200, {"access_token": a, "refresh_token": "refresh-" + os.urandom(6).hex(), "expires_in": 1800, "token_type": "Bearer"})
        elif form.get("grant_type") == "refresh_token":
            a = "access-" + os.urandom(6).hex()
            ACCESS.add(a)
            respond(w, 200, {"access_token": a, "expires_in": 1800, "token_type": "Bearer"})
        else:
            respond(w, 400, {"error": "invalid_request"})
    elif path == "/auth/revoke":
        respond(w, 200, {})
    elif path.startswith("/api/webhook/"):
        m = json.loads(body or b"{}")
        print("  webhook", m.get("type"), json.dumps(m.get("data"))[:200], flush=True)
        respond(w, 200, {} if m.get("type") != "fire_event" else {})
    elif not authed:
        respond(w, 401, {"message": "Unauthorized"})
    elif path == "/api/config":
        respond(w, 200, {"location_name": "Mock Home", "version": "2026.12.0", "unit_system": {"temperature": "°C"}})
    elif path.startswith("/api/history/period/"):
        eid = q.get("filter_entity_id", "")
        start = time.time() - 86400
        pts = [{"state": str(round(5 + 4 * ((k % 12) / 12), 1)) if eid.startswith("sensor.") else ("on" if k % 3 else "off"), "last_changed": iso(start + k * 3600)} for k in range(24)]
        respond(w, 200, [pts])
    elif path.startswith("/api/logbook/"):
        respond(w, 200, [{"when": iso(time.time() - 300 * k), "name": "Kitchen light", "entity_id": "light.kitchen", "state": "on" if k % 2 else "off"} for k in range(6)])
    elif path == "/api/conversation/process":
        m = json.loads(body or b"{}")
        respond(w, 200, {"response": {"speech": {"plain": {"speech": f"You said: {m.get('text')}"}}}, "conversation_id": "c1"})
    elif path.startswith("/api/camera_proxy/camera.dreame_map"):
        respond(w, 200, MAP_PNG, "image/png")
    elif path.startswith("/api/camera_proxy/"):
        respond(w, 200, PNG, "image/png")
    elif path.startswith("/api/calendars/"):
        respond(w, 200, [{"summary": "Bins out", "start": {"dateTime": iso(time.time() + 7200)}, "end": {"dateTime": iso(time.time() + 9000)}}])
    elif path == "/api/mobile_app/registrations":
        respond(w, 201, {"webhook_id": "hook-" + os.urandom(4).hex(), "secret": None, "cloudhook_url": None, "remote_ui_url": None})
    else:
        respond(w, 404, {"message": "Not found"})
    await w.drain()
    w.close()


async def main():
    srv = await asyncio.start_server(handle, "127.0.0.1", PORT)
    print(f"mock Home Assistant on http://127.0.0.1:{PORT} (token: {TOKEN})", flush=True)
    async with srv:
        await srv.serve_forever()


if __name__ == "__main__":
    asyncio.run(main())
