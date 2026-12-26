"""Does it ring? Run against an emulator with the debug APK installed:  python3 ci/alarms.py

Four rings, all over a PIN-locked screen: ordinary, in deep Doze, under Do Not Disturb, and after a
restart that nobody has unlocked. For each: did our alarm sound start, did the page come up, did a
press on the green button stop it, how late was it, and how long after the alarm's minute the page was
seen (a software emulator, just restarted, can take many seconds to draw it). A fifth ring comes with the
phone unlocked and another app open. Writes results/alarms.json.
"""

import json
import re
import subprocess
import sys
import time
from datetime import datetime, timedelta
from pathlib import Path

PKG = "dawa.awaaz"
DATA = f"/data/user_de/0/{PKG}/files/dawa"
SHOTS = Path("shots")


def adb(*args, check=True, stdin=None, binary=False):
    done = subprocess.run(["adb", *args], capture_output=True, input=stdin, check=False, timeout=600)
    if check and done.returncode:
        sys.exit(f"adb {' '.join(args)} failed: {done.stderr.decode(errors='replace')}")
    return done.stdout if binary else done.stdout.decode(errors="replace")


def shell(command, check=False):
    return adb("shell", command, check=check)


def device_now():
    return datetime.strptime(shell("date '+%Y-%m-%d %H:%M:%S'", check=True).strip(), "%Y-%m-%d %H:%M:%S")


def put(name, data):
    adb("shell", f"run-as {PKG} sh -c 'cat > {DATA}/{name}'", stdin=data)


def status():
    try:
        return json.loads(shell(f"run-as {PKG} cat {DATA}/status.json"))
    except json.JSONDecodeError:
        return {}


def uid():
    found = re.search(rf"package:{PKG} uid:(\d+)", shell("cmd package list packages -U"))
    if not found:
        sys.exit("cannot find the app's uid")
    return found.group(1)


def players():
    return [line.strip() for line in shell("dumpsys audio").splitlines() if "AudioPlaybackConfiguration" in line]


def sounding():
    """Is an alarm-usage player of ours running?"""
    mine = f"u/pid:{uid()}/"
    return any(mine in line and "state:started" in line and "USAGE_ALARM" in line for line in players())


def screen_xml():
    """The accessibility tree of what is on the screen."""
    # Not /sdcard: it does not exist until the phone is unlocked, which is the case one ring tests.
    shell("uiautomator dump /data/local/tmp/ui.xml")
    return shell("cat /data/local/tmp/ui.xml; rm -f /data/local/tmp/ui.xml")


def button(label):
    """The middle of a button on the screen."""
    xml = screen_xml()
    found = re.search(rf'text="{label}"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if not found:
        return None
    a, b, c, d = map(int, found.groups())
    return (a + c) // 2, (b + d) // 2


def shot(name):
    SHOTS.mkdir(exist_ok=True)
    (SHOTS / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))


def unlock():
    """
    Type the PIN, and see that it took. A restarted phone can sit with its notification shade pulled down,
    where typed keys go nowhere, so close that first.
    """
    for _ in range(3):
        shell("input keyevent WAKEUP; cmd statusbar collapse; wm dismiss-keyguard")
        time.sleep(3)
        shell("input text 1234; input keyevent ENTER")
        time.sleep(8)
        if "isKeyguardShowing=true" not in screen_state():
            return
    print("still locked;", screen_state())


def screen_state():
    return shell("dumpsys power | grep -m1 'mWakefulness='; dumpsys window | grep -E 'mCurrentFocus|isKeyguardShowing'").strip()


def planned_at(at):
    """Has the app itself planned a ring for this minute?"""
    try:
        rings = json.loads(shell(f"run-as {PKG} cat {DATA}/planned.json"))["rings"]
    except (json.JSONDecodeError, KeyError):
        return False
    wanted = int(shell(f"date -d '{at:%Y-%m-%d %H:%M}:00' +%s", check=True).strip()) * 1000
    return any(r["at"] == wanted for r in rings)


def open_and_plan(at):
    """
    Open the app, as the family does after a change, and see that it planned the ring. An activity started
    behind a dark or locked screen never comes to the front, and so plans nothing.
    """
    for attempt in range(3):
        shell("input keyevent WAKEUP; wm dismiss-keyguard")
        time.sleep(3)
        if "isKeyguardShowing=true" in screen_state():
            unlock()
        print(shell(f"am start -W -n {PKG}/dawa.app.MainActivity", check=True))
        for _ in range(10):
            if planned_at(at):
                return True
            time.sleep(2)
        print(f"no ring planned after try {attempt + 1};", screen_state())
        shell("input keyevent HOME")
    return False


