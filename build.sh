#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export LC_ALL=C.UTF-8
sdk="${ANDROID_HOME:?Android SDK requis}"
bt="$sdk/build-tools/35.0.0"
jar="$sdk/platforms/android-35/android.jar"
ndk="${ANDROID_NDK_HOME:-$(find "$sdk/ndk" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)}"
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
rm -rf build
mkdir -p build/{classes,dex,assets,lib/{arm64-v8a,x86_64}}
g++ -std=c++17 -Wall -Werror -DUNIT_TEST native/filter.cpp -o build/test
build/test
# Include ICANN and private suffixes from the JDK (Mozilla Public License 2.0).
python3 - "$JAVA_HOME/lib/security/public_suffix_list.dat" <<'PY'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as z, open('build/assets/psl.txt','wb') as out:
    for k in z.namelist():
        for line in z.read(k).splitlines():
            if line: out.write(line[1:]+b'\n')
PY
cp assets/* build/assets/
javac --release 8 -encoding UTF-8 -d build/testclasses src/io/antares/browser/Policy.java test/PolicyTest.java
java -ea -cp build/testclasses io.antares.browser.PolicyTest
for abi in arm64-v8a x86_64; do
    arch=x86_64
    if [ "$abi" = arm64-v8a ]; then arch=aarch64; fi
    "$bin/${arch}-linux-android28-clang++" -std=c++17 -O2 -fPIC -shared -static-libstdc++ -Wl,-z,max-page-size=16384 -Wl,--strip-all native/filter.cpp -o "build/lib/$abi/libantares.so"
done
"$bt/aapt2" compile --dir res -o build/res.zip
"$bt/aapt2" link -o build/raw.apk --manifest AndroidManifest.xml -I "$jar" -A build/assets build/res.zip
javac --release 8 -encoding UTF-8 -classpath "$jar" -d build/classes src/io/antares/browser/*.java
"$bt/d8" --min-api 28 --lib "$jar" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q ../raw.apk classes.dex)
(cd build && zip -qr raw.apk lib)
"$bt/zipalign" -f 4 build/raw.apk build/aligned.apk
# Test key local to the runner, never shipped or committed.
keytool -genkeypair -alias antares -keystore build/debug.jks -storepass android -keypass android -keyalg RSA -keysize 3072 -validity 3650 -dname "CN=Antares Test"
"$bt/apksigner" sign --ks build/debug.jks --ks-pass pass:android --out build/Antares.apk build/aligned.apk
"$bt/apksigner" verify --verbose --print-certs build/Antares.apk
"$bt/aapt2" dump badging build/Antares.apk
sha256sum build/Antares.apk
