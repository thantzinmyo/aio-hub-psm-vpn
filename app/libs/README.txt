AIO HUB PSM — app/libs/
=======================

This folder must contain ONE file before the project builds:

    libv2ray.aar

WHAT IT IS
----------
libv2ray.aar is the V2Ray core for Android (v1.4.4; the sing-box core
libbox.aar was removed in v1.4.4). Version v5.56.0 — the version
v1.4.0 shipped. It handles VMess, VLESS, Trojan, Shadowsocks,
Hysteria2, SOCKS and HTTP outbounds (see vpn/VpnCore.kt for the
exact supported list and what the core cannot do). Its Java API is
Libv2ray / CoreController / CoreCallbackHandler.

HOW TO GET IT
-------------
Downloaded from the upstream release (NOT rebuilt from source):

    https://github.com/2dust/AndroidLibV2rayLite/releases/download/v5.56.0/libv2ray.aar
    upstream SHA-256: e553ff5a71140c96b7205e9d09b244481c8ef7827bb1376a29cdb04216600ec4
    (68,706,845 bytes)

Then the go.Seq patch step, which strips the InnerClasses attribute
from go/*.class — without it, d8/R8 NPEs on libv2ray's classes.jar:

    java -cp asm-9.6.jar:. PatchGoSeq <aar-classes.jar> <patched-classes.jar>

(tool: ~/workspace/android/manual-build/tools/PatchGoSeq.java)
The patched classes.jar replaces the original inside the AAR; the
committed file's SHA-256 is:

    cc70a84f197a4517ff00f232a6319fae2ef9a4ee1d9afeb01b8519adb6ab3448
    (68,706,751 bytes — under GitHub's 100 MB per-file limit)

Verify the AAR's libgojni.so carries the Go module line
`dep github.com/v2fly/v2ray-core/v5 v5.56.0` (same as v1.4.0):

    unzip -p libv2ray.aar jni/arm64-v8a/libgojni.so | strings | grep 'v2ray-core/v5 v'

The AAR is COMMITTED to the repo — but SPLIT into three ~22 MB parts
(libv2ray.aar.part00/01/02), because GitHub's Git Data API rejects the
single 68 MB blob ("input was too large"). GitHub Actions reassembles
the parts before verifying (see .github/workflows/build-apk.yml); to
build locally from a fresh clone, run this once in app/libs/:

    cat libv2ray.aar.part00 libv2ray.aar.part01 libv2ray.aar.part02 > libv2ray.aar

then check `sha256sum libv2ray.aar` against cc70a84f…b6ab3448 above.
The assembled libv2ray.aar itself is git-ignored (see .gitignore) —
only the parts are committed.

GEO DATA
--------
The AAR also carries assets/geoip.dat + assets/geosite.dat, which
are copied into app/src/main/assets/ (same bytes, byte-for-byte
identical to the v1.4.0 APK's assets) so the core's geoip:private /
geosite:private routing rules resolve. The core reads them from the
APK's assets/ via its asset fallback — no runtime copy to files.

TUNNEL LIBRARY (app/src/main/jniLibs/)
---------------------------------------
The VPN tunnel is hev-socks5-tunnel (see app/src/main/jniLibs/README.txt),
built from source with the Android NDK — NOT tun2socks. There is no
tun2socks binary in this project anymore.

DO NOT put any server links, feed URLs, tokens or codes in this folder.