def settle(limit=180):
    """
    Wait for a phone that has just started to stop being busy. On a shared runner the emulator can be so
    loaded that a ring is measured against the boot and not against the app.
    """
    end = time.monotonic() + limit
    load = None
    while time.monotonic() < end:
        found = shell("cat /proc/loadavg").split()
        load = float(found[0]) if found else None
        if load is not None and load < 4:
            break
        time.sleep(5)
    print(f"load before the next ring: {load}", flush=True)


def press(at):
    """Press, and wait until the sound stops. A slow emulator can take many seconds over one tap."""
    shell(f"input tap {at[0]} {at[1]}")
    end = time.monotonic() + 20
    while time.monotonic() < end:
        time.sleep(2)
        if not sounding():
            return True
    print("still sounding after the press;", screen_state())
    print(shell("logcat -d | grep -E 'dawa:|AndroidRuntime|Input.*dawa|ANR in' | tail -30"))
    return False


def our_stalls():
    """Android's own record that our app stopped answering. Its dialog is hidden here, so look for it."""
    return shell(f"logcat -d -b all | grep -E 'ANR in {PKG}'").strip()


def why_silent():
    """Everything that could say why a ring did not come."""
    print(screen_state())
    print(shell(f"dumpsys alarm | grep -B2 -A4 {PKG} | head -60"))
    print(shell(f"run-as {PKG} sh -c 'cat {DATA}/status.json; echo; cat {DATA}/planned.json; echo; tail -12 {DATA}/journal.log'"))
    print(shell(f"logcat -d -b all | grep -E '{PKG}|dawa:|AndroidRuntime' | tail -60"))


def ring(name, at):
    print(f"--- {name}: due {at:%H:%M}", flush=True)
    while device_now() < at - timedelta(seconds=5):
        time.sleep(5)
    heard = None
    deadline = at + timedelta(seconds=60)
    while device_now() < deadline:
        if sounding():
            heard = device_now()
            break
        time.sleep(1)
    if heard is None:
        print("\n".join(players()[-12:]))
    # The page can follow the sound by some seconds. Look until shortly before the ringing minute ends.
    page, seen = None, None
    while True:
        page = button("ले ली")
        if page:
            seen = device_now()
            break
        if device_now() > at + timedelta(seconds=50):
            break
        time.sleep(2)
    shot(name)
    result = {
        "scenario": name,
        "soundStarted": heard is not None,
        "secondsUntilSoundSeen": None if heard is None else max(0, int((heard - at).total_seconds())),
        "secondsLateByTheAppsOwnClock": None,
        "pageOverLockScreen": page is not None,
        "secondsUntilPageSeen": None if seen is None else max(0, int((seen - at).total_seconds())),
        "stoppedAfterPress": False,
    }
    if page:
        time.sleep(1)
        result["stoppedAfterPress"] = press(page)
        shot(name + "-taken")
    # The app's own records cannot be read by the shell while the phone is still locked from a restart.
    if name.startswith("restart"):
        unlock()
    result["secondsLateByTheAppsOwnClock"] = status().get("lastRingLate")
    if heard is None or page is None:
        print("on the screen:", re.findall(r'(?:text|package)="([^"]+)"', screen_xml())[:40])
        print(shell("dumpsys power | grep -E 'mWakefulness=|Display Power'; dumpsys window | grep -E 'mCurrentFocus|isKeyguardShowing|mDreamingLockscreen'"))
        print(shell("logcat -d -b all | grep -iE 'RingActivity|fullscreen|full.screen|BackgroundActivity|START u0.*dawa' | tail -30"))
        print(shell("dumpsys activity service SystemUIService | grep -iE 'fsi|fullscreen' | grep -i dawa | tail -20"))
        print(shell(f"dumpsys notification --noredact | grep -A8 'pkg={PKG}' | head -30"))
        print(shell(f"logcat -d --uid={uid()} | tail -60"))
        print(shell("logcat -d -s dawa:* | tail -40"))
        print(shell("logcat -d | grep -E 'ForegroundService|AndroidRuntime|AudioTrack|BOOT_COMPLETED.*dawa' | tail -30"))
    print(json.dumps(result), flush=True)
    return result


