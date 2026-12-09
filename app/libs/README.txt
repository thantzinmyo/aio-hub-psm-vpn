AIO HUB PSM — app/libs/
=======================

This folder must contain ONE file before the project builds:

    libbox.aar

WHAT IT IS
----------
libbox.aar is the sing-box core for Android (v1.4.1+; V2Ray core
libv2ray.aar was removed in v1.4.1). Built from source from
SagerNet/sing-box tag v1.14.8:

    gomobile bind -target android -androidapi 24 \
      -javapkg=io.nekohasekai -libname=box ./experimental/libbox

It handles VMess, VLESS, Trojan, Shadowsocks, Hysteria2, TUIC and
WireGuard — one core for all seven protocols. Its Java API is
Libbox / CommandServer / CommandServerHandler / PlatformInterface —
see vpn/SingBoxCore.kt.

HOW TO GET IT
-------------
There is no prebuilt release AAR to download — build it from the
sing-box source above (the slim rebuild is a separate, user-approved
step; see the packaging notes). The AAR in this folder is the FULL
build (all 4 ABIs); the packager ships only arm64-v8a, armeabi-v7a
and x86_64. GitHub Actions builds it from source on every run — see
.github/workflows/build-apk.yml ("Build libbox.aar from source").
It is NOT committed to the repo (see .gitignore).

TUNNEL LIBRARY (app/src/main/jniLibs/)
---------------------------------------
The VPN tunnel is hev-socks5-tunnel (see app/src/main/jniLibs/README.txt),
built from source with the Android NDK — NOT tun2socks. There is no
tun2socks binary in this project anymore.

DO NOT put any server links, feed URLs, tokens or codes in this folder.
