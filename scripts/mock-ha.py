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
])
AREAS = [
    {"area_id": "kitchen", "name": "Kitchen", "icon": "mdi:silverware-fork-knife", "floor_id": "ground", "temperature_entity_id": "sensor.kitchen_temperature"},
    {"area_id": "living_room", "name": "Living room", "icon": "mdi:sofa", "floor_id": "ground"},
    {"area_id": "office", "name": "Office", "icon": "mdi:desk", "floor_id": "first"},
]
FLOORS = [{"floor_id": "ground", "name": "Ground floor", "level": 0}, {"floor_id": "first", "name": "First floor", "level": 1}]
DEVICES = [{"id": "dev_hue", "name": "Hue bridge", "area_id": "office"}, {"id": "dev_vac", "name": "Robot vacuum", "area_id": None}]
REG = [
    {"ei": "light.kitchen", "ai": "kitchen"}, {"ei": "sensor.kitchen_temperature", "ai": "kitchen"}, {"ei": "switch.coffee", "ai": "kitchen"},
    {"ei": "cover.living_blinds", "ai": "living_room"}, {"ei": "media_player.living_room", "ai": "living_room"}, {"ei": "climate.hvac", "ai": "living_room"},
    {"ei": "light.desk", "di": "dev_hue"}, {"ei": "vacuum.robot", "di": "dev_vac"}, {"ei": "sensor.phone_battery", "di": "dev_vac"},
]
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
        "config/device_registry/list": DEVICES,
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