def in_the_hand(at):
    """A ring while the phone is unlocked and another app is open. Android shows a small note, not our page."""
    print(f"--- unlocked, another app open: due {at:%H:%M}", flush=True)
    shell("am start -W -a android.settings.SETTINGS")
    while device_now() < at - timedelta(seconds=5):
        time.sleep(5)
    heard = None
    while heard is None and device_now() < at + timedelta(seconds=40):
        if sounding():
            heard = device_now()
        else:
            time.sleep(1)
    # Look for the note for less than the ten seconds Android may hold a service's note back: a note that
    # is late leaves the phone singing with nothing to press.
    words = ("सफ़ेद वाली", "अनलॉक वाली")
    note, noted = "", None
    while heard is not None and noted is None and device_now() <= heard + timedelta(seconds=6):
        # The whole listing: the words of a note with a large picture come long after the line that names the app.
        note = shell("dumpsys notification --noredact")
        if any(w in note for w in words):
            noted = max(0, int((device_now() - heard).total_seconds()))
    shot("unlocked-another-app")
    if heard is None:
        why_silent()
    # Whoever cannot read hears the voice and opens the app: the green button has to be there.
    shell(f"am start -W -n {PKG}/dawa.app.MainActivity")
    # A screen with something moving on it is read only between movements: give it as long as the other rings need.
    page, until = None, device_now() + timedelta(seconds=60)
    while page is None and device_now() < until:
        page = button("ले ली")
        if page is None:
            time.sleep(2)
    shot("unlocked-app-opened")
    if page is None:
        print("on the screen:", re.findall(r'(?:text|package)="([^"]+)"', screen_xml())[:40])
        print(shell("dumpsys window | grep -E 'mCurrentFocus'; dumpsys activity activities | grep -E 'ResumedActivity|ActivityRecord.*dawa' | head"))
        print(shell("logcat -d | grep -E 'ActivityTaskManager.*dawa|AndroidRuntime|dawa:' | tail -30"))
    if noted is None:
        ours = [i for i, line in enumerate(note.splitlines()) if f"pkg={PKG}" in line]
        print("notes of ours:", len(ours))
        for i in ours[:3]:
            print("\n".join(line[:300] for line in note.splitlines()[i : i + 40]))
    result = {
        "scenario": "unlocked-another-app",
        "soundStarted": heard is not None,
        # Two medicines ring together; the note shows the first of them.
        "noteCarriesTheMedicine": noted is not None,
        "secondsUntilNoteSeen": noted,
        "pageWhenAppOpened": page is not None,
        "stoppedAfterPress": False,
    }
    if page:
        time.sleep(1)
        result["stoppedAfterPress"] = press(page)
    print(json.dumps(result, ensure_ascii=False), flush=True)
    return result


