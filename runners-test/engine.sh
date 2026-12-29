#!/bin/bash
# Runs the engine from the APK (Wine, FEX) on an ARM machine inside an Android userland, to test launching without a phone.
set -u
W=$PWD; mkdir -p apk && (cd apk && unzip -q ../Runners-Dual-Screen.apk 'assets/*' 'lib/arm64-v8a/libfakeinput.so')
A=$W/apk/assets; ls $A | head -80
Xvfb :7 -screen 0 1280x720x24 -ac -listen tcp >$W/xvfb.txt 2>&1 & sleep 3; ls -la /tmp/.X11-unix; tail -3 $W/xvfb.txt
un() { zstd -dc --long=31 "$1" | tar -x -C "$2" --no-same-owner; }
build() { # app id
  R=/srv/$1/files/imagefs; mkdir -p $R; un $A/imagefs.tar.zst $R
  P=$R/opt/proton-11.0-7-arm64ec; mkdir -p $P; un $A/proton-11.0-7-arm64ec.tar.zst $P
  mkdir -p $R/home/xuser-1; tar -xJf $P/prefixPack.txz -C $R/home/xuser-1; rm -rf $R/home/xuser; ln -s ./xuser-1 $R/home/xuser
  D=$R/home/xuser-1/.wine/drive_c/windows; mkdir -p $D/system32 $D/syswow64
  cp -n $P/lib/wine/aarch64-windows/* $D/system32/ 2>/dev/null; cp -n $P/lib/wine/i386-windows/* $D/syswow64/ 2>/dev/null
  for t in container_pattern_common fexcore/fexcore-2611 graphics_driver/wrapper graphics_driver/extra_libs; do
    zstd -dc --long=31 $A/$t.tzst | tar -x -C $R --no-same-owner --keep-directory-symlink; done
  mkdir -p $R/home/xuser-1/.wine/dosdevices $R/usr/tmp/.X11-unix $R/dev/input; touch $R/dev/input/event0
  cd $R/home/xuser-1/.wine/dosdevices; rm -f ?:; ln -s ../drive_c c:; ln -s /data/data/$1/files/imagefs z:; ln -s /storage/emulated/0 f:; ln -s /storage/emulated/0/Download d:; cd $W
  chmod -R a+rwX $R; chmod -R a+rx $P/bin $R/usr/lib $R/usr/bin
}
build com.winlator.cmod
cp apk/lib/arm64-v8a/libfakeinput.so $R/usr/lib/; chmod a+rx $R/usr/lib/libfakeinput.so
export LINES_OUT=0
cat > shim.c <<'C'
/* This machine's Android files are older than the Thor's and lack this one function. */
typedef unsigned long size_t; void *realloc(void *, size_t);
void *reallocarray(void *p, size_t n, size_t s) { size_t r; return __builtin_mul_overflow(n, s, &r) ? 0 : realloc(p, r); }
C
gcc -shared -fPIC -O1 -nostdlib -fno-stack-protector -Wl,-soname,libshim.so,-z,max-page-size=16384 shim.c -o $R/usr/lib/libshim.so && chmod a+rx $R/usr/lib/libshim.so

# ---- software Vulkan in place of the Thor's graphics chip
docker run --name setup --privileged termux/termux-docker:aarch64 bash -c 'yes | pkg update -y; pkg install -y x11-repo; pkg install -y mesa-vulkan-icd-swrast vulkan-tools' > pkg.txt 2>&1; tail -2 pkg.txt
docker commit setup thorvk > /dev/null; docker run --rm --entrypoint /system/bin/sh thorvk -c 'ls /data/data/com.termux/files/usr/share/vulkan/icd.d'
D=$R/home/xuser-1/.wine/drive_c/windows
for v in 2.3.1; do zstd -dc --long=31 $A/dxwrapper/dxvk-$v.tzst | tar -x -C $D --no-same-owner; done; ls -la $D/system32/d3d11.dll $D/system32/dxgi.dll
# ---- a real Unity game
URL=$(curl -fsSL -H "Authorization: Bearer $GH_TOKEN" https://api.github.com/repos/Interkarma/daggerfall-unity/releases/latest | grep -o 'https://[^"]*windows_64bit[^"]*zip' | head -1); echo "game: $URL"; curl -fsSL -o game.zip "$URL"
S=/srv/storage; mkdir -p $S/Download $S/RunnersDualScreen/games/alpha; unzip -q game.zip -d $S/RunnersDualScreen/games/alpha; find $S/RunnersDualScreen/games/alpha -maxdepth 2 | head -12
EXEPATH=$(find $S/RunnersDualScreen/games/alpha -name "*.exe" ! -name "UnityCrash*" | head -1); GDIR=/storage/emulated/0/${EXEPATH#$S/}; GDIR=$(dirname "$GDIR"); EXE=$(basename "$EXEPATH")
I=/data/data/com.winlator.cmod/files/imagefs; TX=/data/data/com.termux/files/usr
play() { # name, extra environment, extra options
  docker rm -f thor >/dev/null 2>&1
  docker run -d --name thor --privileged --network host --ipc host --entrypoint /system/bin/sh -u 0 -v /srv/com.winlator.cmod:/data/data/com.winlator.cmod -v $S:/storage/emulated/0 -v /tmp/.X11-unix/X7:$I/usr/tmp/.X11-unix/X0 -v /tmp/.X11-unix/X7:$TX/tmp/.X11-unix/X0 thorvk -c 'sleep 100000' >/dev/null
  cat > /srv/com.winlator.cmod/go.sh <<G
#!/system/bin/sh
cd $I
export HOME=$I/home/xuser USER=xuser TMPDIR=$I/usr/tmp WINEPREFIX=$I/home/xuser/.wine PREFIX=$I/usr DISPLAY=:0
export LD_LIBRARY_PATH=${LIBS} XDG_DATA_DIRS=$I/usr/share XDG_CONFIG_DIRS=$I/usr/etc/xdg FONTCONFIG_PATH=$I/usr/etc/fonts
export PATH=$I/opt/proton-11.0-7-arm64ec/bin:$I/usr/bin:/system/bin WINE_NO_DUPLICATE_EXPLORER=1 WINE_DISABLE_FULLSCREEN_HACK=1 HODLL=libwow64fex.dll WINE_X11FORCEGLX=1
export WINEDEBUG=-all,err+all,+loaddll DXVK_LOG_LEVEL=info DXVK_LOG_PATH=none DXVK_FRAME_RATE=30 WINE_OFFSCREEN_CHECK_MS=100 WINE_FAST_YIELD=1 WINEESYNC=1 VKD3D_FEATURE_LEVEL=12_1
export WINE_CPU_TOPOLOGY=3:1,2,3 FEX_TSOENABLED=1 FEX_VECTORTSOENABLED=0 FEX_MEMCPYSETTSOENABLED=0 FEX_HALFBARRIERTSOENABLED=1 FEX_X87REDUCEDPRECISION=1 FEX_MULTIBLOCK=1 MESA_VK_WSI_PRESENT_MODE=mailbox
export DXVK_CONFIG="dxgi.maxDeviceMemory = 2048; dxgi.maxSharedMemory = 2048"
export VK_ICD_FILENAMES=\$(ls $TX/share/vulkan/icd.d/lvp_icd*.json | head -1)
export LD_PRELOAD=$I/usr/lib/libshim.so:$I/usr/lib/libandroid-sysvshm.so:$I/usr/lib/libfakeinput.so
$2
exec $I/opt/proton-11.0-7-arm64ec/bin/wine explorer /desktop=shell,1280x720 winhandler.exe /dir "$GDIR" '"$EXE"' -screen-width 1280 -screen-height 720 -screen-fullscreen 1 $3
G
  chown -R 1000:1000 /srv; chmod 1777 $R/usr/tmp; find $R/home -name Player.log -delete
  docker exec -d -u 1000 thor /system/bin/sh -c "/system/bin/sh /data/data/com.winlator.cmod/go.sh > /data/data/com.winlator.cmod/out.txt 2>&1; echo exit \$? >> /data/data/com.winlator.cmod/out.txt"
  local c=0 r="NOTHING DRAWN"; for i in $(seq 1 ${WAIT:-60}); do sleep 4; DISPLAY=:7 import -window root $W/$1.png 2>/dev/null; c=$(identify -format %k $W/$1.png); [ "$c" -gt 40 ] && { r="PICTURE after $((i*4))s"; sleep 12; DISPLAY=:7 import -window root $W/$1.png; break; }; done
  echo "=== $1: $r, $c colours"; convert $W/$1.png -resize 200% $W/big.png; tesseract $W/big.png - 2>/dev/null | grep -v '^\s*$' | head -8
  DISPLAY=:7 xwininfo -root -tree 2>/dev/null | grep '"' | grep -v "IME" | head -5
  grep -v "_r_debug" /srv/com.winlator.cmod/out.txt | grep -iE "err:|info:|warn:|exception|fault|exit|cannot" | awk '!s[$0]++' | cut -c1-230 | head -${LINES_OUT:-45}
  grep -aoE 'Loaded L"[^"]*"' /srv/com.winlator.cmod/out.txt | grep -iE "d3d|dxgi|vulkan|UnityPlayer|GameAssembly|mono" | awk '!s[$0]++' | head -14
  P=$(find $R/home -name Player.log | head -1); [ -n "$P" ] && { echo "--- Player.log"; head -45 "$P" | cut -c1-200; } || echo "--- no Player.log"
  docker rm -f thor >/dev/null
}
# the same overrides the app writes to the registry (WineUtils)
OV='export WINEDLLOVERRIDES="d3d8,d3d9,d3d10,d3d10_1,d3d10core,d3d11,d3d12,d3d12core,dxgi=n,b"'
O=/srv/com.winlator.cmod/out.txt
export LINES_OUT=0
one() { play "$1" "$OV
$2" "$3"; echo "--- why"; grep -avE "loaddll|^\s+[0-9a-f]{8} +-?[0-9]" $O | grep -aE "Unhandled|Backtrace|^=>|^  [0-9]+ |err:|info:  (Game|DXVK|Found)|llvmpipe|exit|warn:" | awk '!s[$0]++' | cut -c1-170 | head -${N:-24}; }
LIBS=$TX/lib:$I/usr/lib:/system/lib64
# Sound as the app does it (ALSA), with a silent output in place of the Thor's speakers.
zstd -dc --long=31 $A/alsa.tzst | tar -x -C $R --no-same-owner --keep-directory-symlink; cat $R/usr/etc/alsa/conf.d/android_alsa.conf | head -30
printf 'pcm.!default { type null }\nctl.!default { type null }\n' > $R/usr/etc/alsa/silent.conf; chmod -R a+rwX $R/usr/etc/alsa $R/usr/share/alsa $R/usr/lib/alsa-lib
U=$R/home/xuser-1/.wine/user.reg; cp $U $W/user.reg.0
audio() { cp $W/user.reg.0 $U; printf '\n[Software\\\\Wine\\\\Drivers] 1700000000\n"Audio"="%s"\n' "$1" >> $U; }
SND="export ALSA_CONFIG_PATH=$I/usr/share/alsa/alsa.conf:$I/usr/etc/alsa/silent.conf ALSA_PLUGIN_DIR=$I/usr/lib/alsa-lib"
OV="$OV
$SND"
audio alsa; export WAIT=${WAIT:-70}
echo "############ $CASE"
play "$CASE" "$OV
${EXTRA:-}" "${ARGS:-}" > /dev/null 2>&1 & PLAY=$!
sleep 100; X="docker exec -u 0 thor /system/bin/sh -c"
echo "--- busy after 100 s"; top -b -n1 -H | head -22 | tail -16 | cut -c1-110
G=$(pgrep -f 'alpha.DaggerfallUnity.exe' | tail -1); echo "game process $G"; for i in /proc/$G/task/*; do echo "$(cat $i/comm) $(cut -d')' -f2 $i/stat | cut -d' ' -f2,12) $(cat $i/wchan)"; done 2>/dev/null | sort | uniq -c | sort -rn | head -30
wait $PLAY; echo "=== $CASE: $(identify -format %k $W/$CASE.png) colours"
tesseract $W/$CASE.png - 2>/dev/null | grep -v '^\s*$' | head -5
P=$(find /srv/com.winlator.cmod /srv/storage -iname 'Player*.log' | head -1); echo "--- game log $P $(stat -c %s "$P")"; tail -40 "$P" | cut -c1-200
echo "--- engine"; grep -avE "loaddll|^\s+[0-9a-f]{8} +-?[0-9]|winediag|wgl|_r_debug|CPU config" $O | awk '!s[$0]++' | cut -c1-190 | tail -70
exit 0
