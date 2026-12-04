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
        output = self.shell("uiautomator", "dump", "--compressed", remote, timeout=30)
        (self.out / f"{self.counter:02d}-dump-log.txt").write_text(output)
        local = self.out / f"{self.counter:02d}-{name}.xml"
        self.run("pull", remote, str(local))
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
            root = self.settings_row("Zon waktu solat", "zone-settings")
            self.tap_node(root, "Zon waktu solat")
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
                if self.nodes(root, "Waktu solat. Tekan OK untuk memilih zon.") and not self.nodes(root, "Simpan zon"):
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
        # Reach sports from the actual dock using the remote; do not inject data.
        self.key("KEYCODE_DPAD_UP")  # Apps row (from the favourites dock).
        self.key("KEYCODE_DPAD_UP")  # Football pills; the first is always EPL.
        root = self.hierarchy("football-epl-focus")
        if not self.focus(root, "football-epl").startswith("EPL."):
            raise AssertionError("D-pad UP did not reach the EPL match pill")
        self.key("KEYCODE_DPAD_UP")
        root = self.hierarchy("chips-focus")
        if self.focus(root, "prayer-chips") != "Waktu solat. Tekan OK untuk memilih zon.":
            raise AssertionError("D-pad UP from football did not reach the prayer chips")
        self.key("KEYCODE_DPAD_DOWN")
        root = self.hierarchy("football-back-focus")
        if not self.focus(root, "football-epl-again").startswith("EPL."):
            raise AssertionError("D-pad DOWN from prayer chips did not return to football")
        self.screenshot("home-football-focus")
        self.key("KEYCODE_DPAD_CENTER")
        root = self.wait_for("Bola sepak", "football-details")
        deadline = time.monotonic() + 50
        while not any("Disemak" in n.get("text", "") for n in root.iter("node")) and time.monotonic() < deadline:
            time.sleep(1)
            root = self.hierarchy("football-fetch")
        if not any("Disemak" in n.get("text", "") for n in root.iter("node")):
            raise AssertionError("Native EPL source data did not load; no fixtures were injected")
        self.screenshot("football-epl")
        self.key("KEYCODE_DPAD_RIGHT")
        self.key("KEYCODE_DPAD_CENTER")
        deadline = time.monotonic() + 18
        while True:
            root = self.hierarchy("football-malaysia-details")
            if any(n.get("text", "").startswith("Liga Super Malaysia · TheSportsDB · Disemak") for n in root.iter("node")):
                break
            if time.monotonic() >= deadline:
                raise AssertionError("Remote OK did not switch the actual detail content to Malaysia")
            time.sleep(0.5)
        self.screenshot("football-malaysia")
        texts = [n.get("text", "") for n in root.iter("node")]
        self.report["football"] = {
            "source": "native panel -> ESPN / TheSportsDB HTTPS; no score injection",
            "malaysiaVisible": any(t.startswith("Liga Super Malaysia · TheSportsDB · Disemak") for t in texts),
            "resultScoreVisible": any(re.fullmatch(r"[0-9]+ – [0-9]+", t) for t in texts),
            "periodicUpdateLabelVisible": any("Kemas kini berkala" in t for t in texts),
            "dataCheckLabelVisible": any("Disemak" in t for t in texts),
            "historicalWarningVisible": any("Rekod lama" in t or "rekod lama" in t for t in texts),
        }
        if not (self.report["football"]["dataCheckLabelVisible"] and self.report["football"]["malaysiaVisible"] and self.report["football"]["periodicUpdateLabelVisible"]):
            raise AssertionError("Native Malaysia source data did not load")
        self.key("KEYCODE_BACK")
        root = self.wait_for("BOLA SEPAK", "football-back")
        if self.nodes(root, "Tutup"):
            raise AssertionError("BACK did not close football details")
        self.screenshot("home-football")

    def settings_row(self, value: str, name: str) -> ET.Element:
        # Settings is a scrolling side sheet; move down with the remote until the row is on screen.
        self.wait_for("Tetapan", name)
        return self.scroll_to(value, name)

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
        root = self.settings_row("Uji azan", "azan-settings")
        self.tap_node(root, "Uji azan")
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
        self.settings_row("Kelantangan azan", "azan-volume-row")
        self.settings_row("Mod jam", "clock-screen-row")
        self.key("KEYCODE_BACK", 1.0)
        self.report["azan"] = {"testServiceStarted": True, "overlayShown": True, "backStops": True, "volumeAndClockRows": True,
                               "audio": "built-in generated chime; no recording bundled"}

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
        root = self.settings_row("Remote telefon", "remote-settings")
        self.tap_node(root, "Remote telefon")
        root = self.wait_for("Lupakan semua telefon", "remote-dialog")
        self.screenshot("remote-dialog")
        code = next((n.get("content-desc", "")[4:] for n in root.iter("node") if re.fullmatch(r"Kod [0-9]{6}", n.get("content-desc", ""))), "")
        if not code:
            raise AssertionError("Remote pairing code is not shown on the TV")
        self.run("forward", "tcp:18642", "tcp:8642")
        status, page, _ = self.http("GET", "/")
        if status != 200 or b"Shelby+ Remote" not in page:
            raise AssertionError(f"Remote page not served ({status})")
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
            root=self.settings_row("Ruang tepi skrin","safe-area-settings")
            self.tap_node(root,"Ruang tepi skrin")
            root=self.wait_for(choice,"safe-area-options")
            self.tap_node(root,choice)
            root=self.hierarchy("safe-area-selected")
            if self.nodes(root,choice):
                self.key("KEYCODE_DPAD_CENTER")
            self.shell("am","start","-W","-n",COMPONENT)
            self.key("KEYCODE_DPAD_LEFT",0.5)
            root=self.hierarchy("safe-area-home")
            label=self.focus(root,f"safe-area-{percent}")
            if label!="Input TV":raise AssertionError("Safe-area test could not focus the first dock card")
            node=next(n for n in root.iter("node") if n.get("focused")=="true")
            x1,y1,x2,y2=map(int,re.findall(r"[0-9]+",node.get("bounds")))
            width,height=map(int,re.findall(r"[0-9]+",self.report["screenSize"])[-2:])
            grow=(x2-x1)*0.03  # focused cards scale 1.06
            if x1<width*percent/100-3-grow or x1>width*percent/100+22+grow or y2>height*(1-percent/100)+3:
                raise AssertionError("Focused card is outside the configured screen margins")
            self.screenshot(f"safe-area-{percent}")
        self.report["safeArea"]={"defaultPercent":5,"sevenPercentNativeSettingVerified":True,"restoredPercent":5,"changesTVSystemSettings":False}

    def dock_scroll_checks(self):
        # Real installed test APKs, not invented PackageManager entries or app banners.
        visited=[]
        root=self.hierarchy("dock-scroll-start")
        label=self.focus(root,"dock-scroll-start")
        visited.append(label)
        density_text=self.shell("wm","density")
        density=int(re.findall(r"[0-9]+",density_text)[-1])/160
        screen_width,screen_height=map(int,re.findall(r"[0-9]+",self.report["screenSize"])[-2:])
        for index in range(18):
            self.key("KEYCODE_DPAD_RIGHT",0.5)
            root=self.hierarchy("dock-scroll-right")
            label=self.focus(root,f"dock-right-{index}")
            node=next(n for n in root.iter("node") if n.get("focused")=="true")
            x1,y1,x2,y2=map(int,re.findall(r"[0-9]+",node.get("bounds")))
            if x2-x1 < screen_height*150/720*.96:
                raise AssertionError("Focused dock card is horizontally clipped")
            grow=(x2-x1)*0.03
            if y2>screen_height*.95+3 or x1<screen_width*.05-3-grow or x2>screen_width*.95+3+grow:
                raise AssertionError("Focused dock card escaped the default 5% safe area")
            if label in visited and label!=visited[-1]:
                raise AssertionError("Dock focus jumped backwards during right traversal")
            visited.append(label)
            if label=="Ujian Dock 08":break
        if len(set(visited))<=5 or label!="Ujian Dock 08":
            raise AssertionError("Right traversal did not reveal all eight installed regression apps")
        self.screenshot("dock-last-app")
        # A real package-replacement broadcast must not reset the selected card.
        fixture=sorted(Path(self.args.fixture_dir).rglob("*-debug.apk"))[0]
        self.run("install","-r",str(fixture),timeout=120)
        time.sleep(2)
        root=self.hierarchy("dock-package-refresh")
        if self.focus(root,"dock-after-package-refresh")!="Ujian Dock 08":
            raise AssertionError("Catalog refresh reset the selected app")
        for index in range(18):
            self.key("KEYCODE_DPAD_LEFT",0.35)
            root=self.hierarchy("dock-scroll-left")
            label=self.focus(root,f"dock-left-{index}")
            if label=="Input TV":break
        if label!="Input TV":raise AssertionError("Left traversal did not return to the first card")
        self.screenshot("dock-first-app")
        self.report["dockScroll"]={"installedTestApps":8,"testAppPrefix":"dev.shelbyplus.dockfixture.","rightVisited":visited,"lastAppReached":True,"returnedToFirst":True,"focusedCardInsideSafeArea":True,"focusPreservedOnPackageRefresh":True}
        self.key("KEYCODE_DPAD_RIGHT")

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
        self.report["homeBeforeLaunch"] = self.home_handler()
        self.run("logcat", "-c")
        self.key("KEYCODE_WAKEUP", 0.1)
        started = self.shell("am", "start", "-W", "-n", COMPONENT, timeout=40)
        (self.out / "start.txt").write_text(started, encoding="utf-8")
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
        self.screenshot("dock-focused")
        self.key("KEYCODE_DPAD_DOWN")  # Floating favourites dock.
        fav = self.focus(self.hierarchy("favourites"), "favourites")
        if "kegemaran" not in fav and fav != "Semua aplikasi":
            raise AssertionError("D-pad DOWN from the apps row did not reach the favourites dock")
        self.key("KEYCODE_DPAD_DOWN")  # DOWN from the bottom row opens all apps.
        root = self.wait_for("Kembali ke Home", "all-apps")
        self.focus(root, "grid-initial")
        self.screenshot("all-apps")
        for index, key in enumerate(["KEYCODE_DPAD_RIGHT", "KEYCODE_DPAD_DOWN", "KEYCODE_DPAD_LEFT", "KEYCODE_DPAD_UP"]):
            self.key(key)
            self.focus(self.hierarchy("grid-navigation"), f"grid-{index}")
        self.key("KEYCODE_BACK")
        root = self.wait_for("Waktu solat. Tekan OK untuk memilih zon.", "home-return")
        if self.nodes(root, "Kembali ke Home"):
            raise AssertionError("BACK did not close the all-apps grid")
        self.focus(root, "home-restored")
        self.football_checks()
        self.key("KEYCODE_MENU")
        self.wait_for("Tetapan", "settings")
        self.screenshot("settings")
        self.key("KEYCODE_BACK")
        self.azan_checks()
        self.remote_checks()
        self.safe_area_checks()
        if self.args.zone:
            self.configure_prayer()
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
                                  "D-pad dock/grid traversal", "football pills/prayer chips rows", "favourites dock", "azan test service/overlay/BACK", "horizontal dock beyond five apps", "grid BACK", "football cards/tabs/BACK", "settings MENU/BACK",
                                  "native screencap files", "process stable", "Home handler unchanged",
                                  "no launcher crash"]
        self.report["status"] = "passed"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Explicit emulator serial, e.g. emulator-5554")
    parser.add_argument("--adb", default=os.environ.get("ADB", "adb"))
    parser.add_argument("--apk", help="Exact APK file to install and test")
    parser.add_argument("--fixture-dir", help="Emulator-only regression APKs; never delivered to TV users")
    parser.add_argument("--output", default="native-preview")
    parser.add_argument("--zone", default="", help="Optional real JAKIM zone through normal native UI")
    parser.add_argument("--require-live-prayer", action="store_true")
    parser.add_argument("--version", default="0.5.1", help="Expected launcher versionName")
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
