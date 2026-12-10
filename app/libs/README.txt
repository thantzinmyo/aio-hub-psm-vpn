AIO HUB PSM — app/libs/
=======================

This folder must contain ONE file before the project builds:

    libv2ray.aar

WHAT IT IS
----------
libv2ray.aar is the Xray core for Android (v1.5.0-xray-test; the
V2Ray core v5.56.0 was replaced 2026-12-10 because V2Fly has no
Reality / xhttp / uTLS fingerprint support and its v4 loader
cannot express them). Version v26.12.2 — it handles VMess, VLESS
(incl. Reality + xhttp/httpupgrade + xtls-rprx-vision + uTLS
fingerprint), Trojan, Shadowsocks, SOCKS and HTTP outbounds (see
vpn/VpnCore.kt for the exact supported list and what the core
cannot do). Its Java API is Libv2ray / CoreController /
CoreCallbackHandler. REGRESSION vs v1.5.0: Xray-core has NO
Hysteria2 outbound, so hy2:// links are refused at import.

HOW TO GET IT
-------------
Downloaded from the upstream release (NOT rebuilt from source):

    https://github.com/2dust/AndroidLibXrayLite/releases/download/v26.12.2/libv2ray.aar
    upstream SHA-256: dbee918663f4f84d647de39858a0432af0d0f06de8df52145fe4c60e5fd2d9c2
    (62,046,820 bytes)

go.mod pins xtls/xray-core v1.260327.1-0.20261109052709-676eaf66f8f0,
Go 1.27. Same AAR filename (libv2ray.aar) and same Java package
(libv2ray) as the old V2Ray AAR.

PATCH STATUS (v1.5.0-xray-test): UNPATCHED. The V2Ray AAR needed
its go/*.class InnerClasses stripped with
~/workspace/android/manual-build/tools/PatchGoSeq.java (d8/R8 NPE'd
on libv2ray's classes.jar otherwise). The Xray AAR has the same
gobind-generated go/* classes, so the test build tries it
unpatched first; if d8/R8 NPEs on classes.jar, apply the same
patch to the Xray classes.jar, record the patched SHA here, and
update the header comment in vpn/VpnCore.kt + this file +
app/build.gradle.kts. Patch command (as for the V2Ray AAR):

    java -cp asm-9.6.jar:. PatchGoSeq <aar-classes.jar> <patched-classes.jar>

The patched classes.jar replaces the original inside the AAR; the
committed file's SHA-256 is then recorded here (currently the
UNPATCHED upstream SHA above).

Verify the AAR's libgojni.so carries Xray-core module strings:

    unzip -p libv2ray.aar jni/arm64-v8a/libgojni.so | strings | grep 'xray-core'

and that realitySettings / xtls-rprx-vision / splithttp are present
while "hysteria2" has zero hits.

The AAR is COMMITTED to the repo — but SPLIT into three ~22 MB parts
(libv2ray.aar.part00/01/02), because GitHub's Git Data API rejects
the single 62 MB blob ("input was too large"). GitHub Actions
reassembles the parts before verifying (see
.github/workflows/build-apk.yml); to build locally from a fresh
clone, run this once in app/libs/:

    cat libv2ray.aar.part00 libv2ray.aar.part01 libv2ray.aar.part02 > libv2ray.aar

then check `sha256sum libv2ray.aar` against dbee9186…fd2d9c2 above.
The assembled libv2ray.aar itself is git-ignored (see .gitignore) —
only the parts are committed.

GEO DATA
--------
The AAR also carries assets/geoip.dat (16,676,025 B) +
assets/geosite.dat (11,682,985 B), which are copied into
app/src/main/assets/ (same bytes as the AAR's assets/) so the
core's geoip:private / geosite:private routing rules resolve. The
core reads them from the APK's assets/ via its asset fallback —
but the v1.4.9 crash fix still applies: GeoAssets.ensure() copies
them into filesDir BEFORE initCoreEnv, because the fallback needs
a registered JVM. The .dat files in app/src/main/assets/ are the
ones from THIS AAR (newer than the V2Ray AAR's).

TUNNEL LIBRARY (app/src/main/jniLibs/)
---------------------------------------
The VPN tunnel is hev-socks5-tunnel (see app/src/main/jniLibs/README.txt),
built from source with the Android NDK — NOT tun2socks. There is no
tun2socks binary in this project anymore.

DO NOT put any server links, feed URLs, tokens or codes in this folder.