def main():
    adb("wait-for-device")
    adb("install", "-r", "-g", sys.argv[1])
    shell(f"appops set {PKG} USE_FULL_SCREEN_INTENT allow")
    shell("settings put system screen_off_timeout 600000")
    # "System UI isn't responding" is the runner being slow, and its box covers our page. Our own app's
    # stalls are still looked for, and fail the run.
    shell("settings put global hide_error_dialogs 1", check=True)
    settle()

    start = device_now().replace(second=0) + timedelta(minutes=1)
    times = {
        "MORNING": start + timedelta(minutes=2),
        "NOON": start + timedelta(minutes=5),
        "EVENING": start + timedelta(minutes=8),
        "NIGHT": start + timedelta(minutes=14),
    }
    plan = {
        "version": 1,
        "family": {"name": "रिंकू", "phone": "9800000000", "hindi": True, "volume": 85, "trialDone": True},
        "times": {slot: f"{t:%H:%M}" for slot, t in times.items()},
        "medicines": [{"id": "white", "words": "सफ़ेद वाली", "quarters": 4, "slots": list(times), "meal": "WITH", "days": "every", "since": 0, "warnDays": 5}],
    }
    shell(f"run-as {PKG} mkdir -p {DATA}/media", check=True)
    put("plan.json", json.dumps(plan, ensure_ascii=False).encode())
    put("media/white.jpg", Path("ci/strip.jpg").read_bytes())
    shell(f"am start -W -n {PKG}/dawa.app.MainActivity", check=True)
    time.sleep(3)
    shot("day")
    planned = shell(f"dumpsys alarm | grep -c {PKG}").strip()
    shell("locksettings set-pin 1234", check=True)

    results, stalls = [], []

    shell("input keyevent HOME; input keyevent SLEEP")
    results.append(ring("locked", times["MORNING"]))

    shell("input keyevent SLEEP; dumpsys battery unplug")
    time.sleep(3)
    # Android will not go into deep Doze while an alarm clock is due within the hour, and ours always is.
    # Shorten that wait for this one ring, or nothing about Doze is tested at all.
    shell("device_config put device_idle min_time_to_alarm 1000")
    print(shell("dumpsys deviceidle enable all; dumpsys deviceidle force-idle deep"))
    idle = shell("dumpsys deviceidle get deep").strip()
    results.append({**ring("deep-doze", times["NOON"]), "deviceIdleState": idle})
    shell("dumpsys deviceidle unforce; dumpsys battery reset; device_config delete device_idle min_time_to_alarm")

    shell("input keyevent SLEEP; cmd notification set_dnd priority")
    results.append(ring("do-not-disturb", times["EVENING"]))
    shell("cmd notification set_dnd off")

    stalls.append(our_stalls())
    adb("reboot")
    adb("wait-for-device")
    while shell("getprop sys.boot_completed").strip() != "1":
        time.sleep(3)
    settle(120)
    locked = shell("dumpsys activity | grep -m1 -E 'RUNNING_LOCKED|RUNNING_UNLOCKED|mUserUnlocked'")
    unlocked_state = shell("am get-started-user-state 0").strip()
    # A phone nobody is holding has a dark screen, as for the other rings. With the lock screen lit, Android
    # shows the note instead of opening our page.
    shell("cmd statusbar collapse; input keyevent SLEEP")
    results.append({**ring("restart-not-unlocked", times["NIGHT"]), "userState": unlocked_state or locked.strip()})

    # A second medicine, at a new night time, for the one ring with the phone in the hand.
    soon = device_now().replace(second=0) + timedelta(minutes=4)
    plan["times"]["NIGHT"] = f"{soon:%H:%M}"
    plan["medicines"].append({**plan["medicines"][0], "id": "pink", "words": "अनलॉक वाली", "slots": ["NIGHT"]})
    # No force-stop first: a slow emulator can take most of a minute to end the old process, and the app
    # opened meanwhile is closed again before it has run. The app reads the plan afresh each time anyway.
    put("plan.json", json.dumps(plan, ensure_ascii=False).encode())
    put("media/pink.jpg", Path("ci/strip.jpg").read_bytes())
    planned_for_the_hand = open_and_plan(soon)
    results.append({**in_the_hand(soon), "plannedWhenOpened": planned_for_the_hand})

    stalls.append(our_stalls())
    stalls = [line for found in stalls for line in found.splitlines()]

    out = {
        "what": "ci/alarms.py on a GitHub Actions emulator",
        "android": shell("getprop ro.build.version.release").strip(),
        "sdk": shell("getprop ro.build.version.sdk").strip(),
        "alarmLinesAfterOpening": planned,
        "timesOurAppStoppedAnswering": len(stalls),
        "rings": results,
    }
    Path("results").mkdir(exist_ok=True)
    Path("results/alarms.json").write_text(json.dumps(out, indent=2, ensure_ascii=False) + "\n")
    print(json.dumps(out, indent=2, ensure_ascii=False))
    shell("locksettings clear --old 1234")
    bad = [r["scenario"] for r in results if not (r["soundStarted"] and r.get("pageOverLockScreen", r.get("pageWhenAppOpened")) and r["stoppedAfterPress"])]
    bad += [r["scenario"] + " (the note has no medicine)" for r in results if r.get("noteCarriesTheMedicine") is False]
    bad += [r["scenario"] + " (the phone never dozed)" for r in results if r.get("deviceIdleState", "IDLE") != "IDLE"]
    bad += [r["scenario"] + " (no ring was planned)" for r in results if not r.get("plannedWhenOpened", True)]
    if stalls:
        bad.append("our app stopped answering: " + stalls[0])
    if bad:
        sys.exit(f"failed: {', '.join(bad)}")


if __name__ == "__main__":
    main()
