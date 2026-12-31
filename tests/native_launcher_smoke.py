#!/usr/bin/env python3
"""Exercise the real launcher APK on an explicitly selected Android emulator.

No browser redraws, fabricated streaming apps, physical-TV connections, Home
assignment, package disabling or system debloat. Screenshots are Android native
``screencap`` files pulled through adb. The optional prayer-zone step uses the
normal native dialog and a real JAKIM network request; offline is reported.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "dev.shelbyplus.launcher"
COMPONENT = PACKAGE + "/.MainActivity"


class NativeSmoke:
    def __init__(self, args: argparse.Namespace):
        self.args = args
        self.out = Path(args.output).resolve()
        self.out.mkdir(parents=True, exist_ok=True)
        self.report: dict = {"package": PACKAGE, "component": COMPONENT,
                             "device": "Android emulator; not PRISM+ hardware",
                             "screenshots": "native Android screencap; no UI mockup",
                             "checks": [], "focus": [], "prayer": {"attempted": False}}
        self.adb = [args.adb, "-s", args.serial]
        self.counter = 0

    def run(self, *parts: str, timeout: int = 25, check: bool = True) -> str:
        result = subprocess.run(self.adb + list(parts), capture_output=True,
                                text=True, timeout=timeout)
        if check and result.returncode:
            raise RuntimeError(f"adb {' '.join(parts[:3])}: {result.stderr.strip() or result.stdout.strip()}")
        return result.stdout.strip()

    def shell(self, *parts: str, **kwargs) -> str:
        return self.run("shell", *parts, **kwargs)

    def key(self, code: str, pause: float = 0.35):
        self.shell("input", "keyevent", code)
        time.sleep(pause)

    def guard(self):
        # Both guards are checked BEFORE install, log clearing, input or any other
        # mutation, and every adb invocation retains this explicit serial.
        if not re.fullmatch(r"emulator-[0-9]+", self.args.serial):
            raise RuntimeError("Refusing non-emulator serial; use emulator-NNNN explicitly")
        if self.run("get-state") != "device":
            raise RuntimeError("Emulator is not ready")
        if self.shell("getprop", "ro.kernel.qemu") != "1":
            raise RuntimeError("Refusing device without ro.kernel.qemu=1")
        self.report.update({"serial": self.args.serial,
                            "model": self.shell("getprop", "ro.product.model"),
                            "api": self.shell("getprop", "ro.build.version.sdk"),
                            "timezone": self.shell("getprop", "persist.sys.timezone"),
                            "screenSize": self.shell("wm", "size"),
                            "density": self.shell("wm", "density")})
        if "android.software.leanback" not in self.shell("pm", "list", "features"):
            raise RuntimeError("The selected emulator is not an Android TV/leanback image")

    def home_handler(self) -> str:
        return self.shell("cmd", "package", "resolve-activity", "--brief", "--user", "0",
                          "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")

    def hierarchy(self, name: str = "state") -> ET.Element:
        self.counter += 1
        remote = f"/sdcard/shelby-native-{self.counter}.xml"
        local = self.out / f"{self.counter:02d}-{name}.xml"
        for attempt in range(3):  # uiautomator sometimes writes nothing on the first try after a fresh install
            output = self.shell("uiautomator", "dump", "--compressed", remote, timeout=30)
            (self.out / f"{self.counter:02d}-dump-log.txt").write_text(output)
            try:
                self.run("pull", remote, str(local))
                break
            except Exception:
                if attempt == 2:
                    raise
                time.sleep(2)
        raw = local.read_text(encoding="utf-8")
        start = raw.find("<?xml")
        if start < 0:
            start = raw.find("<hierarchy")
        return ET.fromstring(raw[start:])

    @staticmethod
    def nodes(root: ET.Element, value: str):
        return [n for n in root.iter("node")
                if n.get("content-desc", "").casefold() == value.casefold() or n.get("text", "").casefold() == value.casefold()]

    def wait_for(self, value: str, name: str, timeout: float = 18) -> ET.Element:
        deadline = time.monotonic() + timeout
        while True:
            root = self.hierarchy(name)
            if self.nodes(root, value):
                return root
            if time.monotonic() >= deadline:
                raise AssertionError(f"Native UI element not found: {value}")
            time.sleep(0.5)

    def focus(self, root: ET.Element, stage: str) -> str:
        focused = [n for n in root.iter("node") if n.get("focused") == "true"]
        if not focused:
            # A dump can land between two focus changes (Top Shelf swapping in); look once more before failing.
            time.sleep(0.8)
            root = self.hierarchy(f"{stage}-retry")
            focused = [n for n in root.iter("node") if n.get("focused") == "true"]
        if not focused:
            window = re.findall(r"mCurrentFocus=.*", self.shell("dumpsys", "window", check=False))
            packages = sorted({n.get("package", "") for n in root.iter("node")})
            raise AssertionError(f"No focusable element is focused at {stage}; window={window[:1]}; packages={packages}")
        node = focused[0]
        label = node.get("content-desc") or node.get("text") or node.get("class") or "unknown"
        self.report["focus"].append({"stage": stage, "label": label, "bounds": node.get("bounds")})
        return label

    def screenshot(self, stage: str):
        remote = f"/sdcard/shelby-native-{stage}.png"
        # Headless SwiftShader occasionally stalls a capture despite responsive UI.
        # Retry only the capture timeout, after verifying the app remains resumed.
        try:
            self.shell("screencap", "-p", remote, timeout=45)
        except subprocess.TimeoutExpired:
            self.resumed()
            time.sleep(1)
            self.shell("screencap", "-p", remote, timeout=45)
        local = self.out / f"{stage}.png"
        self.run("pull", remote, str(local))
        if local.read_bytes()[:8] != b"\x89PNG\r\n\x1a\n":
            raise AssertionError(f"Invalid Android screenshot: {local}")

    def tap_node(self, root: ET.Element, value: str | None = None,
                 class_name: str | None = None):
        matches = self.nodes(root, value) if value else [n for n in root.iter("node") if n.get("class") == class_name]
        if not matches:
            raise AssertionError(f"No native target: {value or class_name}")
        parents = {child: parent for parent in root.iter() for child in parent}
        target = matches[0]
        # Resolve a text child to its actual clickable native row, not a fixed
        # screen coordinate. The UI screenshot and hierarchy remain evidence.
        while target.get("clickable") != "true" and target in parents:
            target = parents[target]
        bounds = target.get("bounds") or matches[0].get("bounds", "")
        numbers = list(map(int, re.findall(r"[0-9]+", bounds)))
        if len(numbers) != 4:
            raise AssertionError(f"Invalid target bounds: {bounds}")
        x1, y1, x2, y2 = numbers
        self.shell("input", "tap", str((x1+x2)//2), str((y1+y2)//2))
        time.sleep(0.5)
        # TV cards take the first touch as focus; use the real OK key to activate.
        if target.get("class") == "android.widget.FrameLayout" and target.get("focusable") == "true" and target.get("focused") != "true":
            self.key("KEYCODE_DPAD_CENTER")

    def resumed(self):
        activities = self.shell("dumpsys", "activity", "activities")
        (self.out / "activities.txt").write_text(activities, encoding="utf-8")
        visible = [line for line in activities.splitlines()
                   if "mResumedActivity" in line or "topResumedActivity" in line]
        if not any(PACKAGE + "/" in line for line in visible):
            raise AssertionError("Launcher is not the resumed native activity")

    def configure_prayer(self):
        zone = self.args.zone.upper()
        self.report["prayer"] = {"attempted": True, "zone": zone,
                                 "source": "live native settings -> JAKIM; no injected timetable"}
        try:
            self.key("KEYCODE_MENU")
            self.settings_row("Zon waktu solat", "zone-settings", "Waktu solat & Azan")
            self.key("KEYCODE_DPAD_CENTER")
            self.wait_for("Johor", "zone-states")
            self.screenshot("zone-states")
            root = self.scroll_to("Masukkan kod zon sendiri", "zone-states-end")
            self.tap_node(root, "Masukkan kod zon sendiri")
            root = self.wait_for("Simpan zon", "zone-dialog")
            field = next((n for n in root.iter("node") if n.get("class") == "android.widget.EditText"), None)
            if field is None:
                raise AssertionError("Native zone EditText missing")
            old = field.get("text", "")
            self.tap_node(root, class_name="android.widget.EditText")
            self.key("KEYCODE_MOVE_END", 0.1)
            for _ in old:
                self.key("KEYCODE_DEL", 0.04)
            self.shell("input", "text", zone)
            root = self.hierarchy("zone-entered")
            self.tap_node(root, "Simpan zon")
            deadline = time.monotonic() + 48
            live = False
            while time.monotonic() < deadline:
                root = self.hierarchy("zone-fetch")
                texts = [n.get("text", "") for n in root.iter("node")]
                if any("SOLAT SETERUSNYA" in text and zone in text for text in texts):
                    live = True
                    break
                if self.nodes(root, "Waktu solat. Tekan OK untuk lihat semua waktu.") and not self.nodes(root, "Simpan zon"):
                    break
                time.sleep(1)
            self.report["prayer"]["liveTimetableVisible"] = live
            time.sleep(4)  # Let the real Android confirmation toast finish.
            self.screenshot("home-prayer-zone")
            if self.args.require_live_prayer and not live:
                raise AssertionError("Live JAKIM timetable did not become visible")
        except Exception as exc:
            self.report["prayer"]["error"] = str(exc)
            if self.args.require_live_prayer:
                raise
            # Preserve an honest failure and return to the app, without fake
            # data or a preference-file injection to make a screenshot look ready.
            for _ in range(2):
                self.key("KEYCODE_BACK", 0.2)
            self.shell("am", "start", "-W", "-n", COMPONENT)

    def football_checks(self):
        # Home has no league row by default: dock UP -> prayer widget -> RIGHT team card. Real data only.
        self.key("KEYCODE_DPAD_UP")
        root = self.hierarchy("chips-focus")
        if self.focus(root, "prayer-chips") != "Waktu solat. Tekan OK untuk lihat semua waktu.":
            raise AssertionError("D-pad UP from the dock did not reach the prayer widget")
        if self.nodes(root, "BOLA SEPAK"):
            raise AssertionError("The league row should be hidden on Home by default")
        self.key("KEYCODE_DPAD_RIGHT")
        root = self.hierarchy("team-focus")
        if not self.focus(root, "team-card").startswith("Pasukan kegemaran"):
            raise AssertionError("D-pad RIGHT from the prayer widget did not reach the team widget")
        self.screenshot("home-widgets")
        # Hold OK: the team's own details (TheSportsDB).
        self.shell("input", "keyevent", "--longpress", "KEYCODE_DPAD_CENTER")
        root = self.wait_for("Tukar pasukan", "team-details")
        deadline = time.monotonic() + 40
        while not any(n.get("text", "").startswith("Disemak") for n in root.iter("node")) and time.monotonic() < deadline:
            time.sleep(1)
            root = self.hierarchy("team-fetch")
        texts = [n.get("text", "") for n in root.iter("node")]
        self.report["team"] = {"dataChecked": any(t.startswith("Disemak") for t in texts),
                               "nextFixtureSection": "PERLAWANAN SETERUSNYA" in texts, "standingSection": "LIGA SUPER" in texts}
        self.screenshot("team-details")
        self.key("KEYCODE_BACK")
        root = self.hierarchy("team-closed")
        if self.nodes(root, "Tukar pasukan"):
            raise AssertionError("BACK did not close the team details")
        time.sleep(1)
        # OK on the team card: Pusat Bola, starting on Liga Super.
        self.key("KEYCODE_DPAD_CENTER")
        root = self.wait_for("Pusat Bola", "football-center")
        deadline = time.monotonic() + 60
        while not any(n.get("text", "").startswith("Liga Super Malaysia · TheSportsDB · Disemak") for n in root.iter("node")) and time.monotonic() < deadline:
            time.sleep(1)
            root = self.hierarchy("football-malaysia-fetch")
        if not any(n.get("text", "").startswith("Liga Super Malaysia · TheSportsDB · Disemak") for n in root.iter("node")):
            raise AssertionError("OK on the team card did not open Pusat Bola on Liga Super")
        time.sleep(1.5)
        self.screenshot("football-malaysia")
        texts = [n.get("text", "") for n in root.iter("node")]
        # LEFT five times: Liga Super -> Premier League.
        for _ in range(5):
            self.key("KEYCODE_DPAD_LEFT", 0.35)
        deadline = time.monotonic() + 60
        while True:
            root = self.hierarchy("football-epl-fetch")
            if any(n.get("text", "").startswith("Premier League · ESPN · Disemak") for n in root.iter("node")):
                break
            if time.monotonic() >= deadline:
                raise AssertionError("Pusat Bola did not load Premier League from ESPN; nothing was injected")
            time.sleep(1)
        time.sleep(1.5)
        self.screenshot("football-epl")
        self.key("KEYCODE_DPAD_DOWN", 0.4)
        for _ in range(3):
            if self.focus(self.hierarchy("football-tab"), "football-tab") == "Kedudukan":
                break
            self.key("KEYCODE_DPAD_RIGHT", 0.4)
        root = self.wait_for("MATA", "football-table", timeout=40)
        time.sleep(1.5)
        self.screenshot("football-table")
        table_texts = [n.get("text", "") for n in root.iter("node")]
        self.report["football"] = {
            "source": "Pusat Bola -> ESPN / TheSportsDB HTTPS; no score injection",
            "malaysiaVisible": any(t.startswith("Liga Super Malaysia · TheSportsDB · Disemak") for t in texts),
            "tableVisible": "MATA" in table_texts,
            "periodicUpdateLabelVisible": any("Kemas kini berkala" in t for t in texts),
        }
        self.key("KEYCODE_BACK")
        deadline = time.monotonic() + 10
        while self.nodes(self.hierarchy("football-back"), "Pusat Bola"):
            if time.monotonic() >= deadline:
                raise AssertionError("BACK did not close Pusat Bola")
            time.sleep(0.5)
        self.screenshot("home-football")

    def settings_row(self, value: str, name: str, category: str) -> ET.Element:
        # Two-pane settings: pick the category on the left with the remote, then the row on the right.
        self.wait_for("Tetapan", name)
        self.key("KEYCODE_DPAD_LEFT", 0.3)  # From a row back to the categories (no-op on a category).
        for _ in range(9):
            self.key("KEYCODE_DPAD_UP", 0.15)
        for _ in range(10):
            root = self.hierarchy(name + "-category")
            if self.focus(root, name + "-category") == category:
                break
            self.key("KEYCODE_DPAD_DOWN", 0.3)
        else:
            raise AssertionError(f"Settings category not reachable with D-pad: {category}")
        self.key("KEYCODE_DPAD_RIGHT", 0.4)
        for _ in range(24):
            root = self.hierarchy(name)
            label = self.focus(root, name)
            if label == value or label.startswith(value + ","):
                return root
            self.key("KEYCODE_DPAD_DOWN", 0.3)
        raise AssertionError(f"Row not reachable with D-pad: {value}")

    def row_inside(self, root: ET.Element, title: str, row: str):
        node = next(n for n in root.iter("node") if n.get("focused") == "true")
        x1, y1, x2, y2 = map(int, re.findall(r"[0-9]+", node.get("bounds")))
        width = max(int(re.findall(r"[0-9]+", n.get("bounds"))[2]) for n in root.iter("node") if n.get("bounds"))
        heading = next((n for n in root.iter("node") if n.get("text") == title and int(re.findall(r"[0-9]+", n.get("bounds"))[0]) > width * 0.3), None)
        hint = next((n for n in root.iter("node") if (n.get("text") or "").startswith("▲ ▼")), None)
        top = int(re.findall(r"[0-9]+", heading.get("bounds"))[3]) if heading is not None else 0
        bottom = int(re.findall(r"[0-9]+", hint.get("bounds"))[1]) if hint is not None else 10**6
        if y1 < top - 2 or y2 > bottom + 2:
            raise AssertionError(f"Focused settings row '{row}' is cut off: {node.get('bounds')} not within {top}..{bottom}")

    def close_settings(self):
        for _ in range(3):
            if not self.nodes(self.hierarchy("settings-close"), "Tetapan"):
                return
            self.key("KEYCODE_BACK", 0.6)
        if self.nodes(self.hierarchy("settings-close"), "Tetapan"):
            raise AssertionError("BACK did not close settings")

    def scroll_to(self, value: str, name: str) -> ET.Element:
        for _ in range(18):
            root = self.hierarchy(name)
            if self.nodes(root, value):
                return root
            self.key("KEYCODE_DPAD_DOWN", 0.3)
        raise AssertionError(f"Row not reachable with D-pad: {value}")

    def azan_checks(self):
        # The real settings row starts the real foreground service with the built-in chime.
        self.key("KEYCODE_MENU")
        self.settings_row("Uji azan", "azan-settings", "Waktu solat & Azan")
        self.screenshot("settings-azan")
        voice = any("Beautiful adhan" in (n.get("text", "") + n.get("content-desc", "")) for n in self.hierarchy("azan-voice").iter("node"))
        self.report["azanVoiceDownloaded"] = voice  # Wikimedia Commons, fetched on first run (network-dependent)
        self.key("KEYCODE_DPAD_CENTER")
        root = self.wait_for("UJIAN AZAN", "azan-overlay", timeout=12)
        self.screenshot("azan-overlay")
        services = self.shell("dumpsys", "activity", "services", PACKAGE)
        (self.out / "azan-services.txt").write_text(services, encoding="utf-8")
        if "AzanService" not in services:
            raise AssertionError("Azan foreground service is not running")
        self.key("KEYCODE_BACK", 1.5)
        root = self.hierarchy("azan-stopped")
        if self.nodes(root, "UJIAN AZAN"):
            raise AssertionError("BACK did not stop the azan overlay")
        self.key("KEYCODE_MENU")
        self.settings_row("Kelantangan azan", "azan-volume-row", "Waktu solat & Azan")
        self.settings_row("Mod jam", "clock-screen-row", "Jam & skrin rehat")
        self.close_settings()
        self.report["azan"] = {"testServiceStarted": True, "overlayShown": True, "backStops": True, "volumeAndClockRows": True,
                               "audio": "Wikimedia Commons voice downloaded on first run, else the generated chime"}

    def http(self, method: str, path: str, body: bytes | None = None, headers: dict | None = None):
        import urllib.error, urllib.request
        request = urllib.request.Request("http://127.0.0.1:18642" + path, data=body, method=method, headers=headers or {})
        try:
            with urllib.request.urlopen(request, timeout=30) as response:
                return response.status, response.read(), response.headers
        except urllib.error.HTTPError as error:
            return error.code, error.read(), error.headers

    def remote_checks(self):
        # Real settings row -> real server on the emulator, reached through adb forward (loopback).
        import struct, wave, io, math
        self.key("KEYCODE_MENU")
        self.settings_row("Remote telefon", "remote-settings", "Remote telefon")
        self.key("KEYCODE_DPAD_CENTER")
        root = self.wait_for("Lupakan semua telefon", "remote-dialog")
        self.screenshot("remote-dialog")
        code = next((n.get("content-desc", "")[4:] for n in root.iter("node") if re.fullmatch(r"Kod [0-9]{6}", n.get("content-desc", ""))), "")
        if not code:
            raise AssertionError("Remote pairing code is not shown on the TV")
        self.run("forward", "tcp:18642", "tcp:8642")
        status, page, _ = self.http("GET", "/")
        if status != 200 or b"shelby+ Remote" not in page or b"manifest.webmanifest" not in page:
            raise AssertionError(f"Remote page not served ({status})")
        status, icon, _ = self.http("GET", "/icon-180.png")
        if status != 200 or icon[:8] != b"\x89PNG\r\n\x1a\n" or self.http("GET", "/manifest.webmanifest")[0] != 200:
            raise AssertionError("Home-screen icon or manifest not served")
        if self.http("GET", "/api/state")[0] != 401:
            raise AssertionError("Remote state readable without pairing")
        wrong = "000000" if code != "000000" else "111111"
        if self.http("POST", "/api/pair", json.dumps({"code": wrong}).encode(), {"X-Shelby": "1"})[0] != 401:
            raise AssertionError("Wrong pairing code accepted")
        status, _, headers = self.http("POST", "/api/pair", json.dumps({"code": code}).encode(), {"X-Shelby": "1"})
        cookie = (headers.get("Set-Cookie") or "").split(";")[0]
        if status != 200 or not cookie.startswith("shelby=") or "HttpOnly" not in (headers.get("Set-Cookie") or ""):
            raise AssertionError("Pairing with the TV code failed")
        auth = {"Cookie": cookie, "X-Shelby": "1", "Content-Type": "application/json"}
        status, body, _ = self.http("GET", "/api/state", headers={"Cookie": cookie})
        # The phone keyboard stays off until turned on at the TV.
        if self.http("POST", "/api/input", json.dumps({"text": "hai"}).encode(), auth)[0] != 403:
            raise AssertionError("Phone keyboard worked without being enabled on the TV")
        # The phone asks; the TV shows a consent prompt answered with the TV remote (here: BACK = no).
        if self.http("POST", "/api/input/request", b"{}", auth)[0] != 200:
            raise AssertionError("Remote consent request failed")
        self.wait_for("Benarkan telefon kawal TV?", "remote-consent")
        self.screenshot("remote-consent")
        self.key("KEYCODE_BACK", 0.8)
        if self.http("POST", "/api/input", json.dumps({"text": "hai"}).encode(), auth)[0] != 403:
            raise AssertionError("Declining the prompt still allowed phone input")
        state = json.loads(body)
        if status != 200 or not state.get("paired") or not state.get("apps"):
            raise AssertionError("Paired state is incomplete")
        if self.http("POST", "/api/key", b'{"key":"vol_up"}', {"Cookie": cookie, "Content-Type": "application/json"})[0] != 403:
            raise AssertionError("Command without X-Shelby header was accepted")
        if self.http("POST", "/api/key", b'{"key":"vol_up"}', {**auth, "Origin": "http://evil.example"})[0] != 403:
            raise AssertionError("Cross-origin command was accepted")
        if self.http("GET", "/api/state", headers={"Cookie": cookie, "Host": "evil.example:8642"})[0] != 403:
            raise AssertionError("Non-IP Host header accepted (DNS rebinding)")
        # Upload: a real 2-second WAV is accepted, an HTML page named .mp3 is refused.
        buffer = io.BytesIO()
        with wave.open(buffer, "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(16000)
            w.writeframes(b"".join(struct.pack("<h", int(8000 * math.sin(2 * math.pi * 660 * i / 16000))) for i in range(32000)))
        status, body, _ = self.http("POST", "/api/azan/upload?kind=default&name=Ujian%20CI.wav", buffer.getvalue(), {**auth, "Content-Type": "audio/wav"})
        if status != 200 or not json.loads(body)["azan"]["sound"]["custom"]:
            raise AssertionError(f"Azan upload failed: {status} {body[:200]!r}")
        status, body, _ = self.http("POST", "/api/azan/upload?kind=fajr&name=bad.mp3", b'<a href="https://example/">Moved Permanently</a>.', {**auth, "Content-Type": "audio/mpeg"})
        if status != 400:
            raise AssertionError("A non-audio upload was accepted")
        self.key("KEYCODE_BACK", 0.8)
        # Screenshot of Home: instant, from Shelby+'s own window, downloadable by the phone.
        time.sleep(1.0)
        status, body, _ = self.http("POST", "/api/screenshot", b"{}", auth)
        shot = {}
        for _ in range(20):
            time.sleep(0.5)
            shot = json.loads(self.http("GET", "/api/screenshot", headers={"Cookie": cookie})[1])
            if shot.get("status") in ("ready", "error"):
                break
        if shot.get("status") != "ready":
            raise AssertionError(f"Home screenshot not ready: {shot}")
        status, png, headers = self.http("GET", "/api/screenshot/image?id=" + shot["id"], headers={"Cookie": cookie})
        if status != 200 or png[:8] != b"\x89PNG\r\n\x1a\n":
            raise AssertionError("Screenshot image is not a PNG")
        import struct as _s
        w, h = _s.unpack(">II", png[16:24])
        (self.out / "remote-screenshot.png").write_bytes(png)
        if self.http("GET", "/api/screenshot/image?id=../../shared_prefs/x", headers={"Cookie": cookie})[0] != 404:
            raise AssertionError("Screenshot id path was not validated")
        self.report["remoteScreenshot"] = {"homeInstant": True, "size": [w, h]}
        # From another app: remote Home must bring Shelby+ back; remote azan test must play.
        self.shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
        time.sleep(1.5)
        self.http("POST", "/api/azan/test", b"{}", auth)
        playing = False
        for _ in range(16):
            time.sleep(0.5)
            if "AzanService" in self.shell("dumpsys", "activity", "services", PACKAGE):
                playing = True
                break
        time.sleep(2)
        over = "AzanActivity" in self.shell("dumpsys", "activity", "activities")
        self.report["azanScreenOverApp"] = over
        if over:
            self.screenshot("azan-over-app")
        self.http("POST", "/api/azan/stop", b"{}", auth)
        status, _, _ = self.http("POST", "/api/key", b'{"key":"home"}', auth)
        time.sleep(2)
        top = self.shell("dumpsys", "activity", "activities")
        home_back = bool(re.search(r"(topResumedActivity|mResumedActivity|ResumedActivity).*dev\.shelbyplus\.launcher", top))
        # Screenshot over another app needs Android's consent on the TV; try it, report honestly.
        self.shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
        time.sleep(1.5)
        self.http("POST", "/api/screenshot", b"{}", auth)
        consent = None
        for _ in range(10):
            time.sleep(0.6)
            root = self.hierarchy("screenshot-consent")
            consent = next((n for n in root.iter("node") if n.get("text", "").lower() in ("start now", "mula sekarang", "mulakan sekarang")), None)
            if consent is not None:
                break
        if consent is not None:
            self.screenshot("screenshot-consent")
            self.tap_node(root, consent.get("text"))
        result = {}
        for _ in range(20):
            time.sleep(0.5)
            result = json.loads(self.http("GET", "/api/screenshot", headers={"Cookie": cookie})[1])
            if result.get("status") in ("ready", "error"):
                break
        self.report["remoteScreenshot"]["otherApp"] = {"consentShown": consent is not None, "result": result.get("status"), "message": result.get("message")}
        self.shell("am", "start", "-W", "-n", COMPONENT)
        time.sleep(1.0)
        self.report["remote"] = {"pagesServed": True, "pairing": True, "headerGuard": True, "originGuard": True,
                                 "dnsRebindingGuard": True, "audioUpload": True, "nonAudioRejected": True,
                                 "azanTestFromBackground": playing, "homeFromBackground": home_back}
        self.run("forward", "--remove", "tcp:18642", check=False)
        if not playing:
            raise AssertionError("Remote azan test did not start while another app was in front")
        if not home_back:
            self.shell("am", "start", "-W", "-n", COMPONENT)
        self.screenshot("remote-after")

    def safe_area_checks(self):
        for percent,choice in [(7,"7% — lebih ruang tepi"),(5,"5% — biasa")]:
            self.key("KEYCODE_MENU")
            self.settings_row("Ruang tepi skrin","safe-area-settings","Home & paparan")
            self.key("KEYCODE_DPAD_CENTER")
            root=self.wait_for(choice,"safe-area-options")
            self.tap_node(root,choice)
            root=self.hierarchy("safe-area-selected")
            if self.nodes(root,choice):
                self.key("KEYCODE_DPAD_CENTER")
            self.shell("am","start","-W","-n",COMPONENT)
            self.key("KEYCODE_DPAD_LEFT",0.5)
            root=self.hierarchy("safe-area-home")
            label=self.focus(root,f"safe-area-{percent}")
            if not label or label.startswith("Semua aplikasi"):raise AssertionError("Safe-area test could not focus the first dock icon")
            node=next(n for n in root.iter("node") if n.get("focused")=="true")
            x1,y1,x2,y2=map(int,re.findall(r"[0-9]+",node.get("bounds")))
            width,height=map(int,re.findall(r"[0-9]+",self.report["screenSize"])[-2:])
            # The dock is centred; it must stay inside the side margins and above the bottom margin (70% of the side value).
            if x1<width*percent/100-3 or x2>width*(1-percent/100)+3 or y2>height*(1-0.7*percent/100)+3 or y1<height*0.5:
                raise AssertionError("Focused dock icon is outside the configured screen margins")
            self.screenshot(f"safe-area-{percent}")
        self.report["safeArea"]={"defaultPercent":5,"sevenPercentNativeSettingVerified":True,"restoredPercent":5,"changesTVSystemSettings":False}

    def dock_scroll_checks(self):
        # Real installed test APKs, not invented PackageManager entries.
        visited=[]
        root=self.hierarchy("dock-start")
        label=self.focus(root,"dock-start")
        visited.append(label)
        screen_width,screen_height=map(int,re.findall(r"[0-9]+",self.report["screenSize"])[-2:])
        for index in range(14):
            self.key("KEYCODE_DPAD_RIGHT",0.5)
            root=self.hierarchy("dock-right")
            label=self.focus(root,f"dock-right-{index}")
            node=next(n for n in root.iter("node") if n.get("focused")=="true")
            x1,y1,x2,y2=map(int,re.findall(r"[0-9]+",node.get("bounds")))
            if x1<screen_width*.05-3 or x2>screen_width*.95+3 or y2>screen_height*.97:
                raise AssertionError("Focused dock icon escaped the default safe area")
            if label in visited and label!=visited[-1]:
                raise AssertionError("Dock focus jumped backwards during right traversal")
            visited.append(label)
            if label.startswith("Semua aplikasi"):break
        if not label.startswith("Semua aplikasi") or len(set(visited))<5:
            raise AssertionError(f"Right traversal did not reach the all-apps icon: {visited}")
        time.sleep(0.4)
        self.screenshot("dock-last")
        self.key("KEYCODE_DPAD_LEFT",0.5)
        keep=self.focus(self.hierarchy("dock-before-refresh"),"dock-before-refresh")
        # A real package-replacement broadcast must not reset the selected icon.
        fixture=sorted(Path(self.args.fixture_dir).rglob("*-debug.apk"))[0]
        self.run("install","-r",str(fixture),timeout=120)
        time.sleep(2)
        if self.focus(self.hierarchy("dock-package-refresh"),"dock-after-package-refresh")!=keep:
            raise AssertionError("Catalog refresh reset the selected dock icon")
        previous=None
        for index in range(14):
            self.key("KEYCODE_DPAD_LEFT",0.35)
            label=self.focus(self.hierarchy("dock-left"),f"dock-left-{index}")
            if label==previous:break
            previous=label
        if label!=previous or label.startswith("Semua aplikasi"):
            raise AssertionError(f"Left traversal did not stop at the first dock app: {label}")
        self.screenshot("dock-first")
        self.report["dockScroll"]={"installedTestApps":8,"visited":visited,"reachedAllApps":True,"returnedToFirst":True,"insideSafeArea":True,"focusPreservedOnPackageRefresh":True}
        self.key("KEYCODE_DPAD_RIGHT")

    def control_center_checks(self):
        # Menu bar -> Control Center (the last item), a slider and the sleep timer; BACK closes it.
        self.shell("am", "start", "-W", "-n", COMPONENT)
        root = self.hierarchy("cc-home")
        self.tap_node(root, "Control Center")
        root = self.wait_for("Tidur selepas, Mati", "control-center")
        if not self.focus(root, "cc-first").startswith("Wi-Fi"):
            raise AssertionError("Control Center did not focus Wi-Fi first")
        time.sleep(0.5)
        self.screenshot("control-center")
        self.key("KEYCODE_BACK", 0.6)
        if self.nodes(self.hierarchy("cc-closed"), "Tidur selepas, Mati"):
            raise AssertionError("BACK did not close the Control Center")
        # Now Playing card, with the app's own one-minute preview session (no other player in the emulator).
        self.shell("am", "start", "-W", "-n", COMPONENT, "--ez", "mediademo", "true")
        time.sleep(1.0)
        root = self.hierarchy("np-home")
        self.tap_node(root, "Control Center")
        root = self.wait_for("Jeda", "now-playing")
        if self.focus(root, "np-first") != "Jeda":
            raise AssertionError("Control Center did not focus the play/pause button while something plays")
        time.sleep(0.8)
        self.screenshot("now-playing")
        self.key("KEYCODE_BACK", 0.6)
        # Home mini player beside the dock: LEFT from the first dock icon lands on its play/pause button.
        self.shell("am", "start", "-W", "-n", COMPONENT)
        time.sleep(1.2)
        self.key("KEYCODE_DPAD_LEFT", 0.6)
        root = self.hierarchy("mini-player")
        if self.focus(root, "mini-focus") != "Jeda":
            raise AssertionError("LEFT from the first dock icon did not reach the Home mini player")
        time.sleep(0.6)
        self.screenshot("home-miniplayer")
        self.key("KEYCODE_DPAD_RIGHT", 0.3)
        self.key("KEYCODE_DPAD_RIGHT", 0.3)
        self.key("KEYCODE_DPAD_RIGHT", 0.5)
        self.report["controlCenter"] = {"opened": True, "closedWithBack": True, "nowPlaying": True, "miniPlayer": True}
        # New wallpapers (60-second preview each).
        for wall in ("hutan", "sawah", "masjid", "pantai", "bandar"):
            self.shell("am", "start", "-W", "-n", COMPONENT, "--es", "wallpaper", wall)
            time.sleep(1.8)
            self.screenshot("wall-" + wall)

    def spotlight_checks(self):
        # Menu bar -> Spotlight, type like the phone keyboard does (input text), the app shows up; BACK closes it.
        self.shell("am", "start", "-W", "-n", COMPONENT)
        root = self.hierarchy("spot-home")
        self.tap_node(root, "Spotlight")
        time.sleep(1.0)
        self.shell("input", "text", "play")
        root = self.wait_for("Play Store, Aplikasi", "spotlight", timeout=10)
        time.sleep(0.5)
        self.screenshot("spotlight")
        for _ in range(3):
            if not self.nodes(self.hierarchy("spot-close"), "Play Store, Aplikasi"):
                break
            self.key("KEYCODE_BACK", 0.6)
        if self.nodes(self.hierarchy("spot-closed"), "Play Store, Aplikasi"):
            raise AssertionError("BACK did not close Spotlight")
        self.report["spotlight"] = {"found": "Play Store", "closedWithBack": True}

    def weather_fx_preview(self):
        # Rain over the wallpaper (the emulator has no rain, so ask Home to preview it); back to normal after.
        self.shell("am", "start", "-W", "-n", COMPONENT, "--es", "weatherfx", "rain")
        time.sleep(2.0)
        self.screenshot("weather-rain")
        self.shell("am", "start", "-W", "-n", COMPONENT, "--es", "weatherfx", "stars")
        time.sleep(1.5)
        self.screenshot("weather-stars")
        self.shell("am", "start", "-W", "-n", COMPONENT, "--es", "weatherfx", "none")
        time.sleep(0.5)

    def wallpaper_choice_check(self):
        # Real-TV report: picking a new built-in wallpaper in Settings did not stick. Pick it with the remote, read it back.
        self.shell("am", "start", "-W", "-n", COMPONENT)
        time.sleep(1.0)
        self.key("KEYCODE_MENU")
        self.settings_row("Wallpaper", "wall-row", "Wallpaper & cuaca")
        self.key("KEYCODE_DPAD_CENTER")
        root = self.wait_for("Pantai malam", "wall-choose")
        self.tap_node(root, "Pantai malam")
        time.sleep(2.0)
        root = self.hierarchy("wall-chosen")
        if not any("Pantai" in (n.get("content-desc", "") + n.get("text", "")) and "malam" not in n.get("text", "") for n in root.iter("node")):
            raise AssertionError("Choosing Pantai malam did not stick in Settings")
        self.screenshot("wall-chosen")
        # Back to the default.
        self.settings_row("Wallpaper", "wall-row-2", "Wallpaper & cuaca")
        self.key("KEYCODE_DPAD_CENTER")
        self.wait_for("Pantai malam", "wall-choose-2")
        for _ in range(14):
            self.key("KEYCODE_DPAD_UP", 0.12)
        self.key("KEYCODE_DPAD_CENTER", 1.0)
        root = self.hierarchy("wall-restored")
        if not any("Klasik" in (n.get("content-desc", "") + n.get("text", "")) for n in root.iter("node")):
            raise AssertionError("Wallpaper did not return to Ikut waktu solat · Klasik")
        self.key("KEYCODE_BACK", 0.5)
        self.report["wallpaperChoice"] = {"pantaiSticks": True}

    def shelf_sky_splash(self):
        # Top Shelf: moving along the dock swaps the widgets for a big card of the focused app.
        self.shell("am", "start", "-W", "-n", COMPONENT)
        time.sleep(1.5)
        self.key("KEYCODE_DPAD_RIGHT", 0.4)
        self.key("KEYCODE_DPAD_LEFT", 1.0)
        self.screenshot("top-shelf")
        # Dynamic sky: preview dusk and night over the wallpaper.
        self.shell("am", "start", "-W", "-n", COMPONENT, "--es", "skyat", "19:05")
        time.sleep(1.5)
        self.screenshot("sky-dusk")
        self.shell("am", "start", "-W", "-n", COMPONENT, "--es", "skyat", "06:00")
        time.sleep(1.5)
        self.screenshot("sky-dawn")
        # Boot splash, forced (the emulator has been up for a while), caught mid-way.
        self.shell("am", "start", "-n", COMPONENT, "--ez", "splash", "true")
        time.sleep(0.9)
        self.screenshot("splash")
        time.sleep(2.0)
        self.screenshot("after-splash")

    def animation_record(self):
        # Record opening an app from the dock (system animations are off on this emulator, as on many TVs)
        # and keep a few frames, so the zoom can be seen. Soft: skipped without screenrecord/ffmpeg.
        import shutil
        self.shell("am", "start", "-W", "-n", COMPONENT)
        time.sleep(1.5)
        self.key("KEYCODE_DPAD_RIGHT", 0.8)
        label = self.focus(self.hierarchy("anim-focus"), "anim-focus")
        self.run("logcat", "-c")
        rec = subprocess.Popen(self.adb + ["shell", "screenrecord", "--time-limit", "4", "--size", "960x540", "/sdcard/anim.mp4"])
        time.sleep(1.0)
        self.shell("input", "keyevent", "KEYCODE_DPAD_CENTER")
        rec.wait(timeout=20)
        time.sleep(0.5)
        local = self.out / "anim.mp4"
        self.run("pull", "/sdcard/anim.mp4", str(local))
        frames = self.out / "anim-frames"
        frames.mkdir(exist_ok=True)
        if shutil.which("ffmpeg"):
            subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(local), "-vf", "fps=12", str(frames / "f%03d.png")], check=False)
        got = sorted(frames.glob("f*.png"))
        # Frames from just before the press to ~1 s after it.
        for i, f in enumerate(got[8:26:2]):
            shutil.copy(f, self.out / f"anim-{i}.png")
        motion = [l.split("ShelbyMotion")[-1].strip(": ") for l in self.run("logcat", "-d", "-s", "ShelbyMotion:I").splitlines() if "done" in l]
        self.report["animation"] = {"focused": label, "videoFrames": len(got), "motion": motion}
        self.shell("input", "keyevent", "KEYCODE_HOME")
        time.sleep(1.5)
        self.shell("am", "start", "-W", "-n", COMPONENT)
        time.sleep(1.5)

    def simple_settings_check(self):
        # Fresh installs get the simple Tetapan (Mockup G): no ADB Tools until Tunjuk lanjutan is on.
        self.key("KEYCODE_MENU", 1.5)
        root = self.wait_for("Tetapan", "settings-simple")
        labels = [(n.get("text") or "") + "|" + (n.get("content-desc") or "") for n in root.iter("node")]
        if any("ADB Tools" in l for l in labels):
            raise AssertionError("Simple mode should hide ADB Tools")
        self.screenshot("settings-simple")
        self.key("KEYCODE_BACK", 1.0)
        self.shell("am", "start", "-n", COMPONENT, "--ez", "settingsadvanced", "true")
        time.sleep(1.0)
        self.report["simpleSettings"] = True

    def setup_checks(self):
        # First run on a fresh install: the setup wizard walks through its six steps.
        self.wait_for("Selamat datang ke Shelby+", "setup-welcome", timeout=30)
        time.sleep(0.8)
        self.screenshot("setup-welcome")
        self.key("KEYCODE_DPAD_CENTER", 1.0)  # Mula
        self.wait_for("Johor, 4 zon", "setup-states")
        self.screenshot("setup-states")
        self.key("KEYCODE_DPAD_CENTER", 1.0)  # Johor (first state)
        self.wait_for("JHR02, Johor Bahru, Kota Tinggi, Mersing, Kulai", "setup-zone")
        self.screenshot("setup-zone")
        for key in ("KEYCODE_DPAD_DOWN", "KEYCODE_DPAD_RIGHT", "KEYCODE_DPAD_RIGHT"):
            self.key(key, 0.5)  # to Langkau, so the zone stays as the run expects
        self.key("KEYCODE_DPAD_CENTER", 1.0)
        self.wait_for("Pasukan kegemaran anda?", "setup-team")
        self.screenshot("setup-team")
        self.key("KEYCODE_DPAD_CENTER", 1.0)  # the current team
        self.wait_for("Pilih wallpaper", "setup-wallpaper")
        time.sleep(1.0)
        self.screenshot("setup-wallpaper")
        self.key("KEYCODE_DPAD_CENTER", 1.0)  # Gunung, the default
        self.wait_for("Jadikan Shelby+ butang Home", "setup-home")
        self.screenshot("setup-home")
        self.key("KEYCODE_DPAD_LEFT", 0.5)
        self.key("KEYCODE_DPAD_CENTER", 1.0)  # Langkau (no ADB on the emulator)
        self.wait_for("4 petua remote", "setup-tips")
        self.screenshot("setup-tips")
        self.key("KEYCODE_DPAD_CENTER", 1.5)  # Mula guna Shelby+
        self.report["setup"] = {"completed": True}

    def desktop_checks(self):
        # Gaya Home: Desktop (Mockups Z1, Z3): widgets on the wallpaper and the Mac-like icon dock.
        self.shell("am", "start", "-n", COMPONENT, "--es", "homestyle", "desktop")
        time.sleep(4.0)
        self.wait_for("Semua aplikasi", "desktop-home", timeout=20)
        time.sleep(1.5)
        self.screenshot("desktop-home")
        self.shell("am", "start", "-W", "-n", COMPONENT, "--es", "wallpaper", "bilik")
        time.sleep(2.0)
        self.screenshot("desktop-bilik")
        for _ in range(3):
            self.key("KEYCODE_DPAD_RIGHT", 0.5)
        time.sleep(0.8)
        self.screenshot("desktop-dock")
        self.shell("am", "start", "-n", COMPONENT, "--es", "dockstyle", "gelap")
        time.sleep(1.5)
        self.screenshot("desktop-dock-gelap")
        self.shell("am", "start", "-n", COMPONENT, "--es", "dockstyle", "cerah")
        time.sleep(1.0)
        # Z5: the time-of-day room, the "Sedang main" widget, the files stack and the widget editor.
        self.shell("am", "start", "-W", "-n", COMPONENT, "--es", "wallpaper", "bilik-siang")
        time.sleep(2.0)
        self.screenshot("desktop-siang")
        self.shell("am", "start", "-W", "-n", COMPONENT, "--ez", "mediademo", "true")
        time.sleep(2.5)
        root = self.hierarchy("desktop-player")
        if not any((n.get("content-desc") or "").startswith("Sedang dimainkan") for n in root.iter("node")):
            raise AssertionError("Desktop: the Sedang main widget did not show for the sample session")
        self.screenshot("desktop-player")
        self.shell("am", "start", "-W", "-n", COMPONENT, "--ez", "filesstack", "true")
        time.sleep(1.5)
        self.wait_for("Urus storan", "desktop-files", timeout=10)
        self.screenshot("desktop-files")
        self.key("KEYCODE_BACK", 1.0)
        self.shell("am", "start", "-W", "-n", COMPONENT, "--ez", "widgeteditor", "true")
        time.sleep(1.5)
        self.wait_for("Susun widget", "desktop-editor", timeout=10)
        self.key("KEYCODE_DPAD_DOWN", 0.4)
        self.key("KEYCODE_DPAD_RIGHT", 0.4)  # pick up "Jam analog"
        self.key("KEYCODE_DPAD_DOWN", 0.6)   # move it below Solat
        self.screenshot("desktop-editor")
        self.key("KEYCODE_DPAD_CENTER", 0.5)  # put it down
        self.key("KEYCODE_BACK", 1.0)
        self.screenshot("desktop-arranged")
        self.shell("am", "start", "-W", "-n", COMPONENT, "--ez", "widgeteditor", "true")
        time.sleep(1.5)
        self.wait_for("Asal semula", "desktop-editor-2", timeout=10)
        root = self.hierarchy("desktop-editor-2")
        self.tap_node(root, "Asal semula")
        time.sleep(1.0)
        self.shell("am", "start", "-n", COMPONENT, "--es", "homestyle", "tv")
        time.sleep(4.0)
        self.wait_for("Semua aplikasi", "desktop-back", timeout=20)
        self.report["desktop"] = True

    def ramadan_checks(self):
        # Ramadan mode preview: Home as on day 12 (real JAKIM times where known), then the berbuka screen.
        self.shell("am", "start", "-n", COMPONENT, "--ez", "ramadandemo", "true")
        time.sleep(2.0)
        root = self.wait_for("Berbuka", "ramadan-home", timeout=12)
        if not any("RAMADAN" in (n.get("text") or "") for n in root.iter("node")):
            raise AssertionError("Ramadan preview did not show the Ramadan eyebrow")
        self.screenshot("ramadan-home")
        self.shell("am", "start", "-n", COMPONENT, "--ez", "berbukademo", "true")
        self.wait_for("Selamat berbuka puasa", "ramadan-berbuka", timeout=12)
        time.sleep(0.8)
        self.screenshot("ramadan-berbuka")
        self.key("KEYCODE_BACK", 1.0)
        self.shell("am", "start", "-n", COMPONENT, "--ez", "ramadandemo", "false")
        time.sleep(1.5)
        self.report["ramadan"] = {"preview": True}

    def radio_checks(self):
        # Radio panel opens from the launcher; playing depends on the emulator's network, so that part is soft.
        self.shell("am", "start", "-n", COMPONENT, "--ez", "radio", "true")
        self.wait_for("RADIO  ·  MALAYSIA", "radio-panel", timeout=15)
        played = False
        for _ in range(20):  # the station list comes from radio-browser.info
            root = self.hierarchy("radio-list")
            if any(", " in (n.get("content-desc") or "") and n.get("focusable") == "true" and n.get("class", "").endswith("View") for n in root.iter("node")):
                break
            time.sleep(1)
        self.screenshot("radio-panel")
        self.key("KEYCODE_DPAD_CENTER", 6.0)  # the first station has focus
        root = self.hierarchy("radio-now")
        played = any((n.get("content-desc") or "").startswith("Radio sedang dimainkan") for n in root.iter("node"))
        self.screenshot("radio-now")
        if played:
            self.key("KEYCODE_DPAD_UP", 0.8)  # controls show for a few seconds
            self.screenshot("radio-controls")
            self.key("KEYCODE_BACK", 1.5)
            self.screenshot("home-radio")
            self.shell("am", "start", "-n", COMPONENT, "--ez", "radio_now", "true")
            time.sleep(1.5)
            self.key("KEYCODE_MEDIA_STOP", 1.0)
        else:
            focused = [n.get("content-desc") or n.get("class") for n in root.iter("node") if n.get("focused") == "true"]
            print("radio: not playing; focused=", focused)
            print(self.shell("logcat", "-d", "-s", "ShelbyRadio:*", "AndroidRuntime:E", "MediaPlayer:*")[-4000:])
            self.key("KEYCODE_BACK", 1.0)
            self.key("KEYCODE_BACK", 1.0)
        self.shell("am", "start", "-n", COMPONENT)
        time.sleep(1.0)
        self.report["radio"] = {"panelOpened": True, "played": played}

    def rest_screen_checks(self):
        # Preview from Settings (same view as the screensaver); any key closes it.
        self.key("KEYCODE_MENU")
        self.settings_row("Pratonton skrin rehat", "rest-row", "Jam & skrin rehat")
        self.key("KEYCODE_DPAD_CENTER", 1.5)
        root = self.hierarchy("rest-preview")
        if not any(n.get("content-desc", "") == "Skrin rehat Shelby+" for n in root.iter("node")):
            raise AssertionError("Rest screen preview did not open")
        time.sleep(2)
        self.screenshot("rest-preview")
        self.key("KEYCODE_BACK", 1.0)
        self.close_settings()
        # Best effort: the real screensaver, as the TV would start it (reported, never fails the run).
        info = {}
        try:
            self.shell("settings", "put", "secure", "screensaver_components", "dev.shelbyplus.launcher/.ShelbyDream")
            self.shell("settings", "put", "secure", "screensaver_enabled", "1")
            self.shell("am", "start", "-n", "com.android.systemui/.Somnambulator", check=False)
            time.sleep(4)
            info["dreaming"] = "ShelbyDream" in self.shell("dumpsys", "dreams", check=False)
            if info["dreaming"]:
                self.screenshot("dream")
            self.key("KEYCODE_DPAD_CENTER", 1.0)
        except Exception as exc:
            info["error"] = str(exc)[-200:]
        self.report["restScreen"] = {"preview": True, **info}

    def watch_next_checks(self):
        # Baru dibuka: an app opened outside Shelby+ shows once usage access is granted (stand-in for ADB Tools).
        self.shell("appops", "set", PACKAGE, "GET_USAGE_STATS", "allow", check=False)
        # Off by default (the row shows real "continue watching" only); turn it on like the owner would.
        self.key("KEYCODE_MENU")
        self.settings_row("Baru dibuka (bila tiada Teruskan menonton)", "recent-toggle", "Home & paparan")
        self.key("KEYCODE_DPAD_CENTER", 0.8)
        self.close_settings()
        self.shell("am", "start", "-W", "-n", "dev.shelbyplus.dockfixture.dock02/dev.shelbyplus.dockfixture.MainActivity")
        time.sleep(2)
        self.shell("am", "start", "-W", "-n", COMPONENT)
        self.wait_for("Baru dibuka", "recent-hint", timeout=25)  # the hint under the apps
        time.sleep(0.6)
        self.key("KEYCODE_DPAD_DOWN", 1.0)  # DOWN from the apps unfolds the row
        root = self.wait_for("aplikasi yang anda buka baru-baru ini", "recent-apps", timeout=10)
        recent = [n.get("content-desc", "") for n in root.iter("node") if n.get("content-desc", "").startswith("Ujian Dock 02,")]
        if not recent:
            raise AssertionError("Baru dibuka did not list the app that was just opened")
        self.report["recentApps"] = {"shown": True, "card": recent[0]}
        time.sleep(0.8)
        self.screenshot("recent-apps")
        # A real app (test fixture) publishes a Watch Next row through Android's TV provider.
        fixture = "dev.shelbyplus.dockfixture.dock01/dev.shelbyplus.dockfixture.MainActivity"
        self.shell("am", "start", "-W", "-n", fixture, "--ez", "watchnext", "true")
        time.sleep(2)
        self.shell("am", "start", "-W", "-n", COMPONENT)
        root = self.wait_for("Teruskan menonton", "watch-next", timeout=25)
        label = ""
        time.sleep(0.6)
        for _ in range(3):
            self.key("KEYCODE_DPAD_DOWN", 0.9)
            label = self.focus(self.hierarchy("watch-next-focus"), "watch-next-focus")
            if label.startswith("Ujian Teruskan Menonton"):
                break
        if not label.startswith("Ujian Teruskan Menonton"):
            raise AssertionError(f"D-pad did not reach the Teruskan menonton card (focus: {label})")
        time.sleep(0.8)
        self.screenshot("watch-next")
        self.key("KEYCODE_DPAD_CENTER", 2.5)
        top = self.shell("dumpsys", "activity", "activities")
        opened = bool(re.search(r"(topResumedActivity|mResumedActivity|ResumedActivity).*dockfixture\.dock01", top))
        self.report["watchNext"] = {"cardShown": True, "cardLabel": label, "openedApp": opened}
        if not opened:
            raise AssertionError("OK on the Teruskan menonton card did not open its app")
        self.shell("am", "start", "-W", "-n", COMPONENT)
        time.sleep(1)

    def adb_tools_checks(self):
        # Best effort (reported, never fails the run): put the emulator's adbd on TCP 5555 like a TV
        # with network debugging, then connect from the real ADB Tools row and accept the real prompt.
        info = {"attempted": True}
        try:
            # The emulator's adbd does not open TCP 5555 inside the guest, but the emulator exposes that same
            # adbd on the host's port 5555; tunnel the guest's 127.0.0.1:5555 there (real adbd, real prompt).
            info["reverse"] = self.run("reverse", "tcp:5555", "tcp:5555", timeout=30, check=False)
            time.sleep(2)
            info["tcpPort"] = self.shell("getprop", "service.adb.tcp.port", check=False)
            listening = self.shell("cat", "/proc/net/tcp", "/proc/net/tcp6", check=False)
            info["listening5555"] = ":15B3 " in listening and " 0A " in listening
            info["adbd"] = self.shell("ps", "-A", "-o", "PID,ARGS", check=False).count("adbd")
            info["netLines"] = [l.strip()[:60] for l in listening.splitlines() if " 0A " in l][:8]
            self.shell("am", "start", "-W", "-n", COMPONENT, timeout=40)
            self.key("KEYCODE_MENU")
            self.settings_row("Sambungan", "adb-settings", "ADB Tools")
            self.screenshot("settings-adb")
            self.key("KEYCODE_DPAD_CENTER")
            deadline = time.monotonic() + 70
            prompted = connected = False
            dump_errors = 0
            while time.monotonic() < deadline:
                try:
                    root = self.hierarchy("adb-connect")
                except Exception as dump_error:  # uiautomator can miss a frame while a system prompt opens
                    dump_errors += 1
                    info["dumpError"] = str(dump_error)[-160:]
                    if dump_errors == 2:
                        try:
                            self.screenshot("adb-prompt")
                        except Exception:
                            pass
                    time.sleep(1.5)
                    continue
                texts = [(n.get("text", "") or "") for n in root.iter("node")]
                always = next((t for t in texts if t.lower().startswith("always allow") or t.startswith("Sentiasa benarkan")), None)
                if always:
                    prompted = True
                    self.screenshot("adb-prompt")
                    self.tap_node(root, always)
                    root = self.hierarchy("adb-prompt-checked")
                    for label in ("Allow", "OK", "Benarkan"):
                        if self.nodes(root, label):
                            self.tap_node(root, label)
                            break
                    continue
                if any(n.get("content-desc", "").startswith("Sambungan, Bersambung") for n in root.iter("node")):
                    connected = True
                    break
                if self.nodes(root, "Tidak dapat bersambung"):
                    info["message"] = " | ".join(t for t in texts if len(t) > 20)
                    break
                time.sleep(1)
            info.update({"prompted": prompted, "connected": connected})
            self.screenshot("adb-connected")
            if connected:
                self.settings_row("TV Debloat", "adb-debloat-row", "ADB Tools")
                self.key("KEYCODE_DPAD_CENTER")
                root = self.wait_for_prefix("TV Debloat  ·", "adb-debloat", 40)
                texts = [n.get("text", "") for n in root.iter("node")]
                info["debloatListed"] = sum(1 for t in texts if "·" in t or t.startswith("★"))
                info["protectedShown"] = any("dilindungi" in t for t in texts)
                self.screenshot("adb-debloat")
                self.key("KEYCODE_BACK", 0.6)
        except Exception as exc:
            info["error"] = str(exc)
        self.report["adbTools"] = info

    def wait_for_prefix(self, prefix: str, name: str, timeout: float) -> ET.Element:
        deadline = time.monotonic() + timeout
        while True:
            root = self.hierarchy(name)
            if any(n.get("text", "").startswith(prefix) for n in root.iter("node")):
                return root
            if time.monotonic() >= deadline:
                raise AssertionError(f"Native UI element not found: {prefix}")
            time.sleep(0.5)

    def execute(self):
        self.guard()
        self.report["homeBeforeInstall"] = self.home_handler()
        if self.args.fixture_dir:
            fixture_apks=sorted(Path(self.args.fixture_dir).rglob("*-debug.apk"))
            if len(fixture_apks)!=8:raise AssertionError("Expected exactly eight test-only dock fixture APKs")
            for fixture in fixture_apks:
                if "Success" not in self.run("install","-r",str(fixture),timeout=120):raise AssertionError("Emulator fixture install failed")
        if self.args.apk:
            apk = Path(self.args.apk).resolve()
            self.report["apk"] = {"name": apk.name, "bytes": apk.stat().st_size,
                                   "sha256": hashlib.sha256(apk.read_bytes()).hexdigest()}
            installed = self.run("install", "-r", str(apk), timeout=120)
            if "Success" not in installed:
                raise AssertionError(f"APK install did not succeed: {installed}")
        package_dump = self.shell("dumpsys", "package", PACKAGE)
        (self.out / "package.txt").write_text(package_dump, encoding="utf-8")
        if f"versionName={self.args.version}" not in package_dump:
            raise AssertionError(f"Installed launcher version is not {self.args.version}")
        # Stands in for the one-off permission (asked on the TV, or granted through ADB Tools).
        self.shell("pm", "grant", PACKAGE, "android.permission.READ_TV_LISTINGS", check=False)
        self.report["homeBeforeLaunch"] = self.home_handler()
        self.run("logcat", "-c")
        self.key("KEYCODE_WAKEUP", 0.1)
        started = self.shell("am", "start", "-W", "-n", COMPONENT, timeout=40)
        (self.out / "start.txt").write_text(started, encoding="utf-8")
        self.setup_checks()
        self.simple_settings_check()
        root = self.wait_for("Semua aplikasi", "home-ready", timeout=25)
        time.sleep(1.5)
        root = self.hierarchy("home-loaded")
        self.focus(root, "home-initial")
        self.resumed()
        initial_pid = self.shell("pidof", PACKAGE)
        if not initial_pid:
            raise AssertionError("Native launcher process is absent")
        self.screenshot("home")
        if self.args.fixture_dir:self.dock_scroll_checks()
        for index, key in enumerate(["KEYCODE_DPAD_LEFT", "KEYCODE_DPAD_RIGHT", "KEYCODE_DPAD_RIGHT"]):
            self.key(key)
            self.focus(self.hierarchy("dock-navigation"), f"dock-{index}")
        time.sleep(0.4)
        self.screenshot("dock-focused")
        self.key("KEYCODE_DPAD_DOWN")  # DOWN from the dock opens all apps.
        root = self.wait_for("Kembali ke Home", "all-apps")
        self.focus(root, "grid-initial")
        self.screenshot("all-apps")
        for index, key in enumerate(["KEYCODE_DPAD_RIGHT", "KEYCODE_DPAD_DOWN", "KEYCODE_DPAD_LEFT", "KEYCODE_DPAD_UP"]):
            self.key(key)
            self.focus(self.hierarchy("grid-navigation"), f"grid-{index}")
        # Folders: OK opens the focused folder as a glass panel; BACK returns to the folders, then Home.
        self.key("KEYCODE_DPAD_DOWN", 0.5)  # from the search pill back to the first folder
        self.screenshot("all-apps-folders")
        width = int(self.shell("wm", "size").split()[-1].split("x")[0])
        for node in self.hierarchy("folder-row").iter("node"):
            desc = node.get("content-desc", "")
            if desc.endswith(" aplikasi") and node.get("focusable") == "true" and "," in desc:
                left, right = [int(v) for v in re.findall(r"\d+", node.get("bounds", ""))[0::2][:2]]
                if left < 0 or right > width:
                    raise AssertionError(f"Folder tile runs off screen: {desc} {node.get('bounds')}")
        self.key("KEYCODE_DPAD_CENTER", 1.0)
        root = self.hierarchy("folder-open")
        if not any("BACK kembali ke folder" in n.get("text", "") for n in root.iter("node")):
            raise AssertionError("OK on a folder did not open it")
        self.screenshot("all-apps-folder")
        self.key("KEYCODE_BACK", 0.8)
        root = self.hierarchy("folder-closed")
        if any("BACK kembali ke folder" in n.get("text", "") for n in root.iter("node")):
            raise AssertionError("BACK did not return from the folder to the folder row")
        self.key("KEYCODE_BACK")
        root = self.wait_for("Waktu solat. Tekan OK untuk lihat semua waktu.", "home-return")
        if self.nodes(root, "Kembali ke Home"):
            raise AssertionError("BACK did not close the all-apps grid")
        self.focus(root, "home-restored")
        self.football_checks()
        self.control_center_checks()
        self.spotlight_checks()
        self.weather_fx_preview()
        self.shelf_sky_splash()
        self.wallpaper_choice_check()
        self.animation_record()
        self.key("KEYCODE_MENU")
        self.wait_for("Tetapan", "settings")
        time.sleep(0.5)
        self.screenshot("settings")
        # A long page: the focused row must never be cut by the title or the hint (real-TV report).
        for row in ("Cara bermula", "Sambungan"):
            root = self.settings_row(row, "adb-rows", "ADB Tools")
            if row == "Cara bermula":
                time.sleep(0.6)
                root = self.hierarchy("adb-rows-settled")
            self.row_inside(root, "ADB Tools", row)
        self.screenshot("settings-adb-scrolled")
        self.settings_row("Wi-Fi", "settings-tv", "Tetapan TV")
        self.screenshot("settings-tv")
        self.key("KEYCODE_DPAD_CENTER")
        self.wait_for("‹  TETAPAN TV", "tv-pages")
        time.sleep(0.6)
        self.screenshot("tv-wifi")
        self.key("KEYCODE_DPAD_DOWN", 0.6)
        if self.focus(self.hierarchy("tv-adblock"), "tv-adblock") != "Sekat iklan":
            raise AssertionError("Tetapan TV pages: D-pad did not reach Sekat iklan")
        time.sleep(0.5)
        self.screenshot("tv-adblock")
        for _ in range(2):
            self.key("KEYCODE_DPAD_DOWN", 0.4)
        root = self.hierarchy("tv-bunyi")
        if self.focus(root, "tv-bunyi") != "Bunyi":
            raise AssertionError("Tetapan TV pages: D-pad did not reach Bunyi")
        self.key("KEYCODE_DPAD_RIGHT", 0.5)
        before = self.focus(self.hierarchy("tv-volume"), "tv-volume")
        if not before.startswith("Kelantangan,"):
            raise AssertionError("Bunyi page did not focus the volume slider")
        self.key("KEYCODE_DPAD_LEFT", 0.5)
        after = self.focus(self.hierarchy("tv-volume-after"), "tv-volume-after")
        self.report["tvPages"] = {"volumeBefore": before, "volumeAfter": after}
        self.screenshot("tv-bunyi")
        self.key("KEYCODE_DPAD_RIGHT", 0.3)  # put the volume back
        self.key("KEYCODE_BACK", 0.5)
        self.key("KEYCODE_DPAD_DOWN", 0.5)
        if self.focus(self.hierarchy("tv-paparan"), "tv-paparan") != "Paparan":
            raise AssertionError("Tetapan TV pages: D-pad did not reach Paparan")
        time.sleep(0.6)
        self.screenshot("tv-paparan")
        self.key("KEYCODE_BACK", 0.6)
        if self.nodes(self.hierarchy("tv-closed"), "‹  TETAPAN TV"):
            raise AssertionError("BACK did not close the Tetapan TV pages")
        self.settings_row("Pasukan kegemaran", "settings-football", "Bola sepak")
        self.screenshot("settings-football")
        self.close_settings()
        self.azan_checks()
        self.remote_checks()
        self.safe_area_checks()
        if self.args.fixture_dir:
            self.watch_next_checks()
        if self.args.zone:
            self.configure_prayer()
        self.radio_checks()
        self.ramadan_checks()
        self.desktop_checks()
        self.rest_screen_checks()
        self.resumed()
        if self.shell("pidof", PACKAGE) != initial_pid:
            raise AssertionError("Launcher process restarted during native smoke")
        self.report["homeAfterRun"] = self.home_handler()
        if self.report["homeAfterRun"] != self.report["homeBeforeLaunch"]:
            raise AssertionError("Home handler changed while launcher UI was tested")
        crashes = self.run("logcat", "-d", "-b", "crash")
        (self.out / "crash-log.txt").write_text(crashes, encoding="utf-8")
        if PACKAGE in crashes and "FATAL EXCEPTION" in crashes:
            raise AssertionError("Native launcher crash was recorded")
        self.report["checks"] = ["exact APK install", "native activity resumed",
                                  "D-pad macOS dock/grid traversal", "favourite team card/details", "football pills/prayer chips rows", "two-pane settings + TV hub", "azan test service/overlay/BACK", "horizontal dock beyond five apps", "grid BACK", "football cards/tabs/BACK", "settings MENU/BACK",
                                  "native screencap files", "process stable", "Home handler unchanged",
                                  "no launcher crash"]
        self.report["status"] = "passed"
        self.adb_tools_checks()


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Explicit emulator serial, e.g. emulator-5554")
    parser.add_argument("--adb", default=os.environ.get("ADB", "adb"))
    parser.add_argument("--apk", help="Exact APK file to install and test")
    parser.add_argument("--fixture-dir", help="Emulator-only regression APKs; never delivered to TV users")
    parser.add_argument("--output", default="native-preview")
    parser.add_argument("--zone", default="", help="Optional real JAKIM zone through normal native UI")
    parser.add_argument("--require-live-prayer", action="store_true")
    parser.add_argument("--version", default="0.38.1", help="Expected launcher versionName")
    args = parser.parse_args()
    smoke = NativeSmoke(args)
    try:
        smoke.execute()
    except Exception as exc:
        smoke.report["status"] = "failed"
        smoke.report["error"] = str(exc)
        # Evidence collection stays on the already-validated emulator only.
        if smoke.report.get("serial"):
            try:
                smoke.screenshot("failure")
                (smoke.out / "logcat.txt").write_text(smoke.run("logcat", "-d", "-t", "500"), encoding="utf-8")
                print("--- crash buffer ---\n" + smoke.run("logcat", "-d", "-b", "crash")[-6000:], file=sys.stderr)
                print("--- launcher log ---\n" + "\n".join(l for l in smoke.run("logcat", "-d", "-t", "800").splitlines() if "shelby" in l.lower() or "AndroidRuntime" in l)[-6000:], file=sys.stderr)
            except Exception as evidence_error:
                smoke.report["evidenceError"] = str(evidence_error)
        print(f"Native launcher smoke FAILED: {exc}", file=sys.stderr)
        return 1
    finally:
        (smoke.out / "native-report.json").write_text(json.dumps(smoke.report, ensure_ascii=False, indent=2), encoding="utf-8")
    print("Native launcher smoke passed; screenshots are from the Android emulator APK.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
