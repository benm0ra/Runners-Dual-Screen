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
run() { # name, app id, path to pass to /dir
  local id=$2 S=/srv/storage; R=/srv/$id/files/imagefs
  rm -rf $S; mkdir -p $S/RunnersDualScreen/games/alpha/Night-Runners_Data $S/Download; mkdir -p "$S/RunnersDualScreen/games/alpha/${SUB:-}"; cp fake-game.exe "$S/RunnersDualScreen/games/alpha/${SUB:-}/${FILE:-Night-Runners.exe}"; chmod -R a+rwX $S
  I=/data/data/$id/files/imagefs
  docker rm -f thor >/dev/null 2>&1
  docker run -d --name thor --privileged --network host --ipc host --entrypoint /system/bin/sh -u 0 \
    -v /srv/$id:/data/data/$id -v $S:/storage/emulated/0 -v /tmp/.X11-unix/X7:$I/usr/tmp/.X11-unix/X0 termux/termux-docker:aarch64 -c 'sleep 100000' >/dev/null
  cat > /srv/$id/go.sh <<G
#!/system/bin/sh
cd $I
export HOME=$I/home/xuser USER=xuser TMPDIR=$I/usr/tmp WINEPREFIX=$I/home/xuser/.wine PREFIX=$I/usr DISPLAY=:0
export LD_LIBRARY_PATH=$I/usr/lib:/system/lib64 XDG_DATA_DIRS=$I/usr/share XDG_CONFIG_DIRS=$I/usr/etc/xdg FONTCONFIG_PATH=$I/usr/etc/fonts
export PATH=$I/opt/proton-11.0-7-arm64ec/bin:$I/usr/bin:/system/bin WINE_NO_DUPLICATE_EXPLORER=1 WINE_DISABLE_FULLSCREEN_HACK=1 HODLL=libwow64fex.dll WINEESYNC=1 WINE_X11FORCEGLX=1
${PRE:+export LD_PRELOAD=$PRE}
export VK_ICD_FILENAMES=$I/usr/share/vulkan/icd.d/wrapper_icd.aarch64.json WINEDEBUG=${DBG:-err+all,fixme-all,+loaddll,+process}
exec $I/opt/proton-11.0-7-arm64ec/bin/wine explorer /desktop=shell,1280x720 winhandler.exe /dir "$3" '$EXE' -screen-width 1280
G
  chmod 755 /srv/$id/go.sh
  chown -R 1000:1000 /srv; chmod 1777 /srv/$id/files/imagefs/usr/tmp
  docker exec -d -u 1000 thor /system/bin/sh -c "/system/bin/sh /data/data/$id/go.sh > /data/data/$id/out.txt 2>&1; echo exit \$? >> /data/data/$id/out.txt"
  local r=FAILED; for i in $(seq 1 30); do sleep 2; [ -n "$(find $S -name it-ran.txt)" ] && { r="ran after $((i*2))s"; break; }; done
  echo "=== $1: $r"; find $S -name it-ran.txt -exec cat {} +
  DISPLAY=:7 xwininfo -root -tree 2>/dev/null | grep '"' | head -5
  docker exec -u 1000 thor /system/bin/sh -c 'ps -A -o ARGS 2>/dev/null || ps' | grep -i "wine\|exe" | grep -v go.sh | cut -c1-160 | head -12
  grep -v "loaddll" /srv/$id/out.txt | tail -${LINES_OUT:-25} | cut -c1-260
  DISPLAY=:7 import -window root $W/live-$1.png 2>/dev/null; identify -format '=== picture: %wx%h, %k colours\n' $W/live-$1.png
  cp /srv/$id/out.txt $W/out-$1.txt; docker rm -f thor >/dev/null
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
L=/data/data/com.winlator.cmod/files/imagefs/usr/lib; G=/storage/emulated/0/RunnersDualScreen/games/alpha
see() { grep -v "trace:\|_r_debug" out-$1.txt | cut -c1-260 | head -${2:-25}; grep -iE "RUNNERS" out-$1.txt | grep -iE "createprocess|ShellExec|not found|cannot" | cut -c1-260 | head -8; }
export PRE=$L/libshim.so:$L/libandroid-sysvshm.so:$L/libfakeinput.so DBG=err+all,fixme-all,+process,+exec
FILE="NIGHT-RUNNERS PRIVATE ALPHA.exe" EXE='"NIGHT-RUNNERS PRIVATE ALPHA.exe"' run spaces-in-name com.winlator.cmod "$G"; see spaces-in-name 12
SUB="Night-Runners Private Alpha v3.4.1" FILE="NIGHT-RUNNERS PRIVATE ALPHA.exe" EXE='"NIGHT-RUNNERS PRIVATE ALPHA.exe"' run spaces-in-both com.winlator.cmod "$G/Night-Runners Private Alpha v3.4.1"; see spaces-in-both 12
exit 0
