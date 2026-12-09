libhev-socks5-tunnel.so — TUN <-> SOCKS5 tunnel (in-process JNI library)
========================================================================

What it is
----------
hev-socks5-tunnel (MIT license, https://github.com/heiher/hev-socks5-tunnel),
the same tunnel v2rayNG uses. It bridges the Android TUN file descriptor
to the V2Ray SOCKS proxy (127.0.0.1:10808) inside the app process — no
external binary, no fd passing over a socket.

The .so files here were built with the Android NDK (r26) from the
hev-socks5-tunnel source, with:
  -DPKGNAME=com/aiohub/psm/vpn/vpn -DCLSNAME=HevTunnel
so the JNI methods (TProxyStartService / TProxyStopService /
TProxyIsRunning / TProxyGetStats) register on the Kotlin class
com.aiohub.psm.vpn.vpn.HevTunnel (see vpn/HevTunnel.kt).

NOTE: the .so files are NOT committed to the repo (see .gitignore).
GitHub Actions builds them fresh from source on every run —
see .github/workflows/build-apk.yml. The instructions below are for
rebuilding them locally.

How to rebuild (if you ever need to)
--------------------------------------
1. Install the Android NDK (r26 or newer).
2. Clone https://github.com/heiher/hev-socks5-tunnel
3. Run (adapted from v2rayNG's compile-hevtun.sh):

   TMPDIR=$(mktemp -d); mkdir -p $TMPDIR/jni
   ln -s /path/to/hev-socks5-tunnel $TMPDIR/jni/hev-socks5-tunnel
   echo 'include $(call all-subdir-makefiles)' > $TMPDIR/jni/Android.mk
   $NDK/ndk-build NDK_PROJECT_PATH=$TMPDIR \
       APP_BUILD_SCRIPT=jni/Android.mk \
       "APP_ABI=armeabi-v7a arm64-v8a x86_64" \
       APP_PLATFORM=android-26 \
       NDK_LIBS_OUT=$TMPDIR/libs NDK_OUT=$TMPDIR/obj \
       "APP_CFLAGS=-O3 -DPKGNAME=com/aiohub/psm/vpn/vpn -DCLSNAME=HevTunnel" \
       "APP_LDFLAGS=-Wl,--build-id=none -Wl,--hash-style=gnu"

4. Copy $TMPDIR/libs/<abi>/libhev-socks5-tunnel.so into this folder
   (one per ABI). Do NOT copy hev-socks5-tunnel-bin (the standalone
   executable) — the app only loads the shared library.

If you change PKGNAME/CLSNAME, update vpn/HevTunnel.kt to match
(the class must live in the PKGNAME package and be named CLSNAME),
and keep the ProGuard rule for it in app/proguard-rules.pro.
