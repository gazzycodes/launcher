#!/usr/bin/env python3
"""Builds the invented demo apps that stand in for real ones while filming: an icon and an empty screen each. apps.py <out folder>"""
import os, subprocess, sys, glob, shutil
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from icons import A
out = sys.argv[1]; os.makedirs(out, exist_ok=True); sdk = os.environ['ANDROID_HOME']; here = os.path.dirname(os.path.abspath(__file__))
bt = sorted(glob.glob(sdk + '/build-tools/*'), key=lambda p: [int(x) if x.isdigit() else 0 for x in os.path.basename(p).split('-')[0].split('.')])[-1]
jar = sorted(glob.glob(sdk + '/platforms/android-3[3-6]/android.jar'))[-1]; ks = out + '/demo.jks'
def run(*a): subprocess.run(a, check=True, stdout=subprocess.DEVNULL)
if not os.path.exists(ks): run('keytool', '-genkeypair', '-keystore', ks, '-storepass', 'android', '-alias', 'd', '-keyalg', 'RSA', '-validity', '9000', '-dname', 'CN=demo')
for name, col, paths in A:
    w = f'{out}/w'; shutil.rmtree(w, ignore_errors=True)
    for d in ('drawable', 'drawable-nodpi', 'mipmap-anydpi-v26', 'values'): os.makedirs(f'{w}/res/{d}')
    body = ''.join(f'<path android:pathData="{p}" ' + ('android:fillType="evenOdd" android:fillColor="#FFFFFFFF"' if k == 'f' else 'android:strokeColor="#FFFFFFFF" android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round"') + '/>' for k, p in paths)
    open(f'{w}/res/drawable/fg.xml', 'w').write(f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108"><group android:translateX="33.6" android:translateY="33.6" android:scaleX="1.7" android:scaleY="1.7">{body}</group></vector>')
    open(f'{w}/res/mipmap-anydpi-v26/ic.xml', 'w').write('<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android"><background android:drawable="@color/bg"/><foreground android:drawable="@drawable/fg"/><monochrome android:drawable="@drawable/fg"/></adaptive-icon>')
    page = name == 'Journal'
    if page: shutil.copy(here + '/page.webp', f'{w}/res/drawable-nodpi/page.webp'); open(f'{w}/res/drawable/win.xml', 'w').write('<bitmap xmlns:android="http://schemas.android.com/apk/res/android" android:src="@drawable/page" android:gravity="fill"/>')
    open(f'{w}/res/values/v.xml', 'w').write(f'<resources><color name="bg">#FF{col}</color><style name="T" parent="@android:style/Theme.Material.Light.NoActionBar"><item name="android:windowBackground">{"@drawable/win" if page else "@color/bg"}</item><item name="android:statusBarColor">@android:color/transparent</item><item name="android:navigationBarColor">@android:color/transparent</item><item name="android:windowLightStatusBar">{"true" if page else "false"}</item><item name="android:windowDrawsSystemBarBackgrounds">true</item><item name="android:windowSplashScreenBackground">#FFF6F1E7</item></style></resources>')
    pkg = 'app.demo.' + name.lower()
    open(f'{w}/M.xml', 'w').write(f'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{pkg}" android:versionCode="1" android:versionName="1"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="34"/><application android:label="{name}" android:icon="@mipmap/ic" android:hasCode="false" android:theme="@style/T"><activity android:name="android.app.Activity" android:exported="true"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity></application></manifest>')
    run(bt + '/aapt2', 'compile', '--dir', f'{w}/res', '-o', f'{w}/r.zip'); run(bt + '/aapt2', 'link', '-I', jar, '--manifest', f'{w}/M.xml', '-o', f'{w}/u.apk', f'{w}/r.zip', '--auto-add-overlay')
    run(bt + '/zipalign', '-f', '4', f'{w}/u.apk', f'{w}/a.apk'); run(bt + '/apksigner', 'sign', '--ks', ks, '--ks-pass', 'pass:android', '--out', f'{out}/{name.lower()}.apk', f'{w}/a.apk')
shutil.rmtree(f'{out}/w', ignore_errors=True); print(len(A), 'demo apps')
